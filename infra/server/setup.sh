#!/bin/bash
# Navilife small server: the system setup (hosting cost cut, step 1). Idempotent: the deploy runs it over Systems
# Manager (Run Command, as root) every time it changes, so it may evolve without replacing the server (bootstrap.sh,
# the first-boot user data, is pinned). Safe to run again at any time; it never touches the database's data.
#
# Sized for ONE user on the 1 GB plan: the app's JVM capped at 384 MB, Postgres 16 tuned small, a 1 GB swap file
# (made at first boot). What it sets up:
#   - Postgres 16 on localhost only; the app's role and database made once, password generated on the server.
#   - nginx on port 80 (the only public port besides Lightsail's browser SSH): every request without CloudFront's
#     X-Origin-Verify header gets 403; the rest go to the app on 127.0.0.1:8080, with WebSocket upgrade for Live.
#   - The app as a systemd service (docker, read-only root fs, host network so it sees Postgres on localhost).
#   - The server role's short-lived credentials, which the Systems Manager agent rotates in root's AWS credentials
#     file, copied every 10 minutes to a file only the app's user can read.
#   - Nightly database backups (step 2): backup.sh, delivered beside this script, as /usr/local/sbin/navilife-backup on
#     navilife-backup.timer at 03:10 UK time (it needs /etc/navilife/backup.conf, written by configure.sh).
# Secrets never pass through this script or the logs: /etc/navilife/env and the origin header are written by the
# deploy from Parameter Store, root-only.
set -euo pipefail
export PATH="$PATH:/snap/bin" # the AWS CLI snap; neither Run Command nor systemd has it on PATH

APP_UID=10001
ETC=/etc/navilife
VAR=/var/lib/navilife
export DEBIAN_FRONTEND=noninteractive

log() { echo "setup: $*"; }

install -d -m 700 "$ETC"
install -d -m 755 "$VAR"
install -d -m 700 -o "$APP_UID" -g "$APP_UID" "$VAR/aws"

# --- Packages -------------------------------------------------------------------------------------------------------
need=()
for p in postgresql-16 nginx docker.io unattended-upgrades; do
  dpkg -s "$p" >/dev/null 2>&1 || need+=("$p")
done
if [ "${#need[@]}" -gt 0 ]; then
  log "installing ${need[*]}"
  apt-get update -q
  apt-get install -y -q "${need[@]}"
fi
command -v aws >/dev/null 2>&1 || snap install aws-cli --classic
systemctl enable --now docker >/dev/null

# --- Postgres, small and local ----------------------------------------------------------------------------------------
PGCONF=/etc/postgresql/16/main/conf.d/navilife.conf
cat >"$PGCONF.new" <<'EOF'
# Navilife: one user on a 1 GB server.
listen_addresses = 'localhost'
max_connections = 20
shared_buffers = 96MB
effective_cache_size = 256MB
work_mem = 2MB
maintenance_work_mem = 32MB
wal_buffers = 4MB
max_wal_size = 256MB
password_encryption = scram-sha-256
EOF
if ! cmp -s "$PGCONF.new" "$PGCONF" 2>/dev/null; then
  mv "$PGCONF.new" "$PGCONF"
  log "postgres settings changed, restarting"
  systemctl restart postgresql
else
  rm -f "$PGCONF.new"
fi
systemctl enable --now postgresql >/dev/null

if [ ! -s "$ETC/db-password" ]; then
  umask 077
  head -c 32 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' >"$ETC/db-password"
  umask 022
fi
DBPW="$(cat "$ETC/db-password")"
# The password goes in on stdin (psql expands no variables in -c, and argv is visible to every process); it is
# letters and digits only, so it needs no quoting.
[[ "$DBPW" =~ ^[A-Za-z0-9]{20,}$ ]] || { log "the database password file is malformed"; exit 1; }
if ! sudo -u postgres psql -tAc "select 1 from pg_roles where rolname='meka'" | grep -q 1; then
  log "creating the app's database role"
  printf "create role meka login password '%s';\n" "$DBPW" | sudo -u postgres psql -q -v ON_ERROR_STOP=1 >/dev/null
else
  printf "alter role meka password '%s';\n" "$DBPW" | sudo -u postgres psql -q -v ON_ERROR_STOP=1 >/dev/null
fi
if ! sudo -u postgres psql -tAc "select 1 from pg_database where datname='meka'" | grep -q 1; then
  sudo -u postgres createdb -O meka meka
fi

# --- nginx: CloudFront's header or nothing ------------------------------------------------------------------------------
# The header's value lives only in a root-only include the deploy writes; until it exists every request is refused.
if [ ! -s "$ETC/origin-verify.conf" ]; then
  umask 077
  echo "set \$navilife_origin_ok 0;" >"$ETC/origin-verify.conf"
  umask 022
fi
cat >/etc/nginx/sites-available/navilife <<'EOF'
map $http_upgrade $navilife_connection { default upgrade; '' close; }
server {
    listen 80 default_server;
    listen [::]:80 default_server;
    server_name _;
    server_tokens off;
    client_max_body_size 50m;
    # Sets $navilife_origin_ok to 1 when X-Origin-Verify matches (written by the deploy, root-only).
    include /etc/navilife/origin-verify.conf;
    if ($navilife_origin_ok != 1) { return 403; }
    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection $navilife_connection;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto https;
        proxy_read_timeout 3600s;
        proxy_send_timeout 3600s;
    }
}
EOF
ln -sf /etc/nginx/sites-available/navilife /etc/nginx/sites-enabled/navilife
rm -f /etc/nginx/sites-enabled/default
nginx -t -q
systemctl enable nginx >/dev/null
systemctl reload-or-restart nginx

# --- The app's AWS credentials ------------------------------------------------------------------------------------------
cat >/usr/local/sbin/navilife-creds <<EOF
#!/bin/sh
# Copies the Systems Manager agent's rotating credentials for the server role to the app's own file.
set -e
src=/root/.aws/credentials
[ -s "\$src" ] || exit 0
install -m 400 -o $APP_UID -g $APP_UID "\$src" $VAR/aws/credentials
EOF
chmod 700 /usr/local/sbin/navilife-creds
cat >/etc/systemd/system/navilife-creds.service <<'EOF'
[Unit]
Description=Navilife: copy the server role's credentials for the app
[Service]
Type=oneshot
ExecStart=/usr/local/sbin/navilife-creds
EOF
cat >/etc/systemd/system/navilife-creds.timer <<'EOF'
[Unit]
Description=Navilife: refresh the app's credentials every 10 minutes
[Timer]
OnBootSec=30s
OnUnitActiveSec=10min
[Install]
WantedBy=timers.target
EOF

# --- The app --------------------------------------------------------------------------------------------------------------
# /etc/navilife/image holds the image to run (written by the deploy); /etc/navilife/env its settings (root-only).
cat >/usr/local/sbin/navilife-run <<'EOF'
#!/bin/sh
set -e
export PATH="$PATH:/snap/bin"
image="$(cat /etc/navilife/image)"
registry="${image%%/*}"
region="$(echo "$registry" | cut -d. -f4)"
docker image inspect "$image" >/dev/null 2>&1 || {
  aws ecr get-login-password --region "$region" | docker login -u AWS --password-stdin "$registry" >/dev/null
  docker pull -q "$image"
}
exec docker run --rm --name navilife --network host \
  --user 10001:10001 --read-only --tmpfs /tmp:rw,size=128m \
  --memory 640m --memory-swap 900m \
  --env-file /etc/navilife/env \
  -e PORT=8080 \
  -e JAVA_OPTS="-Xmx384m -XX:MaxMetaspaceSize=128m -XX:+UseSerialGC -Djava.io.tmpdir=/tmp -Dhttp.keepAlive.time.server=60" \
  -e AWS_SHARED_CREDENTIALS_FILE=/aws/credentials -e AWS_REGION="$region" \
  -v /var/lib/navilife/aws:/aws:ro \
  "$image"
EOF
chmod 700 /usr/local/sbin/navilife-run
cat >/etc/systemd/system/navilife.service <<'EOF'
[Unit]
Description=Navilife server
After=docker.service postgresql.service navilife-creds.service
Requires=docker.service postgresql.service
ConditionPathExists=/etc/navilife/image
ConditionPathExists=/etc/navilife/env
[Service]
ExecStartPre=-/usr/bin/docker rm -f navilife
ExecStart=/usr/local/sbin/navilife-run
ExecStop=/usr/bin/docker stop -t 20 navilife
Restart=always
RestartSec=5
[Install]
WantedBy=multi-user.target
EOF
# --- Nightly backups (step 2) ------------------------------------------------------------------------------------------------
install -m 700 "$(dirname "$0")/backup.sh" /usr/local/sbin/navilife-backup
cat >/etc/systemd/system/navilife-backup.service <<'EOF'
[Unit]
Description=Navilife: back up the database to the blobs bucket
After=postgresql.service navilife-creds.service
Requires=postgresql.service
ConditionPathExists=/etc/navilife/backup.conf
[Service]
Type=oneshot
ExecStart=/usr/local/sbin/navilife-backup run
Nice=10
IOSchedulingClass=idle
EOF
cat >/etc/systemd/system/navilife-backup.timer <<'EOF'
[Unit]
Description=Navilife: nightly database backup
[Timer]
OnCalendar=*-*-* 03:10:00 Europe/London
RandomizedDelaySec=10min
Persistent=true
[Install]
WantedBy=timers.target
EOF

systemctl daemon-reload
systemctl enable --now navilife-creds.timer >/dev/null
systemctl enable --now navilife-backup.timer >/dev/null
systemctl enable navilife.service >/dev/null
log "done (the app starts once the deploy writes its image and settings)"
