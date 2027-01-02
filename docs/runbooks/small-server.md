# The small server (hosting cost cut)

Navilife is moving from a load balancer + Fargate + RDS (about $95 a month in December 2026) to one Lightsail server in
London (1 GB plan, about $7 a month before VAT) running the same container and Postgres 16 together. CloudFront stays in
front, so the apps' address does not change. See the board's "Cut hosting" item for the staged plan.

## What is where

| Piece | Where |
| --- | --- |
| The server | `infra/lib/small-server.ts` (`MekaOs-<env>` stack): Lightsail `meka-os-<env>-server`, Ubuntu 24.04, `micro_3_0`, static address `meka-os-<env>-server-ip`, both retained if the stack is deleted |
| First boot | `infra/server/bootstrap.sh` (Lightsail user data; **pinned by a test: changing it replaces the server**): automatic security updates, 1 GB swap, Systems Manager registration |
| System setup | `infra/server/setup.sh` (idempotent; run over Systems Manager Run Command by the deploy): Postgres 16 on localhost, nginx on port 80 checking CloudFront's origin header, the app as `navilife.service`, the credentials copy timer |
| Secrets | Parameter Store SecureStrings under `/meka-os/<env>/` (standard tier, free). The server reads nothing from Secrets Manager |
| AWS access | Role `meka-os-<env>-server`, assumed by the Systems Manager agent through a single-use hybrid activation; the agent rotates its short-lived credentials in root's AWS credentials file, copied every 10 minutes to `/var/lib/navilife/aws` for the app's user only |
| Server-only files | `/etc/navilife/` (root-only): `env` (the app's settings), `image` (the image to run), `origin-verify.conf` (the header check), `db-password` (made on the server, never leaves it) |

## Getting in

- **Run Command** (what the deploy uses): `aws ssm send-command --document-name AWS-RunShellScript --targets Key=tag:Name,Values=meka-os-<env>-server …`, or by the managed node id (`mi-…`) shown in Systems Manager → Fleet Manager. Standard tier: Run Command only; Session Manager would need the paid advanced tier, so it is not used.
- **Browser SSH**: Lightsail console → the instance → Connect. Port 22 is open only to Lightsail's browser client.

## Checks

- `systemctl status navilife nginx postgresql navilife-creds.timer`
- `curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1/health` → 403 (no origin header), `curl -s http://127.0.0.1:8080/health` → the app.
- `journalctl -u navilife -n 100`; bootstrap log: `/var/log/navilife-bootstrap.log`.

## Open points

- CloudFront needs a host name, not an address, for its origin. Step 3 confirms the static address's public AWS name
  resolves (Lightsail addresses come from EC2's pools); if it does not, the choice goes to Meka before the move.
- Backups (nightly encrypted `pg_dump` to the blobs bucket, weekly snapshot) and the restore drill are step 2, before the move.
