# The small server (hosting cost cut)

Navilife is moving from a load balancer + Fargate + RDS (about $95 a month in December 2026) to one Lightsail server in
London (1 GB plan, about $7 a month before VAT) running the same container and Postgres 16 together. CloudFront stays in
front, so the apps' address does not change. See the board's "Cut hosting" item for the staged plan.

## What is where

| Piece | Where |
| --- | --- |
| The server | `infra/lib/small-server.ts` (`MekaOs-<env>` stack): Lightsail `meka-os-<env>-server-<generation>` (now `-server-2`), Ubuntu 24.04, `micro_3_0`, static address `meka-os-<env>-server-ip`, both retained if the stack is deleted |
| First boot | `infra/server/bootstrap.sh` (Lightsail user data, POSIX sh; **pinned by a test: changing it replaces the server**, so bump `SERVER_GENERATION` in `small-server.ts` with it, a new name and activation): Systems Manager registration first, each step retried, then 1 GB swap and automatic security updates. Until the move a replaced server is deleted (`UpdateReplacePolicy: Delete`); at the move this goes back to Retain |
| System setup | `infra/server/setup.sh` (idempotent; run over Systems Manager Run Command by the deploy): Postgres 16 on localhost, nginx on port 80 checking CloudFront's origin header, the app as `navilife.service`, the credentials copy timer |
| Settings and health | `infra/server/configure.sh <standby\|live> <image> <path>` (run after setup.sh on every deploy by the `small-server` job): writes `/etc/navilife/env` from `<path>/server/settings` (plain, no secrets) plus the local database, the origin header's include, the image; restarts the app if any changed; checks `/health`, the proxy with and without the header, memory and disk. **standby** (until the move): the app runs on its own empty database with no outside keys, no background jobs, so it can never act twice beside today's server. **live**: every setting, the enrolment token too |
| Secrets | Parameter Store SecureStrings under `/meka-os/<env>/` (standard tier, free). The server reads nothing from Secrets Manager |
| AWS access | Role `meka-os-<env>-server`, assumed by the Systems Manager agent through a single-use hybrid activation; the agent rotates its short-lived credentials in root's AWS credentials file, copied every 10 minutes to `/var/lib/navilife/aws` for the app's user only |
| Server-only files | `/etc/navilife/` (root-only): `env` (the app's settings), `image` (the image to run), `origin-verify.conf` (the header check), `db-password` (made on the server, never leaves it) |

## What each deploy does (`small-server` job in deploy.yml, never fails the deploy)

1. Reads the Fargate task's environment and writes the same settings for the server, each `*_SECRET` id rewritten to
   its Parameter Store path (`tools/small-server.py settings`); the database and port lines are the server's own.
2. Copies each of those secrets, plus the enrolment token and the origin header, from Secrets Manager to a SecureString
   under `/meka-os/<env>/` with the data key, only when the secret's version differs from the one the parameter's
   description records (`tools/small-server.py copy`). Values go from one AWS CLI call to the next through a private
   temporary file on the single-use runner, deleted at once; never argv, Run Command or the log. Over 4 KB → skipped with a warning (the advanced tier is a cost).
3. Over Run Command (the server's `mi-` node, found by name): setup.sh (its output to `/var/log/navilife-setup.log`),
   then configure.sh in `SERVER_MODE` (`standby` until step 3 of the move flips it), and prints the health lines.

## Getting in

- **Run Command** (what the deploy uses): `aws ssm send-command --document-name AWS-RunShellScript --instance-ids <the mi- node named like the stack's SmallServerName output> …`, or by the managed node id (`mi-…`) shown in Systems Manager → Fleet Manager. Standard tier: Run Command only; Session Manager would need the paid advanced tier, so it is not used.
- **Browser SSH**: Lightsail console → the instance → Connect. Port 22 is open only to Lightsail's browser client.

## Checks

- `systemctl status navilife nginx postgresql navilife-creds.timer`
- `curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1/health` → 403 (no origin header), `curl -s http://127.0.0.1:8080/health` → the app.
- `journalctl -u navilife -n 100`; bootstrap log: `/var/log/navilife-bootstrap.log`.

## Open points

- CloudFront needs a host name, not an address, for its origin. Step 3 confirms the static address's public AWS name
  resolves (Lightsail addresses come from EC2's pools); if it does not, the choice goes to Meka before the move.
- Backups (nightly encrypted `pg_dump` to the blobs bucket, weekly snapshot) and the restore drill are step 2, before the move.
