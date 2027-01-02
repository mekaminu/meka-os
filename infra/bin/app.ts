#!/usr/bin/env node
import * as cdk from 'aws-cdk-lib';
import { hostingFromContext, MekaRegistryStack, MekaStack } from '../lib/meka-stack';

const app = new cdk.App();
const envName = app.node.tryGetContext('env') ?? 'dev';
// Region/account come from the deploying credentials. London keeps data in the UK.
const env = { account: process.env.CDK_DEFAULT_ACCOUNT, region: process.env.CDK_DEFAULT_REGION ?? 'eu-west-2' };

const registry = new MekaRegistryStack(app, `MekaOs-${envName}-Registry`, { envName, env });
new MekaStack(app, `MekaOs-${envName}`, {
  envName,
  env,
  repo: registry.repo,
  imageTag: app.node.tryGetContext('imageTag'),
  deployedCommit: app.node.tryGetContext('commit'),
  // Hosting cost cut, step 3 (the switch): `fargate` (the default) or `server:<host name>`, from the Parameter Store
  // parameter /meka-os/<env>/hosting the deploy and the `move` workflow read. `fargateCount` only in the switch itself.
  ...hostingFromContext(app.node.tryGetContext('hosting'), app.node.tryGetContext('fargateCount')),
});
