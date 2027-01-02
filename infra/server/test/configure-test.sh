#!/bin/bash
# Runs configure.sh with stand-ins for aws, systemctl, curl, docker and the rest, to test its roll back (hosting cost
# cut, step 5): a new image that never answers /health puts the last good one back; settings are kept per mode; old
# local images are removed. Needs no root, no network. Used locally and in CI (the "small server scripts" step).
#   bash infra/server/test/configure-test.sh
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/bin" "$WORK/etc"
REPO=111111111111.dkr.ecr.eu-west-2.amazonaws.com/meka-os-dev
echo "test-db-password" >"$WORK/etc/db-password"

stub() { printf '#!/bin/bash\n%s\n' "$2" >"$WORK/bin/$1"; chmod +x "$WORK/bin/$1"; }
stub aws 'case "$*" in
  *"/server/settings"*) printf "MEKA_PUBLIC_URL=https://example.test\nMEKA_BLOB_BUCKET=b\nMEKA_KMS_KEY_ID=k\nMEKA_FLAG=%s\n" "$(cat "$STUB/flag")" ;;
  *"/enrol-token"*) echo enrolvalue ;;
  *"/origin-verify"*) echo Abcdefghijklmnop1234 ;;
  *) echo "fake aws: unexpected $*" >&2; exit 2 ;;
esac'
# The app answers /health unless the image it runs is tagged "bad"; restarts are counted.
stub systemctl 'case "$1" in
  restart) echo x >>"$STUB/restarts" ;;
  is-active) [ "${2:-}" = -q ] && exit 0; echo active ;;
  *) ;;
esac'
stub curl 'url=""; hdr=0; for a in "$@"; do case "$a" in http*) url="$a" ;; -H) hdr=1 ;; esac; done
case "$url" in
  *:8080/health) grep -q ":bad" "$ETCDIR/image" || echo ok ;;
  */health) [ "$hdr" = 1 ] && echo 200 || echo 403 ;;
esac'
stub docker 'case "$1" in
  images) cat "$STUB/images" ;;
  rmi) img="${@: -1}"; grep -vxF "$img" "$STUB/images" >"$STUB/images.n" || true; mv "$STUB/images.n" "$STUB/images" ;;
  stats) echo "135MiB / 900MiB" ;;
esac'
stub nginx 'exit 0'
stub snap 'printf "Service\nStartup Current\namazon-ssm-agent enabled active\n"'
stub sudo 'echo 170004'
stub sleep 'exit 0'
stub creds 'exit 0'

sed -e "s#^ETC=.*#ETC=$WORK/etc#" -e "s#^CREDS=.*#CREDS=$WORK/bin/creds#" -e 's#^TRIES=48 .*#TRIES=3#' \
  "$HERE/../configure.sh" >"$WORK/configure.sh"
export PATH="$WORK/bin:$PATH" STUB="$WORK" ETCDIR="$WORK/etc"
echo one >"$WORK/flag"; : >"$WORK/images"
run() { bash "$WORK/configure.sh" "$1" "$REPO:$2" /meka-os/dev navilife-test 2>&1; }
want() { if ! grep -q "$1" <<<"$2"; then echo "FAIL: wanted '$1' in:"; echo "$2"; exit 1; fi; }
none() { if grep -q "$1" <<<"$2"; then echo "FAIL: unexpected '$1' in:"; echo "$2"; exit 1; fi; }
eq() { if [ "$1" != "$2" ]; then echo "FAIL: $3: '$1' != '$2'"; exit 1; fi; }

# 1. The first live run, healthy: it becomes the last good version.
printf '%s\n' "$REPO:aaa-amd64" >"$WORK/images"
out="$(run live aaa-amd64)"; want "HEALTHY (live)" "$out"
eq "$(cat "$WORK/etc/image.good")" "$REPO:aaa-amd64" "good image after the first run"
cmp -s "$WORK/etc/env" "$WORK/etc/env.good-live" || { echo "FAIL: env.good-live"; exit 1; }

# 2. A new healthy image: the old one becomes the one before.
printf '%s\n' "$REPO:aaa-amd64" "$REPO:bbb-amd64" >"$WORK/images"
out="$(run live bbb-amd64)"; want "HEALTHY (live)" "$out"
eq "$(cat "$WORK/etc/image.before")" "$REPO:aaa-amd64" "the one before"

# 3. A third healthy image: the oldest local image is removed, the current and the one before stay.
printf '%s\n' "$REPO:aaa-amd64" "$REPO:bbb-amd64" "$REPO:ccc-amd64" "other/repo:keep" >"$WORK/images"
out="$(run live ccc-amd64)"; want "removed the old image aaa-amd64" "$out"
eq "$(sort "$WORK/images" | tr '\n' ' ')" "$REPO:bbb-amd64 $REPO:ccc-amd64 other/repo:keep " "local images kept"

# 4. A new image that never answers: rolled back to ccc, the run fails, the good version is unchanged.
: >"$WORK/restarts"
set +e; out="$(run live bad-amd64)"; rc=$?; set -e
eq "$rc" 1 "a rolled-back run fails"
want "rolling back to the last good version ccc-amd64" "$out"; want "ROLLED BACK" "$out"
want "the new version failed, the last good version is running" "$out"
eq "$(cat "$WORK/etc/image")" "$REPO:ccc-amd64" "image after the roll back"
eq "$(cat "$WORK/etc/image.good")" "$REPO:ccc-amd64" "good image after the roll back"
eq "$(wc -l <"$WORK/restarts")" 2 "restarts (the new one, then the good one)"

# 5. The next deploy of a fixed image goes ahead as normal.
out="$(run live ddd-amd64)"; want "HEALTHY (live)" "$out"; none "ROLLED" "$out"

# 6. New settings with the same image, app unhealthy: the last good settings come back too.
echo two >"$WORK/flag"
cp "$WORK/etc/env.good-live" "$WORK/env.before"
set +e; out="$(run live bad-amd64)"; set -e
want "ROLLED BACK" "$out"
cmp -s "$WORK/etc/env" "$WORK/env.before" || { echo "FAIL: settings not rolled back"; exit 1; }

# 7. Settings are kept per mode: a first standby run that fails has no standby good version and does not take live's.
rm -f "$WORK/etc/env.good-standby"
set +e; out="$(run standby bad-amd64)"; rc=$?; set -e
eq "$rc" 1 "a failing first standby run"
none "ROLLED BACK" "$out"; want "NOT HEALTHY (standby)" "$out"

# 8. Nothing changed and healthy: no restart, nothing removed.
echo one >"$WORK/flag"; : >"$WORK/restarts"
out="$(run live ddd-amd64)"; out="$(run live ddd-amd64)"; want "HEALTHY (live)" "$out"; none "restarting" "$out"

# 9. The log never carries a value: no origin header, enrolment token or database password.
for v in Abcdefghijklmnop1234 enrolvalue test-db-password; do none "$v" "$out"; done
echo "configure-test: all passed"
