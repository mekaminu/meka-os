#!/bin/bash
# Navilife small server: database backups and the restore drill (hosting cost cut, step 2; Meka 2027-01-01).
# Installed by setup.sh as /usr/local/sbin/navilife-backup; run as root.
#
#   navilife-backup run           nightly (navilife-backup.timer, 03:10 UK time): pg_dump of the app's database in
#                                 Postgres's compressed format, checked by reading its table of contents, uploaded to
#                                 the blobs bucket under backups/postgres/ encrypted with Navilife's own data key
#                                 (SSE-KMS), then only the newest 14 kept.
#   navilife-backup drill         the restore drill: restores the newest backup into a scratch database, compares every
#                                 table's row count with the live database, then drops the scratch copy.
#   navilife-backup deploy-check  what each deploy runs: a first backup if there is none, a drill if none passed in the
#                                 last 7 days, then the status.
#   navilife-backup status        the newest backup's age and size, how many are kept, the last drill.
#   navilife-backup rehearse <t>  the move's rehearsal (step 3; run by the `move` workflow): restores RDS's dump
#                                 backups/move/rds-<t>.dump into a scratch database, compares every table's row count
#                                 with the counts RDS gave beside it, then drops the scratch copy and deletes the dump.
#                                 Today's server and this server's own database are not touched.
#   navilife-backup adopt <t>     the switch (step 3; run by the `move` workflow's switch, RDS frozen): stops the app,
#                                 replaces this server's own (standby) database with RDS's dump backups/move/rds-<t>,
#                                 and passes only when every table's row count and the sync cursor match RDS exactly.
#                                 Refused once this server is live (the marker below), so it can never overwrite his
#                                 data with an older copy; `navilife-backup standby` (the switch's roll back) clears it.
#   navilife-backup snapshot      daily (navilife-snapshot.timer, 04:20 UK time): a Lightsail snapshot of the whole
#                                 server when the newest weekly one is a week old, then only the newest 2 finished
#                                 ones kept. Touches only snapshots of this server named <server>-weekly-<time>.
#
# Bucket, key, region and the server's Lightsail name come from /etc/navilife/backup.conf (written by configure.sh,
# root-only). Its output lands in the public GitHub log: it prints ages, sizes, counts and table names only, never the
# bucket, the key, a snapshot's name or an id.
set -euo pipefail
export PATH="$PATH:/snap/bin"

KEEP=14
SNAP_KEEP=2
SNAP_EVERY_HOURS=156 # six and a half days: the daily timer's jitter never pushes a weekly snapshot to eight days
PREFIX=backups/postgres/
DB=meka
DRILL_DB=meka_restore_drill
REHEARSE_DB=meka_move_rehearsal
DB_OWNER=meka
APP_UNIT=navilife
MOVE_PREFIX=backups/move/
STATE=/var/lib/navilife/backup
CONF=/etc/navilife/backup.conf

say() { echo "backup: $*"; }

load_conf() {
  [ -s "$CONF" ] || { say "not configured yet (no $CONF)"; exit 1; }
  # shellcheck disable=SC1090
  . "$CONF"
  : "${BUCKET:?}" "${KEY:?}" "${REGION:?}"
  export AWS_REGION="$REGION" AWS_DEFAULT_REGION="$REGION"
}

install -d -m 700 "$STATE"
TMPS=()
DROP_DRILL=0
DROP_REHEARSE=0
cleanup() {
  rm -f "${TMPS[@]}" 2>/dev/null || true
  if [ "$DROP_DRILL" = 1 ]; then sudo -u postgres dropdb --if-exists "$DRILL_DB" >/dev/null 2>&1 || true; fi
  if [ "$DROP_REHEARSE" = 1 ]; then sudo -u postgres dropdb --if-exists "$REHEARSE_DB" >/dev/null 2>&1 || true; fi
}
trap cleanup EXIT
exec 9>"$STATE/.lock"
flock -w 1800 9 || { say "another backup or drill is still running"; exit 1; }

# Newest first, one "key size" per line.
list() {
  aws s3api list-objects-v2 --bucket "$BUCKET" --prefix "$PREFIX" \
    --query 'Contents[].[Key,Size]' --output text 2>/dev/null | grep -E '\.dump[[:space:]]' | sort -r || true
}

human() { numfmt --to=iec --suffix=B "$1" 2>/dev/null || echo "$1 B"; }

# Per-table row counts of a database, "schema.table<TAB>count" (names may hold spaces).
TAB="$(printf '\t')"
counts() {
  sudo -u postgres psql -d "$1" -tA -F "$TAB" -v ON_ERROR_STOP=1 <<'SQL'
select table_schema || '.' || table_name,
       (xpath('/row/c/text()', query_to_xml(format('select count(*) as c from %I.%I', table_schema, table_name),
                                            false, true, '')))[1]::text
from information_schema.tables
where table_type = 'BASE TABLE' and table_schema not in ('pg_catalog', 'information_schema')
order by 1;
SQL
}

run() {
  load_conf
  local stamp tmp size n
  stamp="$(date -u +%Y%m%dT%H%M%SZ)"
  tmp="$(mktemp -p "$STATE" dump.XXXXXX)"; TMPS+=("$tmp")
  sudo -u postgres pg_dump -Fc -Z 6 "$DB" >"$tmp"
  # A dump that can't be read back is no backup: its table of contents must list the app's tables.
  n="$(sudo -u postgres pg_restore --list <"$tmp" | grep -c ' TABLE DATA ' || true)"
  [ "${n:-0}" -gt 0 ] || { say "FAILED: the dump lists no tables"; return 1; }
  size="$(stat -c %s "$tmp")"
  aws s3 cp "$tmp" "s3://$BUCKET/${PREFIX}meka-$stamp.dump" --only-show-errors \
    --sse aws:kms --sse-kms-key-id "$KEY"
  rm -f "$tmp"
  echo "$stamp $size $n" >"$STATE/last-run"
  say "ok: $(human "$size"), $n tables"
  # Keep the newest $KEEP. The bucket is versioned; its lifecycle rule clears the old versions after a day.
  list | tail -n +$((KEEP + 1)) | while read -r key _; do
    aws s3 rm "s3://$BUCKET/$key" --only-show-errors
  done
}

drill() {
  load_conf
  local newest tmp live restored diffs tables
  newest="$(list | head -1 | cut -f1)"
  [ -n "$newest" ] || { say "drill: no backup to restore yet"; return 1; }
  tmp="$(mktemp -p "$STATE" drill.XXXXXX)"
  live="$(mktemp -p "$STATE" live.XXXXXX)"; restored="$(mktemp -p "$STATE" restored.XXXXXX)"
  TMPS+=("$tmp" "$live" "$restored"); DROP_DRILL=1
  aws s3 cp "s3://$BUCKET/$newest" "$tmp" --only-show-errors
  sudo -u postgres dropdb --if-exists "$DRILL_DB"
  sudo -u postgres createdb "$DRILL_DB"
  if ! sudo -u postgres pg_restore --no-owner --no-acl --exit-on-error -d "$DRILL_DB" <"$tmp"; then
    say "drill FAILED: the newest backup did not restore"; echo "$(date -u +%FT%TZ) failed restore" >"$STATE/last-drill"; return 1
  fi
  counts "$DB" | LC_ALL=C sort >"$live"
  counts "$DRILL_DB" | LC_ALL=C sort >"$restored"
  tables="$(wc -l <"$live")"
  # Rows written since the backup was taken show as differences while the app is in use; a missing table never should.
  diffs="$(LC_ALL=C join -t "$TAB" -a1 -a2 -e missing -o 0,1.2,2.2 "$live" "$restored" | awk -F '\t' '$2 != $3 {print $1 " live " $2 " restored " $3}')"
  if [ -z "$diffs" ]; then
    say "drill ok: the newest backup restored, all $tables tables match row for row"
    echo "$(date -u +%FT%TZ) ok $tables" >"$STATE/last-drill"
  elif echo "$diffs" | grep -q missing; then
    say "drill FAILED: tables missing after the restore:"; echo "$diffs" | head -20
    echo "$(date -u +%FT%TZ) failed tables" >"$STATE/last-drill"; return 1
  else
    say "drill ok: the newest backup restored, every table present; $(echo "$diffs" | wc -l) of $tables differ by rows written since it was taken:"
    echo "$diffs" | head -10
    echo "$(date -u +%FT%TZ) ok $tables" >"$STATE/last-drill"
  fi
}

status() {
  load_conf
  local all newest kept age
  all="$(list)"
  kept="$(printf '%s' "$all" | grep -c . || true)"
  if [ "${kept:-0}" = 0 ]; then say "status: no backups yet"; return 0; fi
  newest="$(printf '%s\n' "$all" | head -1)"
  # meka-YYYYmmddTHHMMSSZ.dump → its age in hours.
  age="$(python3 - "$newest" <<'PY'
import re, sys, datetime
m = re.search(r"meka-(\d{8}T\d{6}Z)\.dump", sys.argv[1])
t = datetime.datetime.strptime(m.group(1), "%Y%m%dT%H%M%SZ").replace(tzinfo=datetime.timezone.utc)
print(int((datetime.datetime.now(datetime.timezone.utc) - t).total_seconds() // 3600))
PY
)"
  say "status: newest ${age}h old, $(human "$(echo "$newest" | cut -f2)"); $kept kept (up to $KEEP); last drill: $(cut -d' ' -f1,2 "$STATE/last-drill" 2>/dev/null || echo never)"
  if [ "$age" -gt 36 ]; then say "WARNING: the newest backup is over 36 hours old"; return 1; fi
}

# This server's weekly snapshots, newest first: "name<TAB>state". The name filter is applied here as well as in the
# query, so nothing else in the account is ever listed for deletion.
snapshots() {
  local out
  out="$(aws lightsail get-instance-snapshots \
    --query "instanceSnapshots[?fromInstanceName=='$SERVER'].[name,state]" --output text 2>/dev/null)" || return 1
  printf '%s\n' "$out" | awk -F '\t' -v p="$SERVER-weekly-" 'index($1, p) == 1 && NF == 2' | sort -r || true
}
# Lightsail's errors can name the account, so only that a call failed is said.
lsail() { aws lightsail "$@" >/dev/null 2>&1 || { say "snapshot: FAILED: Lightsail refused $1"; return 1; }; }

# Hours since a <server>-weekly-YYYYmmdd-HHMM name's time.
snap_age() {
  python3 - "$1" <<'PY'
import re, sys, datetime
m = re.search(r"-weekly-(\d{8}-\d{4})$", sys.argv[1])
t = datetime.datetime.strptime(m.group(1), "%Y%m%d-%H%M").replace(tzinfo=datetime.timezone.utc)
print(int((datetime.datetime.now(datetime.timezone.utc) - t).total_seconds() // 3600))
PY
}

snapshot() {
  load_conf
  [ -n "${SERVER:-}" ] || { say "snapshot: not configured yet (no server name)"; return 0; }
  [[ "$SERVER" =~ ^[a-z][a-z0-9-]{2,60}$ ]] || { say "snapshot: the server name is malformed; refusing"; return 1; }
  local all newest age=-1 kept available
  all="$(snapshots)" || { say "snapshot: FAILED: could not list the server's snapshots"; return 1; }
  newest="$(printf '%s\n' "$all" | head -1 | cut -f1)"
  [ -z "$newest" ] || age="$(snap_age "$newest")"
  if [ -z "$newest" ] || [ "$age" -ge "$SNAP_EVERY_HOURS" ]; then
    lsail create-instance-snapshot --instance-name "$SERVER" \
      --instance-snapshot-name "$SERVER-weekly-$(date -u +%Y%m%d-%H%M)" || return 1
    say "snapshot: a weekly snapshot of the server started"
    all="$(snapshots)" || return 1; age=0
  fi
  # Keep the newest SNAP_KEEP finished ones; one still being taken keeps the older ones until it finishes, and a failed
  # one is cleared.
  printf '%s\n' "$all" | awk -F '\t' '$2 == "available"' | tail -n +$((SNAP_KEEP + 1)) | while IFS="$TAB" read -r name _; do
    lsail delete-instance-snapshot --instance-snapshot-name "$name" || true
  done
  printf '%s\n' "$all" | awk -F '\t' '$2 == "error"' | while IFS="$TAB" read -r name _; do
    lsail delete-instance-snapshot --instance-snapshot-name "$name" || true
    say "snapshot: WARNING: a snapshot failed and was cleared"
  done
  all="$(snapshots)" || return 1
  available="$(printf '%s\n' "$all" | awk -F '\t' '$2 == "available"' | grep -c . || true)"
  kept="$(printf '%s\n' "$all" | grep -c . || true)"
  say "snapshot: newest $((age / 24))d old; $available finished kept (up to $SNAP_KEEP), $((kept - available)) being taken"
}

# Compares two sorted "table<TAB>count" files: prints "table a b" for each table whose counts differ (missing = absent).
differ() {
  LC_ALL=C join -t "$TAB" -a1 -a2 -e missing -o 0,1.2,2.2 "$1" "$2" | awk -F '\t' '$2 != $3 {print $1 " rds " $2 " restored " $3}'
}

rehearse() {
  load_conf
  local stamp="${1:-}" tmp rds restored diffs tables rows rc=0
  [[ "$stamp" =~ ^[0-9]{8}T[0-9]{6}Z$ ]] || { say "rehearse: give the dump's time (YYYYmmddTHHMMSSZ)"; return 2; }
  tmp="$(mktemp -p "$STATE" move.XXXXXX)"; rds="$(mktemp -p "$STATE" rds.XXXXXX)"; restored="$(mktemp -p "$STATE" rest.XXXXXX)"
  TMPS+=("$tmp" "$rds" "$restored"); DROP_REHEARSE=1
  aws s3 cp "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.dump" "$tmp" --only-show-errors || { say "rehearse FAILED: no such dump"; return 1; }
  aws s3 cp "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.counts" - --only-show-errors | LC_ALL=C sort >"$rds"
  sudo -u postgres dropdb --if-exists "$REHEARSE_DB"
  sudo -u postgres createdb "$REHEARSE_DB"
  if ! sudo -u postgres pg_restore --no-owner --no-acl --exit-on-error -d "$REHEARSE_DB" <"$tmp" 2>"$restored"; then
    say "rehearse FAILED: RDS's dump did not restore here:"; head -5 "$restored" | cut -c1-200 | sed -E 's/[0-9]{12}/…/g'; rc=1
  else
    counts "$REHEARSE_DB" | LC_ALL=C sort >"$restored"
    tables="$(wc -l <"$rds")"; rows="$(awk '{s+=$NF} END {print s+0}' "$rds")"
    diffs="$(differ "$rds" "$restored")"
    if [ "$tables" = 0 ]; then
      say "rehearse FAILED: RDS counted no tables"; rc=1
    elif [ -z "$diffs" ]; then
      say "rehearse ok: RDS's dump restored here (Postgres $(sudo -u postgres psql -tAc 'show server_version_num' | cut -c1-2)), all $tables tables match RDS row for row ($rows rows)"
    elif echo "$diffs" | grep -q missing; then
      say "rehearse FAILED: tables missing after the restore:"; echo "$diffs" | head -20; rc=1
    else
      say "rehearse ok: RDS's dump restored here, every table present; $(echo "$diffs" | wc -l) of $tables differ by rows written while it was taken:"
      echo "$diffs" | head -10
    fi
  fi
  # The dump is a copy of his data outside the nightly set: it goes once read (the bucket clears its old version).
  aws s3 rm "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.dump" --only-show-errors || true
  aws s3 rm "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.counts" --only-show-errors || true
  aws s3 rm "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.cursor" --only-show-errors >/dev/null 2>&1 || true
  echo "$(date -u +%FT%TZ) $([ "$rc" = 0 ] && echo ok || echo failed)" >"$STATE/last-rehearsal"
  return "$rc"
}

# The switch: RDS's frozen dump becomes this server's database. Nothing is dropped until the dump has downloaded and its
# table of contents reads; the standby database it replaces holds nothing of his (no keys, no jobs, no phones).
adopt() {
  load_conf
  local stamp="${1:-}" tmp rds restored diffs tables rows cur_rds cur_here
  [[ "$stamp" =~ ^[0-9]{8}T[0-9]{6}Z$ ]] || { say "adopt: give the dump's time (YYYYmmddTHHMMSSZ)"; return 2; }
  if [ -e "$STATE/adopted" ]; then say "adopt REFUSED: this server is already live (since $(cut -d' ' -f1 "$STATE/adopted")); its data stays"; return 1; fi
  tmp="$(mktemp -p "$STATE" move.XXXXXX)"; rds="$(mktemp -p "$STATE" rds.XXXXXX)"; restored="$(mktemp -p "$STATE" rest.XXXXXX)"
  TMPS+=("$tmp" "$rds" "$restored")
  aws s3 cp "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.dump" "$tmp" --only-show-errors || { say "adopt FAILED: no such dump"; return 1; }
  aws s3 cp "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.counts" - --only-show-errors | LC_ALL=C sort >"$rds"
  cur_rds="$(aws s3 cp "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.cursor" - --only-show-errors 2>/dev/null | tr -d '[:space:]' || true)"
  pg_restore --list "$tmp" >/dev/null 2>&1 || { say "adopt FAILED: the dump doesn't read"; return 1; }
  tables="$(wc -l <"$rds")"; rows="$(awk '{s+=$NF} END {print s+0}' "$rds")"
  [ "$tables" -gt 0 ] || { say "adopt FAILED: RDS counted no tables"; return 1; }
  systemctl stop "$APP_UNIT" 2>/dev/null || true
  if systemctl is-active -q "$APP_UNIT" 2>/dev/null; then say "adopt FAILED: the app didn't stop"; return 1; fi
  sudo -u postgres dropdb --if-exists "$DB"
  sudo -u postgres createdb -O "$DB_OWNER" "$DB"
  if ! sudo -u postgres pg_restore --no-owner --no-acl --role="$DB_OWNER" --exit-on-error -d "$DB" <"$tmp" 2>"$restored"; then
    say "adopt FAILED: RDS's dump did not restore:"; head -5 "$restored" | cut -c1-200 | sed -E 's/[0-9]{12}/…/g'; return 1
  fi
  counts "$DB" | LC_ALL=C sort >"$restored"
  diffs="$(differ "$rds" "$restored")"
  if [ -n "$diffs" ]; then
    say "adopt FAILED: $(echo "$diffs" | wc -l) of $tables tables differ from RDS (it should be frozen):"; echo "$diffs" | head -10; return 1
  fi
  if [ -n "$cur_rds" ]; then
    cur_here="$(sudo -u postgres psql -d "$DB" -tAc 'select coalesce(max(seq), 0) from op_log' | tr -d '[:space:]')"
    [ "$cur_here" = "$cur_rds" ] || { say "adopt FAILED: the sync cursor differs from RDS's"; return 1; }
  fi
  # The copy outside the nightly set goes; tonight's backup (and the one below) keep his data from here on.
  aws s3 rm "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.dump" --only-show-errors || true
  aws s3 rm "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.counts" --only-show-errors || true
  aws s3 rm "s3://$BUCKET/${MOVE_PREFIX}rds-$stamp.cursor" --only-show-errors >/dev/null 2>&1 || true
  echo "$(date -u +%FT%TZ) $stamp" >"$STATE/adopted"
  say "adopt ok: RDS's data is this server's now, all $tables tables match row for row ($rows rows)$([ -n "$cur_rds" ] && echo ", the sync cursor matches")"
  run
}

# The switch's roll back: this server goes back to standby, so a later switch may adopt again. Its database is left
# as it is (configure.sh standby gives the app no keys and no jobs).
unadopt() {
  rm -f "$STATE/adopted"
  say "standby: this server no longer counts as live"
}

deploy_check() {
  load_conf
  snapshot || say "WARNING: the weekly snapshot check failed"
  if [ -z "$(list | head -1)" ]; then run; fi
  local last
  last="$(cut -d' ' -f1,2 "$STATE/last-drill" 2>/dev/null || true)"
  if [ "${last#* }" != ok ] || [ "$(( $(date +%s) - $(date -d "${last% *}" +%s 2>/dev/null || echo 0) ))" -gt $((7 * 86400)) ]; then
    drill
  fi
  status
}

case "${1:-}" in
  run) run ;;
  drill) drill ;;
  status) status ;;
  deploy-check) deploy_check ;;
  snapshot) snapshot ;;
  rehearse) rehearse "${2:-}" ;;
  adopt) adopt "${2:-}" ;;
  standby) unadopt ;;
  *) echo "usage: navilife-backup run|drill|status|deploy-check|snapshot|rehearse <time>|adopt <time>|standby" >&2; exit 2 ;;
esac
