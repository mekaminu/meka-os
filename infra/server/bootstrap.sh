#!/bin/sh
# Navilife small server: first boot only (Lightsail user data, runs once as root).
#
# Deliberately tiny and PINNED (infra/test checks its hash): Lightsail replaces the server when its user data changes,
# and after the move the server holds the only live copy of the database. Everything that may evolve (packages,
# Postgres, the proxy, the container) lives in infra/server/setup.sh, which the deploy runs over Systems Manager.
#
# This script only registers the server with Systems Manager through a single-use hybrid activation (so the deploy can
# run commands on it with no SSH key, and the agent keeps short-lived, self-rotating credentials for the server's own
# narrow role), then adds a small swap file and automatic security updates.
#
# Second version (2027-01-02): the first never used its activation. Lightsail may run its user data with /bin/sh after
# its own lines, and the first one was bash with `set -euo pipefail`, so one refused option, a busy apt lock at first
# boot or snapd still seeding stopped it before registering. So: plain POSIX sh, no `set -e`, registration FIRST, and
# every step waits and tries again.
exec >>/var/log/navilife-bootstrap.log 2>&1
echo "bootstrap start $(date -u +%FT%TZ)"

try() { # <tries> <pause seconds> <command...>: runs it until it succeeds
  n="$1"; p="$2"; shift 2
  i=1
  while [ "$i" -le "$n" ]; do
    "$@" && return 0
    echo "try $i of $n failed: $1"
    sleep "$p"; i=$((i + 1))
  done
  return 1
}

agent_present() { snap list amazon-ssm-agent >/dev/null 2>&1 || snap install amazon-ssm-agent --classic; }
register() {
  snap stop amazon-ssm-agent >/dev/null 2>&1
  /snap/amazon-ssm-agent/current/amazon-ssm-agent -register -y \
    -code "@@ACTIVATION_CODE@@" -id "@@ACTIVATION_ID@@" -region "@@REGION@@"
}

try 60 10 snap wait system seed.loaded
try 20 15 agent_present
if try 20 30 register; then echo "registered"; else echo "REGISTRATION FAILED"; fi
try 10 10 snap start amazon-ssm-agent

if [ ! -f /swapfile ]; then
  fallocate -l 1G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile \
    && echo '/swapfile none swap sw 0 0' >>/etc/fstab
fi

export DEBIAN_FRONTEND=noninteractive
try 5 30 apt-get -o DPkg::Lock::Timeout=600 install -y -q unattended-upgrades
printf 'APT::Periodic::Update-Package-Lists "1";\nAPT::Periodic::Unattended-Upgrade "1";\n' >/etc/apt/apt.conf.d/20auto-upgrades
echo "bootstrap done $(date -u +%FT%TZ)"
