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
#
# Bucket, key and region come from /etc/navilife/backup.conf (written by configure.sh, root-only). Its output lands in
# the public GitHub log: it prints ages, sizes, counts and table names only, never the bucket, the key or an id.
set -euo pipefail
export PATH="$PATH:/snap/bin"

KEEP=14
PREFIX=backups/postgres/
DB=meka
DRILL_DB=meka_restore_drill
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
cleanup() {
  rm -f "${TMPS[@]}" 2>/dev/null || true
  if [ "$DROP_DRILL" = 1 ]; then sudo -u postgres dropdb --if-exists "$DRILL_DB" >/dev/null 2>&1 || true; fi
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

deploy_check() {
  load_conf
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
  *) echo "usage: navilife-backup run|drill|status|deploy-check" >&2; exit 2 ;;
esac
