# The small server (hosting cost cut)

Navilife is moving from a load balancer + Fargate + RDS (about $95 a month in December 2026) to one Lightsail server in
London (1 GB plan, about $7 a month before VAT) running the same container and Postgres 17 together. CloudFront stays in
front, so the apps' address does not change. See the board's "Cut hosting" item for the staged plan.

## What is where

| Piece | Where |
| --- | --- |
| The server | `infra/lib/small-server.ts` (`MekaOs-<env>` stack): Lightsail `meka-os-<env>-server-<generation>` (now `-server-2`), Ubuntu 24.04, `micro_3_0`, static address `meka-os-<env>-server-ip`, both retained if the stack is deleted |
| First boot | `infra/server/bootstrap.sh` (Lightsail user data, POSIX sh; **pinned by a test: changing it replaces the server**, so bump `SERVER_GENERATION` in `small-server.ts` with it, a new name and activation): Systems Manager registration first, each step retried, then 1 GB swap and automatic security updates. Until the move a replaced server is deleted (`UpdateReplacePolicy: Delete`); at the move this goes back to Retain |
| System setup | `infra/server/setup.sh` (idempotent; run over Systems Manager Run Command by the deploy): Postgres 17 (the PostgreSQL apt repository, RDS's version) on localhost, nginx on port 80 checking CloudFront's origin header, the app as `navilife.service`, the credentials copy timer |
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

## Backups (step 2)

- **Nightly**: `navilife-backup.timer` runs `/usr/local/sbin/navilife-backup run` at 03:10 UK time (up to 10 min
  later; a missed night runs at the next boot). It takes `pg_dump -Fc` of the `meka` database to a root-only file,
  checks the dump's table of contents lists its tables, uploads it to the blobs bucket as
  `backups/postgres/meka-<UTC time>.dump`, encrypted with Navilife's data key (SSE-KMS, the server role's own access),
  and keeps the newest 14. The bucket is versioned; its `DatabaseBackups` lifecycle rule clears a deleted backup's old
  version after a day and never expires a current one.
- **Each deploy** runs `navilife-backup deploy-check`: a first backup if there is none, the restore drill if none passed
  in the last 7 days, then `status` (the newest backup's age and size, how many are kept, the last drill). It warns when
  the newest backup is over 36 hours old.
- The bucket and key come from `/etc/navilife/backup.conf` (root-only, written by configure.sh from the server's
  settings). The script prints ages, sizes, counts and table names only.
- Tested end to end in CI against the runner's Postgres with a stand-in for the AWS CLI:
  `infra/server/test/backup-test.sh`.

### The restore drill

`navilife-backup drill` (as root, over Run Command or browser SSH): downloads the newest backup, restores it into a
scratch database `meka_restore_drill` (`pg_restore --no-owner --no-acl --exit-on-error`), compares every table's row
count with the live `meka` database, then drops the scratch copy. **Passes** when every table is present; tables whose
counts differ by rows written since the backup are listed (none should differ while the maintenance flag is on at the
move). **Fails** when the restore errors or a table is missing. The result is kept in `/var/lib/navilife/backup/last-drill`.

### Restoring for real

1. Stop the app: `systemctl stop navilife`.
2. Pick the backup: `aws s3 ls s3://<blobs bucket>/backups/postgres/` (the bucket is in `/etc/navilife/backup.conf`).
3. `aws s3 cp s3://<bucket>/backups/postgres/meka-<time>.dump /var/lib/navilife/backup/restore.dump`
4. `sudo -u postgres dropdb meka && sudo -u postgres createdb -O meka meka`
5. `sudo -u postgres pg_restore --no-owner --role=meka --exit-on-error -d meka < /var/lib/navilife/backup/restore.dump`
6. `rm /var/lib/navilife/backup/restore.dump && systemctl start navilife`, then the checks below.

## Weekly server snapshot

`navilife-snapshot.timer` runs `navilife-backup snapshot` daily at 04:20 UK time (and each deploy's `deploy-check`
runs it too): when the newest `<server>-weekly-YYYYmmdd-HHMM` snapshot is 6½ days old or there is none, it takes a
Lightsail instance snapshot; then it keeps the newest 2 finished ones (one still being taken keeps both older ones) and
clears any that failed. It never touches any other snapshot. The server role may create, list and delete Lightsail
instance snapshots in this account and region only. Restoring one: Lightsail console → Snapshots → Create new instance
(the same 1 GB plan), attach the static address to it, then re-register it with Systems Manager as a new server.

## The move (step 3)

The `move` workflow (`.github/workflows/move.yml`, started by hand or by a build run; it shares the deploy's
concurrency group, so never runs beside a deploy).

- **rehearse** (changes nothing live): `tools/small-server.py origin-name` checks CloudFront can name the server (EC2's
  public name for the static address, else its reverse name, accepted only if it resolves back); the one-off
  `MoveDump` Fargate task (`infra/server/move-dump.sh`, Postgres 17's client in the service's subnets and security
  group, read-only on RDS, may only write under `backups/move/`) dumps RDS and counts every table; over Run Command the
  server's `navilife-backup rehearse <time>` restores it into the scratch database `meka_move_rehearsal`, compares
  every table's count with RDS's, drops the scratch copy and deletes the dump (the bucket's `MoveDumps` rule clears any
  left by a failed run after 2 days). Tested end to end in `infra/server/test/backup-test.sh`.
- **the maintenance flag** (slice 3b part 1): the MoveDump task with `MOVE_MODE=freeze` first runs
  `ALTER DATABASE meka SET default_transaction_read_only = on` and ends every other client session, so today's server
  reconnects read-only; its writes fail with SQLState 25006, which the app answers with **503** and `Retry-After: 120`
  ("Navilife is moving…", `backend/.../Moving.kt`), so the phones and the Mac keep their changes queued; then it dumps,
  and the dump matches RDS row for row. **Roll back:** the `move` workflow's **thaw** step (`MOVE_MODE=thaw`: resets
  the default from a session started writable, ends the read-only sessions); harmless when RDS was never frozen. By
  hand: `PGOPTIONS='-c default_transaction_read_only=off' psql -c 'alter database meka reset default_transaction_read_only'`
  then restart the Fargate task. Tested in `backup-test.sh` (a held session is ended, a write is refused, thaw undoes it).
- **switch** (slice 3b part 2; starts only 02:00-04:14 UK, when main's `infra/` and `backend/` match the deployed
  commit, the server is online and hosting is still `fargate`): freeze and dump RDS (above), **Fargate to 0** (so
  nothing acts twice), then over Run Command `navilife-backup adopt <time>` (stops the app, replaces the server's
  standby database with the dump, owned by the app's role; passes only when every table's row count and the op log's
  newest sequence, the sync cursor, match RDS exactly; deletes the dump; takes a first backup; leaves the marker
  `/var/lib/navilife/backup/adopted`, after which a second adopt is refused) and `configure.sh live`. Then the
  Parameter Store parameter **`/meka-os/<env>/hosting` = `server:<host>`** and a `cdk deploy -c hosting=server:<host>`
  (CloudFront's origin to the server over HTTP with the origin header, Fargate's count 0, the server's replace policy
  Retain). Every later deploy reads that parameter (`Where Navilife is hosted` in deploy.yml; any read error other than
  "not found" stops the deploy) and runs the server `live`, its job then able to fail the deploy. Checks: CloudFront's
  origin is the server, `/health` ok three times running, an unsigned sync request answered 401 by the app, then
  **the fuller checks** (`tools/hosting-check.py`): a signed request reaches the app and its database (sync), the mail
  poll has had a turn in the last 10 minutes (the tool waits up to 7 minutes for a fresh server's first), Navilife's
  voice probe makes a clip (speech), the call service's webhook refuses an unsigned call with the app's 403, and the
  Live call stream's WebSocket upgrades (101). The same checks run on today's server just before the freeze (the
  baseline; if a signed request fails there, the switch stops with nothing changed), and after the switch every check
  that was ok before must be ok again, else the switch rolls back. Every deploy's report runs them too (`Hosting
  checks`, reporting only), so a check that is `off` or failing on today's server is seen before the switch.
  **Roll back, automatic** when any step after the first fails: hosting back to `fargate` and the stack deployed with
  it, Fargate to 1, RDS thawed, `navilife-backup standby` and `configure.sh standby` on the server. Changes made in the
  minutes the server was live are not copied back. Shared helpers: `tools/move-lib.sh`. Tested: `adopt` end to end in
  `backup-test.sh`; the stack both ways in `meka-stack.test.ts`.
- **A bad version after the move** (step 5, automatic): `configure.sh` keeps the last version that passed its health
  check (`/etc/navilife/image.good`, settings in `env.good-<mode>`, the image before it in `image.before`). When a
  deploy's new image or settings never answer `/health` within 4 minutes, it puts the last good image and settings back,
  restarts the app and prints **ROLLED BACK**; the run still fails, so the deploy goes red with a "Small server rolled
  back" warning and the last good version keeps serving. Settings are kept per mode, so the first live run after the
  switch never falls back to standby's (the switch has its own roll back). After each healthy run, local images other
  than the current one and the one before are removed (ECR keeps 5 deploys' images). By hand: write the wanted image
  into `/etc/navilife/image` and `systemctl restart navilife`. Tested in `infra/server/test/configure-test.sh`.
- **Going back later, by hand** (after a switch that passed): the server holds the newer data, so first dump it into
  RDS (thaw RDS; `pg_dump -Fc meka` on the server; restore into RDS from the MoveDump task's image), then set the
  parameter to `fargate`, deploy, and `navilife-backup standby`. Ask Meka first.

## The spending alert (step 5)

- One AWS Budget, `navilife-monthly`: $19 a month (about £15, VAT included), emails when the month's actual cost passes
  it and when AWS forecasts it will. Kept by `tools/aws-budget.py` in the deploy's `cost` job on every deploy (it puts
  the limit, the two alerts and the address back if changed by hand; other budgets are never touched).
- The address: Parameter Store `/meka-os/dev/owner/alert-email` (SecureString), else the account's billing contact
  (Account → Alternate contacts → Billing). Never in the repo or a log. To change it, change the parameter; the next
  deploy moves the alerts to it.
- Until step 4 removes the old stack, the alert will fire each month: that is the old stack's cost, not a fault.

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
- Postgres 16 → 17 (slice 2b): the first setup used Ubuntu's 16; setup.sh upgrades that cluster once with
  `pg_upgradecluster -v 17 16 main` (log `/var/log/navilife-pg-upgrade.log`), then leaves 16/main stopped with
  `start.conf` = manual. Step 4 removes it (`pg_dropcluster 16 main`, `apt-get remove postgresql-16`) once the move
  has held 7 days.
