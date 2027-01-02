#!/bin/bash
# Navilife small server: the app's settings, image and health (hosting cost cut, step 1 slice 1c). Run as root by the
# deploy over Systems Manager Run Command, after setup.sh, on every deploy:
#
#   configure.sh <standby|live> <image> <parameter path> [<server's Lightsail name>]
#
# Reads the settings the deploy wrote (<path>/server/settings, a plain parameter, no secrets) and the two keys the
# server itself needs (the enrolment token, CloudFront's origin header) from Parameter Store, and writes the root-only
# files the app and the proxy read. Every other key the app reads at use time, by its Parameter Store path.
#
# standby (until the move, step 3): the app runs against its own, empty local database with no outside keys, no phone
# pushes and no background jobs, so it answers /health and shows it fits in 1 GB, and can never act for Meka twice
# beside today's server. live: every setting, as today's server runs.
#
# Its output lands in the public GitHub log: it prints states and sizes only, never a value, an id or an address.
set -euo pipefail
export PATH="$PATH:/snap/bin"
MODE="${1:?standby or live}"
IMAGE="${2:?image}"
PARAMS="${3:?parameter path}"
SERVER="${4:-}" # for the weekly snapshot (step 2)
ETC=/etc/navilife
REGION="$(echo "${IMAGE%%/*}" | cut -d. -f4)"
export AWS_REGION="$REGION" AWS_DEFAULT_REGION="$REGION"
case "$MODE" in standby|live) ;; *) echo "configure: unknown mode"; exit 2 ;; esac

say() { echo "configure: $*"; }
param() { aws ssm get-parameter --name "$1" ${2:+--with-decryption} --query Parameter.Value --output text; }
umask 077

# --- The app's settings ---------------------------------------------------------------------------------------------------
SETTINGS="$(param "$PARAMS/server/settings")"
new="$ETC/env.new"
{
  echo "MEKA_DB_URL=jdbc:postgresql://127.0.0.1:5432/meka"
  echo "MEKA_DB_USER=meka"
  echo "MEKA_DB_PASSWORD=$(cat "$ETC/db-password")"
  if [ "$MODE" = live ]; then
    printf '%s\n' "$SETTINGS"
    echo "MEKA_ENROL_TOKEN=$(param "$PARAMS/enrol-token" decrypt)"
  else
    # Only what can't reach anyone: the address and the budgets. No *_SECRET, no engines, no queue, no bucket.
    printf '%s\n' "$SETTINGS" | grep -E '^(MEKA_PUBLIC_URL|MEKA_LIVE_BUDGET_GBP|MEKA_AI_BUDGET_USD)=' || true
    printf '%s\n' MEKA_OBI_ERRANDS=off MEKA_BOOKING_CALLS=off MEKA_TRADING_TRACKER=off MEKA_SPEND_RATES=off
  fi
} >"$new"
changed=0
if ! cmp -s "$new" "$ETC/env"; then mv "$new" "$ETC/env"; changed=1; say "settings changed ($MODE, $(wc -l <"$ETC/env") lines)"; else rm -f "$new"; fi

# The nightly backup's bucket and key (step 2), from the same settings, in both modes: standby backs up its own empty
# database, which proves the path before the move.
bconf="$ETC/backup.conf.new"
{
  printf '%s\n' "$SETTINGS" | sed -n 's/^MEKA_BLOB_BUCKET=/BUCKET=/p; s/^MEKA_KMS_KEY_ID=/KEY=/p'
  echo "REGION=$REGION"
  if [[ "$SERVER" =~ ^[a-z][a-z0-9-]{2,60}$ ]]; then echo "SERVER=$SERVER"; fi
} >"$bconf"
if [ "$(grep -cE '^(BUCKET|KEY)=.' "$bconf")" = 2 ]; then
  if ! cmp -s "$bconf" "$ETC/backup.conf"; then mv "$bconf" "$ETC/backup.conf"; say "backup settings written"; else rm -f "$bconf"; fi
else
  rm -f "$bconf"; say "no bucket or key in the settings; backups not configured"
fi

if [ "$(cat "$ETC/image" 2>/dev/null)" != "$IMAGE" ]; then
  echo "$IMAGE" >"$ETC/image"; changed=1; say "new image ${IMAGE##*:}"
fi

# --- CloudFront's origin header -------------------------------------------------------------------------------------------
ORIGIN="$(param "$PARAMS/origin-verify" decrypt)"
if ! [[ "$ORIGIN" =~ ^[A-Za-z0-9]{16,}$ ]]; then say "origin header value is not plain letters and digits; refusing"; exit 1; fi
conf="$ETC/origin-verify.conf.new"
printf 'set $navilife_origin_ok 0;\nif ($http_x_origin_verify = "%s") { set $navilife_origin_ok 1; }\n' "$ORIGIN" >"$conf"
if ! cmp -s "$conf" "$ETC/origin-verify.conf"; then
  mv "$conf" "$ETC/origin-verify.conf"; nginx -t -q && systemctl reload nginx; say "origin header set"
else
  rm -f "$conf"
fi

# --- Start or restart the app ---------------------------------------------------------------------------------------------
/usr/local/sbin/navilife-creds
if [ "$changed" = 1 ] || ! systemctl is-active -q navilife; then
  say "restarting the app"
  systemctl restart navilife
fi

healthy=0
for _ in $(seq 1 48); do
  if [ "$(curl -s --max-time 5 http://127.0.0.1:8080/health || true)" = ok ]; then healthy=1; break; fi
  sleep 5
done

# --- Checks ---------------------------------------------------------------------------------------------------------------
hdr="$(mktemp)"; trap 'rm -f "$hdr"' EXIT
printf 'X-Origin-Verify: %s\n' "$ORIGIN" >"$hdr"
unset ORIGIN
without="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1/health || true)"
with="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 -H @"$hdr" http://127.0.0.1/health || true)"
mem="$(free -m | awk '/^Mem:/ {print $3 " of " $2 " MB used"} /^Swap:/ {print ", swap " $3 " MB"}' | tr -d '\n')"
app="$(docker stats --no-stream --format '{{.MemUsage}}' navilife 2>/dev/null | cut -d/ -f1 | tr -d ' ' || true)"
disk="$(df -h / | awk 'NR==2 {print $3 " of " $2}')"
say "services: app $(systemctl is-active navilife), proxy $(systemctl is-active nginx), database $(systemctl is-active postgresql) (Postgres $(sudo -u postgres psql -tAc 'show server_version_num' 2>/dev/null | cut -c1-2)), agent $(snap services amazon-ssm-agent 2>/dev/null | awk 'NR==2 {print $3}')"
say "memory: $mem; the app ${app:-?}; disk $disk"
say "proxy: without the origin header $without (want 403), with it $with (want 200)"
if [ "$healthy" = 1 ] && [ "$without" = 403 ] && [ "$with" = 200 ]; then
  say "HEALTHY ($MODE)"
else
  say "NOT HEALTHY ($MODE)"
  # The app's last lines only while it holds no one's data (standby: an empty database, no keys).
  if [ "$MODE" = standby ]; then journalctl -u navilife -n 25 --no-pager -o cat | cut -c1-200 | sed -E 's/[0-9]{12}/…/g'; fi
  exit 1
fi
