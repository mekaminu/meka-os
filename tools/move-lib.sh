# Shared by the `move` workflow's switch (hosting cost cut, step 3 slice 3b part 2). Sourced, not run. Everything it
# prints lands in the public GitHub log: states, sizes and counts only; ids and account numbers are masked.
# Needs: AWS credentials, AWS_REGION, ENV_NAME, and for cdk_deploy an `npm ci`'d infra/ folder.

mask() { sed -E 's/[0-9]{12}/…/g; s/mi-[0-9a-f]+/mi-…/g'; }

# A stack output, or nothing.
out() {
  local v
  v="$(aws cloudformation describe-stacks --stack-name "MekaOs-$ENV_NAME" \
    --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue | [0]" --output text)"
  [ "$v" = None ] && v=""
  printf '%s' "$v"
}

# The hosting parameter the deploy reads: `fargate` (or missing) or `server:<host>`.
HOSTING_PARAM="/meka-os/$ENV_NAME/hosting"
hosting() { aws ssm get-parameter --name "$HOSTING_PARAM" --query Parameter.Value --output text 2>/dev/null || echo fargate; }
set_hosting() {
  aws ssm put-parameter --name "$HOSTING_PARAM" --type String --overwrite --value "$1" \
    --description "Navilife hosting: fargate or server:<host> (set only by the move workflow's switch)" >/dev/null
}

# The one-off MoveDump task: run_task <dump|freeze|thaw> [STAMP]. Prints its move-dump lines; fails if it did.
run_task() {
  local mode="$1" stamp="${2:-}" cluster taskdef subnets sg task exit group env
  cluster="$(out ClusterName)"; taskdef="$(out MoveDumpTask)"; subnets="$(out MoveSubnets)"; sg="$(out MoveSecurityGroup)"
  for v in "$cluster" "$taskdef" "$subnets" "$sg"; do
    [ -n "$v" ] || { echo "::error title=Move::a stack output is missing (deploy first)"; return 1; }
    echo "::add-mask::$v"
  done
  env="{\"name\":\"MOVE_MODE\",\"value\":\"$mode\"}"
  [ -n "$stamp" ] && env="$env,{\"name\":\"STAMP\",\"value\":\"$stamp\"}"
  task="$(aws ecs run-task --cluster "$cluster" --launch-type FARGATE --task-definition "$taskdef" --count 1 \
    --network-configuration "awsvpcConfiguration={subnets=[$subnets],securityGroups=[$sg],assignPublicIp=ENABLED}" \
    --overrides "{\"containerOverrides\":[{\"name\":\"dump\",\"environment\":[$env]}]}" \
    --query 'tasks[0].taskArn' --output text)"
  [[ "$task" == arn:* ]] || { echo "::error title=Move::the $mode task didn't start"; return 1; }
  echo "::add-mask::$task"
  aws ecs wait tasks-stopped --cluster "$cluster" --tasks "$task" || aws ecs wait tasks-stopped --cluster "$cluster" --tasks "$task"
  exit="$(aws ecs describe-tasks --cluster "$cluster" --tasks "$task" --query 'tasks[0].containers[0].exitCode' --output text)"
  group="$(aws ecs describe-task-definition --task-definition "$taskdef" \
    --query 'taskDefinition.containerDefinitions[0].logConfiguration.options."awslogs-group"' --output text)"
  aws logs get-log-events --log-group-name "$group" --log-stream-name "move-dump/dump/${task##*/}" \
    --query 'events[].message' --output text 2>/dev/null | tr '\t' '\n' | grep -E '^move-dump:' | mask || true
  [ "$exit" = 0 ] || { echo "::error title=Move::the $mode task ended $exit"; return 1; }
}

# The small server's Systems Manager node id, or nothing.
server_node() {
  local n
  n="$(aws ssm describe-instance-information --filters Key=ResourceType,Values=ManagedInstance \
    --query "InstanceInformationList[?Name=='$1' && PingStatus=='Online'].InstanceId | [0]" --output text)"
  [[ "$n" =~ ^mi- ]] && printf '%s' "$n"
}

# server_run <node> <comment> <command>...: sends this checkout's backup.sh and configure.sh, then the commands, over
# Run Command; prints the output (masked) and fails unless it succeeded.
server_run() {
  local node="$1" comment="$2" id st i; shift 2
  python3 - "$(base64 -w0 infra/server/backup.sh)" "$(base64 -w0 infra/server/configure.sh)" "$@" >"$RUNNER_TEMP/cmd.json" <<'EOF'
import json, sys
b, c, *cmds = sys.argv[1:]
print(json.dumps({"commands": [
    "set -e", "export PATH=$PATH:/snap/bin", "install -d -m 700 /usr/local/lib/navilife",
    f"echo {b} | base64 -d > /usr/local/lib/navilife/backup.sh",
    f"echo {c} | base64 -d > /usr/local/lib/navilife/configure.sh",
    "install -m 700 /usr/local/lib/navilife/backup.sh /usr/local/sbin/navilife-backup",
    *cmds,
], "executionTimeout": ["1800"]}))
EOF
  id="$(aws ssm send-command --instance-ids "$node" --document-name AWS-RunShellScript --timeout-seconds 600 \
    --comment "$comment" --parameters "file://$RUNNER_TEMP/cmd.json" --query Command.CommandId --output text)"
  rm -f "$RUNNER_TEMP/cmd.json"
  st=Pending
  for i in $(seq 1 120); do
    sleep 10
    st="$(aws ssm get-command-invocation --command-id "$id" --instance-id "$node" --query Status --output text 2>/dev/null || echo Pending)"
    case "$st" in Pending|InProgress|Delayed) continue ;; esac
    break
  done
  aws ssm get-command-invocation --command-id "$id" --instance-id "$node" \
    --query '[StandardOutputContent, StandardErrorContent]' --output text | grep -v '^NOTICE:' | mask
  [ "$st" = Success ] || { echo "::error title=Move::$comment ended $st"; return 1; }
}

# The service's Fargate task count: fargate_count <0|1>. The stack's own value follows in cdk_deploy.
fargate_count() {
  local service cluster
  service="$(aws cloudformation describe-stack-resources --stack-name "MekaOs-$ENV_NAME" \
    --query "StackResources[?ResourceType=='AWS::ECS::Service'].PhysicalResourceId | [0]" --output text)"
  cluster="$(echo "$service" | cut -d/ -f2)"
  echo "::add-mask::$service"
  aws ecs update-service --cluster "$cluster" --service "$service" --desired-count "$1" --query 'service.desiredCount' --output text >/dev/null
}

# The image the service runs now (its tag: the deployed commit's short sha).
image_tag() {
  local service cluster td
  service="$(aws cloudformation describe-stack-resources --stack-name "MekaOs-$ENV_NAME" \
    --query "StackResources[?ResourceType=='AWS::ECS::Service'].PhysicalResourceId | [0]" --output text)"
  cluster="$(echo "$service" | cut -d/ -f2)"
  td="$(aws ecs describe-services --cluster "$cluster" --services "$service" --query 'services[0].taskDefinition' --output text)"
  aws ecs describe-task-definition --task-definition "$td" --query 'taskDefinition.containerDefinitions[0].image' --output text | sed 's/.*://'
}

# cdk_deploy <hosting>: the service stack as the last deploy left it, with CloudFront's origin (and Fargate's count)
# following <hosting>. Needs IMAGE_TAG and COMMIT (the deployed commit, checked out).
cdk_deploy() {
  local rc=0 log="$RUNNER_TEMP/cdk.log"
  (cd infra && ../tools/ci-run.sh npx cdk deploy "MekaOs-$ENV_NAME" -c env="$ENV_NAME" -c imageTag="$IMAGE_TAG" \
    -c commit="$COMMIT" -c hosting="$1" --require-approval never) >"$log" 2>&1 || rc=$?
  # The last lines only, without the server's name or any account number.
  mask <"$log" | grep -vE 'amazonaws\.com' | tail -n 15 || true
  rm -f "$log"
  return "$rc"
}
