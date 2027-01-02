#!/bin/bash
# Navilife small server: first boot only (Lightsail user data, runs once as root).
#
# Deliberately tiny and PINNED (infra/test checks its hash): Lightsail replaces the server when its user data changes,
# and after the move the server holds the only live copy of the database. Everything that may evolve (packages,
# Postgres, the proxy, the container) lives in infra/server/setup.sh, which the deploy runs over Systems Manager.
#
# This script only: turns on automatic security updates, adds a small swap file, and registers the server with
# Systems Manager through a single-use hybrid activation, so the deploy can run commands on it with no SSH key and
# the agent keeps short-lived, self-rotating credentials for the server's own narrow role.
set -euo pipefail
exec >>/var/log/navilife-bootstrap.log 2>&1
echo "bootstrap start $(date -u +%FT%TZ)"

export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get install -y -q unattended-upgrades
printf 'APT::Periodic::Update-Package-Lists "1";\nAPT::Periodic::Unattended-Upgrade "1";\n' >/etc/apt/apt.conf.d/20auto-upgrades

if [ ! -f /swapfile ]; then
  fallocate -l 1G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >>/etc/fstab
fi

if ! snap list amazon-ssm-agent >/dev/null 2>&1; then
  snap install amazon-ssm-agent --classic
fi
snap stop amazon-ssm-agent || true
/snap/amazon-ssm-agent/current/amazon-ssm-agent -register -y \
  -code "@@ACTIVATION_CODE@@" -id "@@ACTIVATION_ID@@" -region "@@REGION@@"
snap start amazon-ssm-agent
echo "bootstrap done $(date -u +%FT%TZ)"
