import * as fs from 'fs';
import * as path from 'path';
import * as cdk from 'aws-cdk-lib';
import * as ecr from 'aws-cdk-lib/aws-ecr';
import * as iam from 'aws-cdk-lib/aws-iam';
import * as kms from 'aws-cdk-lib/aws-kms';
import * as lightsail from 'aws-cdk-lib/aws-lightsail';
import * as s3 from 'aws-cdk-lib/aws-s3';
import * as sqs from 'aws-cdk-lib/aws-sqs';
import * as cr from 'aws-cdk-lib/custom-resources';
import { Construct } from 'constructs';

/** The first-boot script. Pinned by a test: changing it makes Lightsail replace the server. */
/** Bumped only with a deliberate change to bootstrap.sh (which replaces the server). */
export const SERVER_GENERATION = 2;

export const BOOTSTRAP_PATH = path.join(__dirname, '..', 'server', 'bootstrap.sh');

export interface SmallServerProps {
  /** `meka-os-<env>`: names and the Parameter Store path (`/meka-os/<env>/...`). */
  readonly prefix: string;
  readonly key: kms.IKey;
  readonly blobs: s3.IBucket;
  readonly jobs: sqs.IQueue;
  readonly repo: ecr.IRepository;
  /** Lightsail plan. `micro_3_0` = 1 GB, 2 vCPU, 40 GB, public IPv4 (about $7 a month). */
  readonly bundleId?: string;
  /** True once the switch has made it Navilife's live server (step 3): it then holds his data and is never replaced away. */
  readonly live?: boolean;
}

/**
 * Hosting cost cut, step 1 (Meka 2027-01-01): ONE Lightsail server in London that will run the same container and
 * Postgres 17 together, in place of the load balancer, Fargate and RDS. Built beside today's stack; nothing points at
 * it until the move (step 3).
 *
 * - Lightsail 1 GB plan with a static address (free while attached, so the origin survives a stop/start). Disks are
 *   encrypted at rest by Lightsail.
 * - Firewall: port 80 (the proxy, which rejects anything without CloudFront's origin header) and SSH from Lightsail's
 *   browser client only. Nothing else.
 * - No SSH keys in use and no long-lived AWS keys: the server registers with Systems Manager through a single-use
 *   hybrid activation (24 hours, one registration); the agent then holds short-lived credentials for the server role
 *   and rotates them itself. The deploy runs setup.sh and, later, deploys over Run Command (standard tier, free).
 * - The server role can read only this app's Parameter Store path, use the data key, the blobs bucket, the jobs
 *   queue, pull this app's image, and the speech services the app already uses. No Secrets Manager.
 * - Retained on stack deletion: after the move it holds the live database.
 */
export class SmallServer extends Construct {
  readonly role: iam.Role;
  readonly instance: lightsail.CfnInstance;
  readonly staticIp: lightsail.CfnStaticIp;

  constructor(scope: Construct, id: string, props: SmallServerProps) {
    super(scope, id);
    const stack = cdk.Stack.of(this);
    // Its name carries the first-boot script's generation: a new bootstrap.sh replaces the server, and Lightsail names
    // are unique, so the new one needs a new name (generation 2, 2027-01-02: the first never registered).
    const name = `${props.prefix}-server-${SERVER_GENERATION}`;
    const roleName = `${props.prefix}-server`;
    const paramPath = `/${props.prefix.replace(/^meka-os-/, 'meka-os/')}`;

    this.role = new iam.Role(this, 'Role', {
      roleName,
      description: 'Navilife small server (via the Systems Manager agent). Never shared with trading systems.',
      assumedBy: new iam.ServicePrincipal('ssm.amazonaws.com', {
        conditions: {
          StringEquals: { 'aws:SourceAccount': stack.account },
          ArnLike: { 'aws:SourceArn': `arn:aws:ssm:${stack.region}:${stack.account}:*` },
        },
      }),
      managedPolicies: [iam.ManagedPolicy.fromAwsManagedPolicyName('AmazonSSMManagedInstanceCore')],
    });
    this.role.addToPrincipalPolicy(new iam.PolicyStatement({
      actions: ['ssm:GetParameter', 'ssm:GetParameters', 'ssm:GetParametersByPath'],
      resources: [
        `arn:aws:ssm:${stack.region}:${stack.account}:parameter${paramPath}`,
        `arn:aws:ssm:${stack.region}:${stack.account}:parameter${paramPath}/*`,
      ],
    }));
    props.key.grantEncryptDecrypt(this.role);
    props.blobs.grantReadWrite(this.role);
    props.jobs.grantSendMessages(this.role);
    props.jobs.grantConsumeMessages(this.role);
    props.repo.grantPull(this.role);
    // The same speech calls the Fargate task may make (Polly's and Transcribe's actions have no resource scoping).
    this.role.addToPrincipalPolicy(new iam.PolicyStatement({
      actions: ['polly:SynthesizeSpeech', 'polly:DescribeVoices'],
      resources: ['*'],
    }));
    this.role.addToPrincipalPolicy(new iam.PolicyStatement({
      actions: ['transcribe:StartTranscriptionJob', 'transcribe:GetTranscriptionJob', 'transcribe:DeleteTranscriptionJob'],
      resources: ['*'],
    }));
    // Step 2: the weekly snapshot of this server, the newest 2 kept (backup.sh `snapshot`). Lightsail's ARNs carry ids
    // not names, so this is scoped to this account's Lightsail in this region (the account holds nothing but
    // Navilife); backup.sh only ever creates or deletes snapshots of this server named `<server>-weekly-<time>`.
    this.role.addToPrincipalPolicy(new iam.PolicyStatement({
      actions: ['lightsail:CreateInstanceSnapshot', 'lightsail:DeleteInstanceSnapshot'],
      resources: [`arn:aws:lightsail:${stack.region}:${stack.account}:*`],
    }));
    this.role.addToPrincipalPolicy(new iam.PolicyStatement({
      actions: ['lightsail:GetInstanceSnapshots'], // no resource scoping for a list
      resources: ['*'],
    }));

    // Single-use hybrid activation (created once; default expiry 24 hours). Its properties never change, so it is
    // never re-created on later deploys; deleting the stack's resource deletes the activation.
    // A new logical id per generation: a fresh activation for the new server, and the old one deleted.
    const activation = new cr.AwsCustomResource(this, `Activation${SERVER_GENERATION}`, {
      onCreate: {
        service: 'SSM',
        action: 'createActivation',
        parameters: {
          IamRole: this.role.roleName,
          RegistrationLimit: 1,
          DefaultInstanceName: name,
          Description: 'Navilife small server, first boot',
        },
        physicalResourceId: cr.PhysicalResourceId.fromResponse('ActivationId'),
      },
      onDelete: {
        service: 'SSM',
        action: 'deleteActivation',
        parameters: { ActivationId: new cr.PhysicalResourceIdReference() },
        ignoreErrorCodesMatching: 'InvalidActivation',
      },
      policy: cr.AwsCustomResourcePolicy.fromStatements([
        new iam.PolicyStatement({ actions: ['ssm:CreateActivation', 'ssm:DeleteActivation'], resources: ['*'] }),
        new iam.PolicyStatement({ actions: ['iam:PassRole'], resources: [this.role.roleArn] }),
      ]),
      installLatestAwsSdk: false,
    });
    activation.node.addDependency(this.role);

    const userData = fs.readFileSync(BOOTSTRAP_PATH, 'utf8')
      .replace('@@ACTIVATION_CODE@@', activation.getResponseField('ActivationCode'))
      .replace('@@ACTIVATION_ID@@', activation.getResponseField('ActivationId'))
      .replace('@@REGION@@', stack.region);

    this.instance = new lightsail.CfnInstance(this, 'Instance', {
      instanceName: name,
      availabilityZone: `${stack.region}a`,
      blueprintId: 'ubuntu_24_04',
      bundleId: props.bundleId ?? 'micro_3_0',
      userData,
      networking: {
        ports: [
          { fromPort: 80, toPort: 80, protocol: 'tcp', cidrs: ['0.0.0.0/0'], ipv6Cidrs: ['::/0'], commonName: 'origin' },
          { fromPort: 22, toPort: 22, protocol: 'tcp', cidrListAliases: ['lightsail-connect'], commonName: 'browser-ssh' },
        ],
      },
    });
    this.instance.applyRemovalPolicy(cdk.RemovalPolicy.RETAIN);
    // Until the move (step 3) the server holds nothing, so a replaced server (a new generation) is deleted, not left
    // running and billed. From the switch on it holds his data, so a replaced one is kept (RETAIN).
    this.instance.cfnOptions.updateReplacePolicy = props.live ? cdk.CfnDeletionPolicy.RETAIN : cdk.CfnDeletionPolicy.DELETE;

    this.staticIp = new lightsail.CfnStaticIp(this, 'Address', {
      staticIpName: `${props.prefix}-server-ip`, // fixed: the address outlives any one server
      attachedTo: this.instance.ref,
    });
    this.staticIp.applyRemovalPolicy(cdk.RemovalPolicy.RETAIN);

    new cdk.CfnOutput(stack, 'SmallServerName', { value: name });
    new cdk.CfnOutput(stack, 'SmallServerAddress', { value: this.staticIp.attrIpAddress });
    new cdk.CfnOutput(stack, 'SmallServerParameterPath', { value: paramPath });
  }
}
