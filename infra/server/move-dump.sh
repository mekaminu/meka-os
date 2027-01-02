#!/bin/bash
# The move's RDS dump (hosting cost cut, step 3; Meka 2027-01-01). Not run on the small server: it is the command of the
# one-off `MoveDump` Fargate task (infra/lib/meka-stack.ts), which only the `move` workflow starts, in the service's
# subnets (the only way to RDS). Postgres 17's own client tools (RDS's version) and Debian's AWS CLI: a compressed dump,
# read back before upload, and every table's row count taken beside it, both uploaded to the blobs bucket as
# backups/move/rds-<STAMP>.dump and .counts (and .cursor, the op log's newest sequence) with the data key. The small server's `navilife-backup rehearse <STAMP>`
# restores and compares them, then deletes both.
#
# MOVE_MODE (slice 3b, the maintenance flag; the default is `dump`, the rehearsal's, which changes nothing):
#   dump    the dump and counts above, nothing else.
#   freeze  the switch's: first makes the database read-only for every new session (ALTER DATABASE … SET
#           default_transaction_read_only = on) and ends every other client session, so the running server reconnects
#           read-only: its writes are refused (the app answers 503, "moving, try again shortly") and the phones and the
#           Mac keep theirs queued. Then the same dump, which now matches the database row for row.
#   thaw    the roll back: makes the database writable again (no dump, no STAMP) and ends the read-only sessions.
#
# Settings from the task: PGHOST, PGPORT, PGDATABASE, PGUSER, PGPASSWORD, PGSSLMODE, BUCKET, KEY, STAMP, MOVE_MODE.
# Its output lands in the public GitHub log: sizes, counts and states only.
set -euo pipefail
MODE="${MOVE_MODE:-dump}"
case "$MODE" in dump|freeze|thaw) ;; *) echo "move-dump: unknown MOVE_MODE"; exit 2 ;; esac

# Ends every other client session on this database, so pooled connections come back with the new default.
end_sessions() {
  psql -tAq -v ON_ERROR_STOP=1 -c "select count(*) filter (where pg_terminate_backend(pid)) || ' of ' || count(*)
    from pg_stat_activity where datname = current_database() and pid <> pg_backend_pid() and backend_type = 'client backend'"
}
read_only() { psql -tAq -c 'show default_transaction_read_only'; }

if [ "$MODE" = thaw ]; then
  # This session itself must start writable to change the database's default.
  PGOPTIONS='-c default_transaction_read_only=off' psql -q -v ON_ERROR_STOP=1 \
    -c "alter database \"$PGDATABASE\" reset default_transaction_read_only"
  echo "move-dump: thawed, sessions ended $(end_sessions), new sessions read-only: $(read_only)"
  [ "$(read_only)" = off ] || { echo "move-dump: FAILED, the database is still read-only"; exit 1; }
  exit 0
fi

[[ "${STAMP:-}" =~ ^[0-9]{8}T[0-9]{6}Z$ ]] || { echo "move-dump: no STAMP"; exit 2; }
if [ "$MODE" = freeze ]; then
  psql -q -v ON_ERROR_STOP=1 -c "alter database \"$PGDATABASE\" set default_transaction_read_only = on"
  [ "$(read_only)" = on ] || { echo "move-dump: FAILED, new sessions are not read-only"; exit 1; }
  echo "move-dump: frozen, new sessions read-only, sessions ended $(end_sessions)"
  # A write that was mid-flight when its session ended is rolled back; give the rest a moment to finish reconnecting.
  sleep "${FREEZE_SETTLE_S:-5}"
fi
command -v aws >/dev/null || { apt-get update -qq >/dev/null && apt-get install -y -qq --no-install-recommends awscli >/dev/null 2>&1; }
OUT="${OUT:-/tmp}"
pg_dump -Fc -Z 6 -f "$OUT/rds.dump"
n="$(pg_restore --list "$OUT/rds.dump" | grep -c ' TABLE DATA ' || true)"
[ "${n:-0}" -gt 0 ] || { echo "move-dump: FAILED, the dump lists no tables"; exit 1; }
psql -tA -F "$(printf '\t')" -v ON_ERROR_STOP=1 >"$OUT/rds.counts" <<'SQL'
select table_schema || '.' || table_name,
       (xpath('/row/c/text()', query_to_xml(format('select count(*) as c from %I.%I', table_schema, table_name),
                                            false, true, '')))[1]::text
from information_schema.tables
where table_type = 'BASE TABLE' and table_schema not in ('pg_catalog', 'information_schema')
order by 1;
SQL
# The newest sync cursor (the op log's highest sequence number), which the switch compares too: equal counts and an
# equal cursor mean nothing the phones sent was left behind. No op log (the tests' stand-in) → no cursor file.
: >"$OUT/rds.cursor"
if [ "$(psql -tAc "select to_regclass('public.op_log') is not null")" = t ]; then
  psql -tA -v ON_ERROR_STOP=1 -c 'select coalesce(max(seq), 0) from op_log' >"$OUT/rds.cursor"
fi
files="dump counts"; [ -s "$OUT/rds.cursor" ] && [ "$(tr -d '[:space:]' <"$OUT/rds.cursor")" != "" ] && files="$files cursor"
for f in $files; do
  aws s3 cp "$OUT/rds.$f" "s3://$BUCKET/backups/move/rds-$STAMP.$f" --only-show-errors --sse aws:kms --sse-kms-key-id "$KEY"
done
echo "move-dump: ok, $(stat -c %s "$OUT/rds.dump") bytes, $n tables with data, $(wc -l <"$OUT/rds.counts") tables counted, $(awk '{s+=$NF} END {print s+0}' "$OUT/rds.counts") rows"
rm -f "$OUT/rds.dump" "$OUT/rds.counts" "$OUT/rds.cursor"
