#!/bin/bash
# Runs backup.sh end to end against a local Postgres (needs `sudo -u postgres psql` to work) and a stand-in `aws`
# that keeps objects in a folder. Used locally and in CI (the "small server scripts" step) where Postgres is there.
#   bash infra/server/test/backup-test.sh
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"; sudo -u postgres dropdb --if-exists meka_bt >/dev/null 2>&1 || true' EXIT
mkdir -p "$WORK/bin" "$WORK/s3" "$WORK/ls" "$WORK/state" "$WORK/etc"
cat >"$WORK/bin/aws" <<'AWS'
#!/bin/bash
# Stand-in for the few AWS CLI calls backup.sh makes; objects live under $FAKE_S3/<key>.
set -euo pipefail
case "$1 $2" in
  "s3api list-objects-v2")
    prefix=""; while [ $# -gt 0 ]; do [ "$1" = --prefix ] && prefix="$2"; shift; done
    found=0
    while IFS= read -r f; do found=1; k="${f#"$FAKE_S3"/}"; printf '%s\t%s\n' "$k" "$(stat -c %s "$f")"; done \
      < <(find "$FAKE_S3/$prefix" -type f 2>/dev/null | sort)
    [ "$found" = 1 ] || echo None ;;
  "s3 cp")
    src="$3"; dst="$4"
    [[ " $* " == *" --sse aws:kms "* ]] || [[ "$src" == s3://* ]] || { echo "upload without SSE-KMS" >&2; exit 3; }
    if [[ "$dst" == s3://* ]]; then k="${dst#s3://*/}"; mkdir -p "$(dirname "$FAKE_S3/$k")"; cp "$src" "$FAKE_S3/$k"
    elif [ "$dst" = - ]; then k="${src#s3://*/}"; cat "$FAKE_S3/$k"
    else k="${src#s3://*/}"; cp "$FAKE_S3/$k" "$dst"; fi ;;
  "s3 rm") k="${3#s3://*/}"; [ -e "$FAKE_S3/$k" ] || exit 1; rm -f "$FAKE_S3/$k" ;;
  # Lightsail snapshots: one file per snapshot under $FAKE_LS, holding "<from instance> <state>". The listing ignores
  # --query on purpose (it returns every snapshot in the account) so backup.sh's own name filter is what's tested.
  "lightsail get-instance-snapshots")
    found=0
    for f in "$FAKE_LS"/*; do [ -e "$f" ] || continue; found=1; read -r _ st <"$f"; printf '%s\t%s\n' "${f##*/}" "$st"; done
    [ "$found" = 1 ] || echo None ;;
  "lightsail create-instance-snapshot")
    inst=""; name=""; while [ $# -gt 0 ]; do case "$1" in --instance-name) inst="$2" ;; --instance-snapshot-name) name="$2" ;; esac; shift; done
    echo "$inst pending" >"$FAKE_LS/$name"; echo '{"operations":[]}' ;;
  "lightsail delete-instance-snapshot")
    name=""; while [ $# -gt 0 ]; do [ "$1" = --instance-snapshot-name ] && name="$2"; shift; done
    [ -e "$FAKE_LS/$name" ] || { echo "An error occurred (NotFoundException) for account 111111111111" >&2; exit 254; }
    rm -f "$FAKE_LS/$name" ;;
  *) echo "fake aws: unexpected $*" >&2; exit 2 ;;
esac
AWS
chmod +x "$WORK/bin/aws"
chmod 755 "$WORK"
# The script under test, pointed at the test's database, state and config.
sed -e "s#^DB=meka\$#DB=meka_bt#" -e "s#^STATE=.*#STATE=$WORK/state#" -e "s#^CONF=.*#CONF=$WORK/etc/backup.conf#" \
  -e 's#^KEEP=14$#KEEP=3#' -e 's#^APP_UNIT=navilife$#APP_UNIT=navilife-bt-none#' "$HERE/../backup.sh" >"$WORK/backup.sh"
printf 'BUCKET=test-bucket\nKEY=arn:aws:kms:eu-west-2:111111111111:key/test\nREGION=eu-west-2\n' >"$WORK/etc/backup.conf"
export PATH="$WORK/bin:$PATH" FAKE_S3="$WORK/s3" FAKE_LS="$WORK/ls"
nb() { bash "$WORK/backup.sh" "$@"; }
none() { if grep -q "$1" <<<"$2"; then echo "unexpected: $1"; exit 1; fi; }

sudo -u postgres dropdb --if-exists meka_bt; sudo -u postgres createdb meka_bt
sudo -u postgres psql -q -d meka_bt -v ON_ERROR_STOP=1 <<'SQL'
create table task(id int primary key, title text);
create table "Odd name"(id int);
insert into task select g, 'Task ' || g from generate_series(1, 250) g;
insert into "Odd name" values (1), (2);
insert into task values (1000, 'a tab	and a
line break');
SQL

out="$(nb status)"; echo "$out"; grep -q "no backups yet" <<<"$out"
out="$(nb deploy-check)"; echo "$out"
grep -q "backup: ok: .*, 2 tables" <<<"$out"
grep -q "drill ok: the newest backup restored, all 2 tables match row for row" <<<"$out"
grep -q "status: newest 0h old" <<<"$out"
none "test-bucket\|111111111111" "$out"
# A second deploy doesn't back up or drill again.
out="$(nb deploy-check)"; echo "$out"; none "drill ok" "$out"; none "backup: ok" "$out"
# Rows written after the backup show as differences, not a failure.
sudo -u postgres psql -q -d meka_bt -c "insert into task values (999, 'late')"
out="$(nb drill)"; echo "$out"; grep -q "1 of 2 differ" <<<"$out"; grep -q "public.task live 252 restored 251" <<<"$out" 
# Only the newest KEEP (3 here) are kept.
for _ in 1 2 3 4; do nb run >/dev/null; sleep 1.1; done
[ "$(find "$WORK/s3" -name '*.dump' | wc -l)" = 3 ] || { echo "expected 3 kept"; exit 1; }
# A table missing from the backup fails the drill.
newest="$(find "$WORK/s3" -name '*.dump' | sort | tail -1)"
sudo -u postgres psql -q -d meka_bt -c "create table added_later(id int)"
if nb drill >"$WORK/out" 2>&1; then cat "$WORK/out"; echo "a missing table must fail the drill"; exit 1; fi
cat "$WORK/out"; grep -q "public.added_later live 0 restored missing" "$WORK/out"
# The scratch database is always dropped.
none 1 "$(sudo -u postgres psql -tAc "select 1 from pg_database where datname='meka_restore_drill'")"

# --- The weekly server snapshot ---------------------------------------------------------------------------------------
# Not configured (no server name yet): says so and succeeds; deploy-check above never touched Lightsail.
[ -z "$(ls "$WORK/ls")" ] || { echo "no snapshot before the server name is set"; exit 1; }
out="$(nb snapshot)"; echo "$out"; grep -q "snapshot: not configured yet" <<<"$out"
echo "SERVER=test-server-2" >>"$WORK/etc/backup.conf"
# Someone else's snapshots and this server's manual one are never touched.
echo "other-server pending" >"$WORK/ls/other-server-weekly-20260101-0000"
echo "test-server-2 available" >"$WORK/ls/test-server-2-manual"
# None yet → one is taken.
out="$(nb snapshot)"; echo "$out"
grep -q "a weekly snapshot of the server started" <<<"$out"; grep -q "0 finished kept (up to 2), 1 being taken" <<<"$out"
[ "$(ls "$WORK/ls" | grep -c '^test-server-2-weekly-')" = 1 ] || { echo "expected one weekly snapshot"; exit 1; }
# A second call the same day takes none.
out="$(nb snapshot)"; echo "$out"; none "started" "$out"
# Three old finished ones and the new one finished → the newest 2 finished are kept, a failed one cleared.
for f in "$WORK"/ls/test-server-2-weekly-*; do echo "test-server-2 available" >"$f"; done
for d in 20261201-0420 20261208-0420 20261215-0420; do echo "test-server-2 available" >"$WORK/ls/test-server-2-weekly-$d"; done
echo "test-server-2 error" >"$WORK/ls/test-server-2-weekly-20261220-0420"
out="$(nb snapshot)"; echo "$out"; none "started" "$out"; grep -q "a snapshot failed and was cleared" <<<"$out"
grep -q "2 finished kept (up to 2), 0 being taken" <<<"$out"
left="$(ls "$WORK/ls" | sort | tr '\n' ' ')"
grep -q "test-server-2-weekly-20261215-0420" <<<"$left"; none "20261201\|20261208\|20261220" "$left"
grep -q "other-server-weekly-20260101-0000" <<<"$left"; grep -q "test-server-2-manual" <<<"$left"
# A week on → a new one; while it is being taken the two finished ones stay.
for f in "$WORK"/ls/test-server-2-weekly-2027*; do mv "$f" "$WORK/ls/test-server-2-weekly-20261222-0420"; done
out="$(nb snapshot)"; echo "$out"; grep -q "started" <<<"$out"; grep -q "2 finished kept (up to 2), 1 being taken" <<<"$out"
none "111111111111\|test-server-2" "$out"
# deploy-check runs the snapshot check too (a fresh backup first, as the last drill above failed on purpose).
nb run >/dev/null
out="$(nb deploy-check)"; echo "$out"; grep -q "snapshot: newest 0d old" <<<"$out"

# --- The move's rehearsal (step 3) ------------------------------------------------------------------------------------
# move-dump.sh (the MoveDump task's command) dumps "RDS" (here the test database, through the PG* settings) and counts
# its tables; the server's `rehearse` restores that dump into a scratch database and compares.
sudo -u postgres dropdb --if-exists meka_bt_rds; sudo -u postgres createdb -T meka_bt meka_bt_rds
mkdir -p "$WORK/out1"; chmod 777 "$WORK/out1"
# Run as postgres from a copy in the test's folder (the checkout's home folder may not be readable by that user).
cp "$HERE/../move-dump.sh" "$WORK/move-dump.sh"; chmod 755 "$WORK/move-dump.sh"
dump() {
  sudo -u postgres env PATH="$PATH" FAKE_S3="$FAKE_S3" PGDATABASE=meka_bt_rds BUCKET=test-bucket OUT="$WORK/out1" \
    KEY=arn:aws:kms:eu-west-2:111111111111:key/test STAMP="$1" bash -c 'umask 0; exec bash "$0"' "$WORK/move-dump.sh"
}
# The stand-in bucket's move folder is the test user's, writable by postgres, so both can add and delete in it.
mkdir -p "$WORK/s3/backups/move"; chmod -R 777 "$WORK/s3"
out="$(dump 20270102T020000Z)"; echo "$out"
grep -q "move-dump: ok, .* bytes, 3 tables with data, 3 tables counted, 254 rows" <<<"$out"; none "111111111111\|test-bucket" "$out"
[ -s "$WORK/s3/backups/move/rds-20270102T020000Z.dump" ] && [ -s "$WORK/s3/backups/move/rds-20270102T020000Z.counts" ]
if STAMP=bad bash "$WORK/move-dump.sh" >/dev/null 2>&1; then echo "a bad STAMP must be refused"; exit 1; fi
out="$(nb rehearse 20270102T020000Z)"; echo "$out"
grep -q "rehearse ok: RDS's dump restored here (Postgres [0-9]*), all 3 tables match RDS row for row (254 rows)" <<<"$out"
none "111111111111\|test-bucket" "$out"
# The dump and counts are deleted once read, and the scratch database dropped.
[ -z "$(find "$WORK/s3/backups/move" -type f)" ] || { echo "the move dump must be deleted"; exit 1; }
none 1 "$(sudo -u postgres psql -tAc "select 1 from pg_database where datname='meka_move_rehearsal'")"
# A table missing after the restore fails it; a bad time and a missing dump are refused.
out="$(dump 20270102T020100Z)"
printf 'public.not_there\t5\n' >>"$WORK/s3/backups/move/rds-20270102T020100Z.counts"
if nb rehearse 20270102T020100Z >"$WORK/out" 2>&1; then cat "$WORK/out"; echo "a missing table must fail the rehearsal"; exit 1; fi
cat "$WORK/out"; grep -q "public.not_there rds 5 restored missing" "$WORK/out"
if nb rehearse nope >/dev/null 2>&1; then echo "a bad time must be refused"; exit 1; fi
if nb rehearse 20270102T020200Z >/dev/null 2>&1; then echo "a missing dump must fail"; exit 1; fi

# --- The switch's maintenance flag (slice 3b): freeze, then thaw -----------------------------------------------------
# An "app" session held open across the freeze is ended (it would keep writing otherwise); new sessions are read-only,
# so a write is refused with 25006 (which the app answers with 503); the dump still runs and matches; thaw undoes it.
mv_mode() {
  local mode="$1"; shift
  sudo -u postgres env PATH="$PATH" FAKE_S3="$FAKE_S3" PGDATABASE=meka_bt_rds BUCKET=test-bucket OUT="$WORK/out1" \
    KEY=arn:aws:kms:eu-west-2:111111111111:key/test MOVE_MODE="$mode" FREEZE_SETTLE_S=0 "$@" \
    bash -c 'umask 0; exec bash "$0"' "$WORK/move-dump.sh"
}
sudo -u postgres psql -q -d meka_bt_rds -c "select pg_sleep(60)" >/dev/null 2>&1 &
HELD=$!
for _ in $(seq 1 20); do
  [ "$(sudo -u postgres psql -tAc "select count(*) from pg_stat_activity where datname='meka_bt_rds' and query like '%pg_sleep%' and pid <> pg_backend_pid()")" = 1 ] && break
  sleep 0.25
done
out="$(mv_mode freeze STAMP=20270102T020300Z)"; echo "$out"
grep -q "move-dump: frozen, new sessions read-only, sessions ended 1 of 1" <<<"$out"
grep -q "move-dump: ok, .* bytes, 3 tables with data" <<<"$out"; none "111111111111\|test-bucket" "$out"
if wait "$HELD"; then echo "the held session must be ended by the freeze"; exit 1; fi
if sudo -u postgres psql -q -d meka_bt_rds -v ON_ERROR_STOP=1 -c "insert into task values (5000, 'while frozen')" 2>"$WORK/err"; then
  echo "a write while frozen must be refused"; exit 1
fi
grep -q "read-only transaction" "$WORK/err"
rm -f "$WORK/s3/backups/move/rds-20270102T020300Z".*
if mv_mode freeze >/dev/null 2>&1; then echo "freeze without a STAMP must be refused"; exit 1; fi
if mv_mode melt STAMP=20270102T020300Z >/dev/null 2>&1; then echo "an unknown mode must be refused"; exit 1; fi
out="$(mv_mode thaw)"; echo "$out"
grep -q "move-dump: thawed, sessions ended .*, new sessions read-only: off" <<<"$out"
sudo -u postgres psql -q -d meka_bt_rds -v ON_ERROR_STOP=1 -c "insert into task values (5001, 'after thaw')"
# Thawing a database that was never frozen is harmless (the roll back may run twice).
mv_mode thaw >/dev/null

# --- The switch (slice 3b part 2): adopt RDS's frozen dump as this server's database --------------------------------
# The app's role owns what's restored; the standby database's own tables go; counts and the sync cursor must match
# exactly; a live server refuses a second adopt (never an older copy over his data) until `standby` clears it.
sudo -u postgres psql -q -v ON_ERROR_STOP=1 -c "do \$\$ begin if not exists (select 1 from pg_roles where rolname = 'meka') then create role meka login; end if; end \$\$"
sudo -u postgres psql -q -d meka_bt_rds -v ON_ERROR_STOP=1 \
  -c "create table op_log(household_id text, seq bigint); insert into op_log select 'h', g from generate_series(1, 40) g"
sudo -u postgres psql -q -d meka_bt -v ON_ERROR_STOP=1 -c "create table standby_only(id int)"
out="$(mv_mode freeze STAMP=20270102T020400Z)"; echo "$out"
[ "$(cat "$WORK/s3/backups/move/rds-20270102T020400Z.cursor")" = 40 ] || { echo "the dump must carry the sync cursor"; exit 1; }
out="$(nb adopt 20270102T020400Z)"; echo "$out"
grep -qE "adopt ok: RDS's data is this server's now, all [0-9]+ tables match row for row \([0-9]+ rows\), the sync cursor matches" <<<"$out"
none "111111111111\|test-bucket" "$out"
[ "$(sudo -u postgres psql -d meka_bt -tAc "select to_regclass('public.standby_only') is null")" = t ] || { echo "the standby tables must go"; exit 1; }
[ "$(sudo -u postgres psql -d meka_bt -tAc "select tableowner from pg_tables where tablename = 'task'")" = meka ] || { echo "the app's role must own the tables"; exit 1; }
[ "$(sudo -u postgres psql -d meka_bt -tAc "select count(*) from task where id = 5001")" = 1 ]
[ -z "$(find "$WORK/s3/backups/move" -type f)" ] || { echo "the move dump must be deleted once adopted"; exit 1; }
[ -s "$WORK/state/adopted" ]
# Live now: a second adopt is refused and changes nothing.
mv_mode thaw >/dev/null; sudo -u postgres psql -q -d meka_bt_rds -c "insert into task values (5002, 'newer on RDS')"
sudo -u postgres psql -q -d meka_bt -c "insert into task values (6000, 'written on the server')"
mv_mode freeze STAMP=20270102T020500Z >/dev/null
if nb adopt 20270102T020500Z >"$WORK/out" 2>&1; then cat "$WORK/out"; echo "a live server must refuse a second adopt"; exit 1; fi
grep -q "adopt REFUSED: this server is already live" "$WORK/out"
[ "$(sudo -u postgres psql -d meka_bt -tAc "select count(*) from task where id = 6000")" = 1 ] || { echo "a refused adopt must keep the data"; exit 1; }
# Back to standby (the roll back), then a table that doesn't match fails the adopt.
nb standby | grep -q "no longer counts as live"; [ ! -e "$WORK/state/adopted" ]
printf 'public.not_there\t5\n' >>"$WORK/s3/backups/move/rds-20270102T020500Z.counts"
if nb adopt 20270102T020500Z >"$WORK/out" 2>&1; then cat "$WORK/out"; echo "a mismatch must fail the adopt"; exit 1; fi
cat "$WORK/out"; grep -q "adopt FAILED: 1 of .* tables differ from RDS" "$WORK/out"; [ ! -e "$WORK/state/adopted" ]
if nb adopt nope >/dev/null 2>&1; then echo "a bad time must be refused"; exit 1; fi
rm -f "$WORK/s3/backups/move/"*
mv_mode thaw >/dev/null
sudo -u postgres dropdb --if-exists meka_bt_rds
echo "backup-test ok"
