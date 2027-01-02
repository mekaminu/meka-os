#!/bin/bash
# Runs backup.sh end to end against a local Postgres (needs `sudo -u postgres psql` to work) and a stand-in `aws`
# that keeps objects in a folder. Used locally and in CI (the "small server scripts" step) where Postgres is there.
#   bash infra/server/test/backup-test.sh
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"; sudo -u postgres dropdb --if-exists meka_bt >/dev/null 2>&1 || true' EXIT
mkdir -p "$WORK/bin" "$WORK/s3" "$WORK/state" "$WORK/etc"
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
    else k="${src#s3://*/}"; cp "$FAKE_S3/$k" "$dst"; fi ;;
  "s3 rm") k="${3#s3://*/}"; rm -f "$FAKE_S3/$k" ;;
  *) echo "fake aws: unexpected $*" >&2; exit 2 ;;
esac
AWS
chmod +x "$WORK/bin/aws"
chmod 755 "$WORK"
# The script under test, pointed at the test's database, state and config.
sed -e "s#^DB=meka\$#DB=meka_bt#" -e "s#^STATE=.*#STATE=$WORK/state#" -e "s#^CONF=.*#CONF=$WORK/etc/backup.conf#" \
  -e 's#^KEEP=14$#KEEP=3#' "$HERE/../backup.sh" >"$WORK/backup.sh"
printf 'BUCKET=test-bucket\nKEY=arn:aws:kms:eu-west-2:111111111111:key/test\nREGION=eu-west-2\n' >"$WORK/etc/backup.conf"
export PATH="$WORK/bin:$PATH" FAKE_S3="$WORK/s3"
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
echo "backup-test ok"
