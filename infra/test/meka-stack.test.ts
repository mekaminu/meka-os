import * as cdk from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { hostingFromContext, MekaRegistryStack, MekaStack, MOVE_DUMP_PATH } from '../lib/meka-stack';

function synth(props: Partial<{ envName: string; deployedCommit: string; serverOrigin: string; fargateCount: number }> = {}) {
  const app = new cdk.App();
  const env = { account: '111111111111', region: 'eu-west-2' };
  const envName = props.envName ?? 'dev';
  const registry = new MekaRegistryStack(app, 'Reg', { envName, env });
  const stack = new MekaStack(app, 'Test', { envName, env, repo: registry.repo, imageTag: 'abc123', deployedCommit: props.deployedCommit, serverOrigin: props.serverOrigin, fargateCount: props.fargateCount });
  return Template.fromStack(stack);
}

describe('MekaStack security and cost invariants (ADR-004)', () => {
  const t = synth();

  test('no NAT gateways (idle cost)', () => {
    t.resourceCountIs('AWS::EC2::NatGateway', 0);
  });

  test('database is encrypted, private, and only reachable from the sync service', () => {
    t.hasResourceProperties('AWS::RDS::DBInstance', {
      StorageEncrypted: true,
      PubliclyAccessible: false,
      BackupRetentionPeriod: 14,
    });
    t.hasResourceProperties('AWS::EC2::SecurityGroupIngress', { FromPort: 5432, ToPort: 5432 });
  });

  test('all data stores use the dedicated MEKA KMS key with rotation', () => {
    t.hasResourceProperties('AWS::KMS::Key', { EnableKeyRotation: true });
    t.hasResourceProperties('AWS::S3::Bucket', {
      BucketEncryption: { ServerSideEncryptionConfiguration: [Match.objectLike({ ServerSideEncryptionByDefault: { SSEAlgorithm: 'aws:kms' } })] },
      PublicAccessBlockConfiguration: { BlockPublicAcls: true, BlockPublicPolicy: true, IgnorePublicAcls: true, RestrictPublicBuckets: true },
    });
    t.allResourcesProperties('AWS::SQS::Queue', { KmsMasterKeyId: Match.anyValue() });
  });

  test("callers' recordings are kept at most 8 days (the bucket's backstop to the 7-day sweep)", () => {
    t.hasResourceProperties('AWS::S3::Bucket', {
      LifecycleConfiguration: { Rules: Match.arrayWith([Match.objectLike({
        Id: 'VoiceRecordings', Prefix: 'voice/', Status: 'Enabled', ExpirationInDays: 8, NoncurrentVersionExpiration: { NoncurrentDays: 1 },
      })]) },
    });
  });

  test('CloudWatch Logs may use the key, but only for this account and region log groups', () => {
    t.hasResourceProperties('AWS::KMS::Key', {
      KeyPolicy: { Statement: Match.arrayWith([Match.objectLike({
        Principal: { Service: 'logs.eu-west-2.amazonaws.com' },
        Condition: { ArnLike: { 'kms:EncryptionContext:aws:logs:arn': 'arn:aws:logs:eu-west-2:111111111111:log-group:*' } },
      })]) },
    });
  });

  test('bucket policy denies non-TLS access', () => {
    t.hasResourceProperties('AWS::S3::BucketPolicy', {
      PolicyDocument: { Statement: Match.arrayWith([Match.objectLike({ Effect: 'Deny', Condition: { Bool: { 'aws:SecureTransport': 'false' } } })]) },
    });
  });

  test('every taggable resource is tagged app=meka-os for IAM scoping', () => {
    const tagged = ['AWS::RDS::DBInstance', 'AWS::S3::Bucket', 'AWS::SQS::Queue', 'AWS::KMS::Key', 'AWS::ECS::Cluster'];
    for (const type of tagged) {
      t.allResourcesProperties(type, { Tags: Match.arrayWith([{ Key: 'app', Value: 'meka-os' }]) });
    }
  });

  test('secrets live under the meka-os/ prefix (no sharing with trading secrets)', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/db' });
  });

  test('task runs ARM64 with a read-only root filesystem', () => {
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      RuntimePlatform: { CpuArchitecture: 'ARM64' },
      ContainerDefinitions: [Match.objectLike({ ReadonlyRootFilesystem: true })],
    });
  });

  test('no IAM policy grants wildcard actions', () => {
    const policies = t.findResources('AWS::IAM::Policy');
    for (const [, p] of Object.entries(policies)) {
      for (const s of (p as any).Properties.PolicyDocument.Statement) {
        const actions = ([] as string[]).concat(s.Action);
        expect(actions).not.toContain('*');
        expect(actions.filter((a) => a.endsWith(':*'))).toEqual([]);
      }
    }
  });

  test('public entry is CloudFront HTTPS-only; ALB only accepts CloudFront with the secret header', () => {
    t.hasResourceProperties('AWS::CloudFront::Distribution', {
      DistributionConfig: Match.objectLike({
        DefaultCacheBehavior: Match.objectLike({ ViewerProtocolPolicy: 'https-only' }),
        Origins: [Match.objectLike({ OriginCustomHeaders: [Match.objectLike({ HeaderName: 'X-Origin-Verify' })] })],
      }),
    });
    // Default action refuses; only the header-matched rule forwards to the service.
    t.hasResourceProperties('AWS::ElasticLoadBalancingV2::Listener', {
      DefaultActions: [Match.objectLike({ Type: 'fixed-response', FixedResponseConfig: Match.objectLike({ StatusCode: '403' }) })],
    });
    t.hasResourceProperties('AWS::ElasticLoadBalancingV2::ListenerRule', {
      Conditions: [Match.objectLike({ Field: 'http-header', HttpHeaderConfig: Match.objectLike({ HttpHeaderName: 'X-Origin-Verify' }) })],
    });
    // No ingress from the whole internet.
    const sgs = t.findResources('AWS::EC2::SecurityGroup');
    for (const [, sg] of Object.entries(sgs)) {
      for (const rule of ((sg as any).Properties.SecurityGroupIngress ?? [])) expect(rule.CidrIp).not.toBe('0.0.0.0/0');
    }
  });

  test('enrolment code is generated in Secrets Manager and injected, never in plain env', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/enrol-token' });
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Secrets: Match.arrayWith([Match.objectLike({ Name: 'MEKA_ENROL_TOKEN' })]) })],
    });
  });

  test('OAuth app credentials live under the env prefix and the service can only read them', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/oauth/google' });
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/oauth/microsoft' });
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/ai/anthropic' });
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/fcm/service-account' });
    const policies = t.findResources('AWS::IAM::Policy');
    const actions = Object.values(policies).flatMap((p: any) => p.Properties.PolicyDocument.Statement.flatMap((s: any) => ([] as string[]).concat(s.Action)));
    expect(actions.filter((a) => a.startsWith('secretsmanager:') && !/^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toEqual([]);
  });

  test('the release publisher key is readable only by the GitHub deploy role; the service gets the public half', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/release-publisher' });
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/release-publisher-public' });
    const secrets = t.findResources('AWS::SecretsManager::Secret');
    const id = (name: string) => Object.entries(secrets).find(([, r]: any) => r.Properties.Name === name)![0];
    const privateId = id('meka-os-dev/release-publisher');
    const publicId = id('meka-os-dev/release-publisher-public');
    // An explicit deny for everyone but the deploy role.
    t.hasResourceProperties('AWS::SecretsManager::ResourcePolicy', {
      SecretId: { Ref: privateId },
      ResourcePolicy: {
        Statement: [Match.objectLike({
          Effect: 'Deny', Principal: { AWS: '*' }, Action: 'secretsmanager:GetSecretValue',
          Condition: { ArnNotEquals: { 'aws:PrincipalArn': 'arn:aws:iam::111111111111:role/meka-os-github-deploy' } },
        })],
      },
    });
    // No IAM policy in the stack grants the private key; the task role reads the public one.
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const resources = policies.flatMap((p) => p.Properties.PolicyDocument.Statement.flatMap((s: any) => ([] as any[]).concat(s.Resource)));
    expect(resources.filter((r) => r && r.Ref === privateId)).toEqual([]);
    expect(resources.filter((r) => r && r.Ref === publicId).length).toBeGreaterThan(0);
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_RELEASE_PUBLISHER_SECRET', Value: { Ref: publicId } })]) })],
    });
  });

  test('the call assistant reads the Twilio auth token from its own secret, read-only', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/voice/twilio', SecretString: '{}' });
    const secrets = t.findResources('AWS::SecretsManager::Secret');
    const voiceId = Object.entries(secrets).find(([, r]: any) => r.Properties.Name === 'meka-os-dev/voice/twilio')![0];
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_VOICE_TWILIO_SECRET', Value: { Ref: voiceId } })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => ([] as any[]).concat(s.Resource).some((r) => r && r.Ref === voiceId));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test('travel times read the Google key from their own secret, read-only', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/maps/google', SecretString: '{}' });
    const secrets = t.findResources('AWS::SecretsManager::Secret');
    const mapsId = Object.entries(secrets).find(([, r]: any) => r.Properties.Name === 'meka-os-dev/maps/google')![0];
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_MAPS_GOOGLE_SECRET', Value: { Ref: mapsId } })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => ([] as any[]).concat(s.Resource).some((r) => r && r.Ref === mapsId));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test('natural voices read the Google key from their own secret, read-only', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/speech/google', SecretString: '{}' });
    const secrets = t.findResources('AWS::SecretsManager::Secret');
    const speechId = Object.entries(secrets).find(([, r]: any) => r.Properties.Name === 'meka-os-dev/speech/google')![0];
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_SPEECH_GOOGLE_SECRET', Value: { Ref: speechId } })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => ([] as any[]).concat(s.Resource).some((r) => r && r.Ref === speechId));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test('fuel prices read the Fuel Finder keys from their own secret, read-only', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/car/fuelfinder', SecretString: '{}' });
    const secrets = t.findResources('AWS::SecretsManager::Secret');
    const fuelId = Object.entries(secrets).find(([, r]: any) => r.Properties.Name === 'meka-os-dev/car/fuelfinder')![0];
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_CAR_FUEL_SECRET', Value: { Ref: fuelId } })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => ([] as any[]).concat(s.Resource).some((r) => r && r.Ref === fuelId));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test('money reads the Lunch Flow key Meka stored, by name and read-only', () => {
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_MONEY_LUNCHFLOW_SECRET', Value: 'meka-os-dev/money/lunchflow' })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => JSON.stringify(s.Resource).includes('money/lunchflow-??????'));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test('the spam-call lookup reads the Brave key Meka stored, by name and read-only', () => {
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_SEARCH_BRAVE_SECRET', Value: 'meka-os-dev/search/brave' })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => JSON.stringify(s.Resource).includes('search/brave-??????'));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test("Ada's Live mode reads the Gemini key Meka stores, by name and read-only, with the £15 cap", () => {
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([
        Match.objectLike({ Name: 'MEKA_GEMINI_SECRET', Value: 'meka-os-dev/ai/gemini' }),
        Match.objectLike({ Name: 'MEKA_LIVE_BUDGET_GBP', Value: '15' }),
      ]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => JSON.stringify(s.Resource).includes('ai/gemini-??????'));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test('live trains read the rail key Meka stored, by name and read-only', () => {
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_RAIL_DARWIN_SECRET', Value: 'meka-os-dev/rail/darwin' })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => JSON.stringify(s.Resource).includes('rail/darwin-??????'));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test('the car reads the DVLA keys from their own secret, read-only', () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/car/dvla', SecretString: '{}' });
    const secrets = t.findResources('AWS::SecretsManager::Secret');
    const carId = Object.entries(secrets).find(([, r]: any) => r.Properties.Name === 'meka-os-dev/car/dvla')![0];
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_CAR_DVLA_SECRET', Value: { Ref: carId } })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => ([] as any[]).concat(s.Resource).some((r) => r && r.Ref === carId));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test("Kestrel's approval requests are checked with a public key from their own secret, read-only", () => {
    t.hasResourceProperties('AWS::SecretsManager::Secret', { Name: 'meka-os-dev/approvals/kestrel', SecretString: '{}' });
    const secrets = t.findResources('AWS::SecretsManager::Secret');
    const kId = Object.entries(secrets).find(([, r]: any) => r.Properties.Name === 'meka-os-dev/approvals/kestrel')![0];
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_APPROVALS_KESTREL_SECRET', Value: { Ref: kId } })]) })],
    });
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const grants = policies.flatMap((p) => p.Properties.PolicyDocument.Statement)
      .filter((s: any) => ([] as any[]).concat(s.Resource).some((r) => r && r.Ref === kId));
    expect(grants.length).toBeGreaterThan(0);
    for (const s of grants) expect(([] as string[]).concat(s.Action).every((a) => /^secretsmanager:(GetSecretValue|DescribeSecret)$/.test(a))).toBe(true);
  });

  test("MEKA's voice may only synthesise speech and list voices with Polly", () => {
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_SPEECH_ENGINE', Value: 'polly' })]) })],
    });
    const statements = (Object.values(t.findResources('AWS::IAM::Policy')) as any[]).flatMap((p) => p.Properties.PolicyDocument.Statement);
    const polly = statements.flatMap((s: any) => ([] as string[]).concat(s.Action)).filter((a) => a.startsWith('polly:'));
    expect([...new Set(polly)].sort()).toEqual(['polly:DescribeVoices', 'polly:SynthesizeSpeech']);
  });

  test("callers' messages may only be transcribed in batch: start, check and delete a job", () => {
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      ContainerDefinitions: [Match.objectLike({ Environment: Match.arrayWith([Match.objectLike({ Name: 'MEKA_TRANSCRIBE_ENGINE', Value: 'transcribe' })]) })],
    });
    const statements = (Object.values(t.findResources('AWS::IAM::Policy')) as any[]).flatMap((p) => p.Properties.PolicyDocument.Statement);
    const transcribe = statements.flatMap((s: any) => ([] as string[]).concat(s.Action)).filter((a) => a.startsWith('transcribe:'));
    expect([...new Set(transcribe)].sort()).toEqual(['transcribe:DeleteTranscriptionJob', 'transcribe:GetTranscriptionJob', 'transcribe:StartTranscriptionJob']);
  });

  test('records the deployed commit only when CI passes one (deploy.yml diffs against it)', () => {
    const sha = '29720ce900d5aa07156abbdf1f420121003b40b9';
    synth({ deployedCommit: sha }).hasOutput('DeployedCommit', { Value: sha });
    expect(Object.keys(t.findOutputs('DeployedCommit'))).toEqual([]);
  });

  test('prod keeps deletion protection', () => {
    synth({ envName: 'prod' }).hasResourceProperties('AWS::RDS::DBInstance', { DeletionProtection: true });
  });
});

describe('the small server (hosting cost cut, step 1)', () => {
  const t = synth();
  const { createHash } = require('crypto');
  const fs = require('fs');
  const { BOOTSTRAP_PATH } = require('../lib/small-server');

  test('one Lightsail 1 GB Ubuntu server in London with a static address, both kept if the stack goes', () => {
    t.resourceCountIs('AWS::Lightsail::Instance', 1);
    t.hasResource('AWS::Lightsail::Instance', {
      Properties: Match.objectLike({ InstanceName: 'meka-os-dev-server-2', BundleId: 'micro_3_0', BlueprintId: 'ubuntu_24_04', AvailabilityZone: 'eu-west-2a' }),
      DeletionPolicy: 'Retain',
      // Until the move the server holds nothing, so a replaced one is deleted rather than left billing; back to Retain
      // at the move (step 3).
      UpdateReplacePolicy: 'Delete',
    });
    t.hasResource('AWS::Lightsail::StaticIp', {
      Properties: Match.objectLike({ StaticIpName: 'meka-os-dev-server-ip', AttachedTo: Match.anyValue() }), DeletionPolicy: 'Retain',
    });
    t.hasOutput('SmallServerAddress', {});
    t.hasOutput('SmallServerParameterPath', { Value: '/meka-os/dev' });
  });

  test('backups: a deleted backup\'s old version goes after a day, and current backups never expire', () => {
    const bucket = Object.values(t.findResources('AWS::S3::Bucket')).find((b: any) =>
      (b.Properties.LifecycleConfiguration?.Rules ?? []).some((r: any) => r.Id === 'VoiceRecordings')) as any;
    const rule = bucket.Properties.LifecycleConfiguration.Rules.find((r: any) => r.Id === 'DatabaseBackups');
    expect(rule).toMatchObject({ Prefix: 'backups/', Status: 'Enabled', NoncurrentVersionExpiration: { NoncurrentDays: 1 } });
    expect(rule.ExpirationInDays).toBeUndefined();
  });

  test('the move: a one-off RDS dump task that may only write under backups/move/, and a dump left behind goes in 2 days', () => {
    t.hasResourceProperties('AWS::ECS::TaskDefinition', {
      Family: 'meka-os-dev-move-dump',
      ContainerDefinitions: [Match.objectLike({
        Image: 'public.ecr.aws/docker/library/postgres:17-bookworm',
        EntryPoint: ['bash', '-c'],
        Command: [fs.readFileSync(MOVE_DUMP_PATH, 'utf8')],
        Secrets: Match.arrayWith([Match.objectLike({ Name: 'PGPASSWORD' })]),
      })],
    });
    // No service runs it: only the `move` workflow starts it.
    t.resourceCountIs('AWS::ECS::Service', 1);
    const policies = Object.values(t.findResources('AWS::IAM::Policy')) as any[];
    const dump = policies.find((p) => JSON.stringify(p).includes('MoveDumpTaskRole'));
    const text = JSON.stringify(dump.Properties.PolicyDocument);
    expect(text).toContain('backups/move/*');
    expect(text).not.toContain('s3:GetObject');
    expect(text).not.toContain('s3:DeleteObject');
    const bucket = Object.values(t.findResources('AWS::S3::Bucket')).find((b: any) =>
      (b.Properties.LifecycleConfiguration?.Rules ?? []).some((r: any) => r.Id === 'MoveDumps')) as any;
    const rule = bucket.Properties.LifecycleConfiguration.Rules.find((r: any) => r.Id === 'MoveDumps');
    expect(rule).toMatchObject({ Prefix: 'backups/move/', ExpirationInDays: 2 });
    for (const k of ['MoveDumpTask', 'ClusterName', 'MoveSubnets', 'MoveSecurityGroup']) t.hasOutput(k, {});
  });

  test('firewall: the proxy port to all, SSH only from the Lightsail browser client, nothing else', () => {
    const inst = Object.values(t.findResources('AWS::Lightsail::Instance'))[0] as any;
    const ports = inst.Properties.Networking.Ports;
    expect(ports.map((p: any) => p.FromPort).sort()).toEqual([22, 80]);
    const ssh = ports.find((p: any) => p.FromPort === 22);
    expect(ssh.CidrListAliases).toEqual(['lightsail-connect']);
    expect(ssh.Cidrs).toBeUndefined();
  });

  test('the first-boot script is pinned: changing it would replace the server and, after the move, its database', () => {
    // If you really mean to change bootstrap.sh, know that Lightsail re-creates the instance: bump SERVER_GENERATION
    // too (a new name and activation). Put changes in setup.sh. Generation 2 (2027-01-02): POSIX sh, registration first.
    const sha = createHash('sha256').update(fs.readFileSync(BOOTSTRAP_PATH)).digest('hex');
    expect(sha).toBe('8d67310ec68db8977e3674a9cf9df0f3fe6efddda3519c6e760d4892d826598c');
  });

  test('the activation is single-use and its call never changes (a change would break the user data on update)', () => {
    const res = Object.values(t.findResources('Custom::AWS')).map((r: any) => r.Properties)
      .filter((p: any) => JSON.stringify(p.Create ?? '').includes('createActivation'));
    expect(res.length).toBe(1);
    const create = JSON.stringify(res[0].Create).replace(/\\/g, '');
    expect(create).toContain('"RegistrationLimit":1');
    expect(res[0].Update).toBeUndefined();
  });

  test('the server role: SSM only, its own parameter path, no Secrets Manager, no admin', () => {
    t.hasResourceProperties('AWS::IAM::Role', {
      RoleName: 'meka-os-dev-server',
      AssumeRolePolicyDocument: { Statement: [Match.objectLike({ Principal: { Service: 'ssm.amazonaws.com' }, Condition: Match.objectLike({ StringEquals: { 'aws:SourceAccount': '111111111111' } }) })] },
    });
    const roles = t.findResources('AWS::IAM::Role', { Properties: { RoleName: 'meka-os-dev-server' } });
    const roleId = Object.keys(roles)[0];
    const policies = Object.values(t.findResources('AWS::IAM::Policy')).filter((p: any) =>
      JSON.stringify(p.Properties.Roles).includes(roleId)) as any[];
    const statements = policies.flatMap((p) => p.Properties.PolicyDocument.Statement);
    const actions = statements.flatMap((s: any) => ([] as string[]).concat(s.Action));
    expect(actions.some((a) => a.startsWith('secretsmanager:'))).toBe(false);
    expect(actions.some((a) => a === '*' || a.endsWith(':*'))).toBe(false);
    const ssm = statements.find((s: any) => ([] as string[]).concat(s.Action).includes('ssm:GetParameter'));
    expect(JSON.stringify(ssm.Resource)).toContain('parameter/meka-os/dev/*');
    expect(JSON.stringify(roles[roleId].Properties.ManagedPolicyArns)).toContain('AmazonSSMManagedInstanceCore');
    // The weekly snapshot (step 2): snapshot calls only, in this account and region; no instance or address changes.
    const lightsail = actions.filter((a) => a.startsWith('lightsail:')).sort();
    expect(lightsail).toEqual(['lightsail:CreateInstanceSnapshot', 'lightsail:DeleteInstanceSnapshot', 'lightsail:GetInstanceSnapshots']);
    const snap = statements.find((s: any) => ([] as string[]).concat(s.Action).includes('lightsail:DeleteInstanceSnapshot'));
    expect(JSON.stringify(snap.Resource)).toContain('arn:aws:lightsail:eu-west-2:111111111111:*');
  });
});

describe('the hosting switch (hosting cost cut, step 3)', () => {
  const host = 'ec2-203-0-113-7.eu-west-2.compute.amazonaws.com';
  const origins = (t: Template) => (Object.values(t.findResources('AWS::CloudFront::Distribution')) as any[])[0]
    .Properties.DistributionConfig.Origins;
  const count = (t: Template) => (Object.values(t.findResources('AWS::ECS::Service')) as any[])[0].Properties.DesiredCount;
  const server = (t: Template) => (Object.values(t.findResources('AWS::Lightsail::Instance')) as any[])[0];

  test('today: CloudFront reaches the load balancer, Fargate runs one task, a replaced server is deleted', () => {
    const t = synth();
    expect(origins(t)).toHaveLength(1);
    expect(JSON.stringify(origins(t)[0].DomainName)).toContain('Alb');
    expect(count(t)).toBe(1);
    expect(server(t).UpdateReplacePolicy).toBe('Delete');
  });

  test('switched: CloudFront reaches the server by name over HTTP with the origin header, Fargate at 0, the server kept', () => {
    const t = synth({ serverOrigin: host });
    const [o] = origins(t);
    expect(o.DomainName).toBe(host);
    expect(o.CustomOriginConfig).toMatchObject({ OriginProtocolPolicy: 'http-only', HTTPPort: 80 });
    expect(o.OriginCustomHeaders).toEqual([expect.objectContaining({ HeaderName: 'X-Origin-Verify' })]);
    expect(count(t)).toBe(0);
    expect(server(t).UpdateReplacePolicy).toBe('Retain');
    expect(server(t).DeletionPolicy).toBe('Retain');
    // The load balancer stays until step 4, so rolling back is pointing CloudFront at it again.
    t.resourceCountIs('AWS::ElasticLoadBalancingV2::LoadBalancer', 1);
  });

  test('mid-switch: CloudFront on the server while Fargate still runs one task', () => {
    expect(count(synth({ serverOrigin: host, fargateCount: 1 }))).toBe(1);
  });

  test("the deploy's context is read strictly", () => {
    expect(hostingFromContext(undefined)).toEqual({});
    expect(hostingFromContext('fargate')).toEqual({});
    expect(hostingFromContext(`server:${host}`)).toEqual({ serverOrigin: host });
    expect(hostingFromContext(`server:${host}`, '1')).toEqual({ serverOrigin: host, fargateCount: 1 });
    expect(() => hostingFromContext('server:')).toThrow();
    expect(() => hostingFromContext('server:example.com')).toThrow();
    expect(() => hostingFromContext('server:203.0.113.7')).toThrow();
    expect(() => hostingFromContext('lightsail')).toThrow();
    expect(() => hostingFromContext('fargate', '2')).toThrow();
  });
});
