#!/usr/bin/env python3
"""The small server's settings and keys (hosting cost cut, step 1 slice 1c; Meka 2027-01-01).

Run by the deploy workflow's `small-server` job, as the deploy role, after the service stack is deployed:

  settings <task-definition.json> <param-path>
      Reads the Fargate task's environment (what today's server runs with) and prints, as JSON:
        {"settings": "<KEY=VALUE lines for the small server>", "secrets": ["<Secrets Manager name>", ...]}
      Every *_SECRET id (a Secrets Manager ARN or name) becomes the matching Parameter Store path under <param-path>,
      which the app reads through SecretStores (slice 1a). The database and port lines are dropped: the server writes its
      own (Postgres on localhost). The enrolment token and CloudFront's origin header are added to the keys to copy.
      Nothing here is secret: ids and settings only.

  copy <param-path> <kms-key-arn> <secret-name>...
      Copies each Secrets Manager secret to a Parameter Store SecureString (standard tier, free) under <param-path>,
      encrypted with Navilife's data key. A copy is made only when the secret's current version differs from the one the
      parameter records in its description, so an unchanged key costs no read and no KMS call. Values never reach
      stdout, stderr or argv: each goes from one AWS CLI call's output to the next call's JSON request in a private
      temporary file on the single-use runner, deleted at once. A value over 4 KB
      (the standard tier's limit) is skipped with a warning (the advanced tier is a cost: Needs Meka).

  put-settings <param-path> <settings file>
      Writes the settings (no secrets) as a plain String parameter <param-path>/server/settings, only when changed.

  origin-name <address> <region>
      The host name CloudFront will use as the small server's origin (step 3: CloudFront takes a name, not an address):
      EC2's public name for the address (ec2-a-b-c-d.<region>.compute.amazonaws.com), else the address's reverse name,
      accepted only if it resolves back to the address. Says which, never the address or the name; writes `name=` to
      $GITHUB_OUTPUT when one is found. Exits 1 when none resolves (the choice then goes to Meka).

  --self-test
"""
import ipaddress
import json
import os
import socket
import re
import subprocess
import sys
import tempfile

# Settings the small server never takes from the Fargate task (it writes its own).
DROP = {"PORT", "MEKA_DB_URL", "MEKA_DB_USER", "MEKA_DB_PASSWORD", "MEKA_ENROL_TOKEN"}
# Keys the server needs that are not *_SECRET settings: name suffix under the prefix → parameter suffix.
EXTRA = ["enrol-token", "origin-verify"]
SM_ARN = re.compile(r"^arn:aws[\w-]*:secretsmanager:[\w-]+:\d{12}:secret:(?P<name>.+)-[A-Za-z0-9]{6}$")
LIMIT = 4096


def secret_name(value):
    """A Secrets Manager ARN or name → its name (the ARN carries a 6-character suffix)."""
    m = SM_ARN.match(value)
    return m.group("name") if m else value


def parameter_for(name, prefix, param_path):
    """`meka-os-dev/oauth/google` → `/meka-os/dev/oauth/google` (the name without the stack prefix, under the path)."""
    rest = name[len(prefix) + 1:] if name.startswith(prefix + "/") else name.replace("/", "-")
    return f"{param_path}/{rest}"


def settings(task_def, param_path):
    """Fargate environment → (settings lines, secret names to copy)."""
    prefix = "meka-os-" + param_path.rstrip("/").split("/")[-1]
    containers = task_def.get("taskDefinition", task_def).get("containerDefinitions", [])
    env = {e["name"]: e["value"] for c in containers[:1] for e in c.get("environment", [])}
    lines, names = [], []
    for k in sorted(env):
        if k in DROP:
            continue
        v = env[k]
        if k.endswith("_SECRET") and v and not v.startswith("/"):
            n = secret_name(v)
            names.append(n)
            v = parameter_for(n, prefix, param_path)
        if "\n" in v or "\r" in v:
            raise ValueError(f"{k} has a line break")
        lines.append(f"{k}={v}")
    for extra in EXTRA:
        names.append(f"{prefix}/{extra}")
    return "\n".join(lines) + "\n", sorted(set(names))


def aws(*args, check=True):
    """One AWS CLI call; its error text is kept to a first line with ids masked."""
    r = subprocess.run(["aws", *args], capture_output=True)
    if check and r.returncode != 0:
        first = (r.stderr.decode(errors="replace").strip().splitlines() or ["failed"])[0]
        raise RuntimeError(mask(first))
    return r


def put_parameter(payload):
    """put-parameter from a JSON request in a private temporary file (0600, deleted at once). The CLI refused the same
    JSON read from a pipe (file:///dev/stdin: "Invalid JSON received", deploy 2027-01-02), and argv is visible to every
    process. The runner is a fresh, single-use machine."""
    fd, path = tempfile.mkstemp(prefix="put-", suffix=".json")
    try:
        with os.fdopen(fd, "w") as f:
            json.dump(payload, f)
        aws("ssm", "put-parameter", "--cli-input-json", f"file://{path}")
    finally:
        os.unlink(path)


def mask(s):
    return re.sub(r"\b\d{12}\b|arn:aws[\w:/.\-*]*", "…", s)


def current_version(name):
    r = aws("secretsmanager", "describe-secret", "--secret-id", name, "--output", "json", check=False)
    if r.returncode != 0:
        return None
    stages = json.loads(r.stdout).get("VersionIdsToStages", {})
    return next((v for v, s in stages.items() if "AWSCURRENT" in s), None)


def recorded_version(param):
    r = aws("ssm", "describe-parameters", "--parameter-filters", f"Key=Name,Values={param}", "--output", "json")
    found = json.loads(r.stdout).get("Parameters", [])
    desc = found[0].get("Description", "") if found else ""
    m = re.search(r"version (\S+)", desc)
    return m.group(1) if m else None


def copy(param_path, key, names):
    prefix = "meka-os-" + param_path.rstrip("/").split("/")[-1]
    copied = same = 0
    problems = []
    for name in names:
        param = parameter_for(name, prefix, param_path)
        version = current_version(name)
        if version is None:
            print(f"::notice title=Small server keys::{name} isn't in Secrets Manager (not set up yet); skipped")
            continue
        if recorded_version(param) == version:
            same += 1
            continue
        # The value: from one CLI call's output into the next call's JSON request (put_parameter). Never printed.
        got = aws("secretsmanager", "get-secret-value", "--secret-id", name, "--version-id", version,
                  "--query", "SecretString", "--output", "json")
        value = json.loads(got.stdout)
        if len(value.encode()) > LIMIT:
            problems.append(f"{name} is over 4 KB, too big for the free tier of Parameter Store")
            continue
        put_parameter({
            "Name": param, "Value": value, "Type": "SecureString", "KeyId": key, "Overwrite": True,
            "Tier": "Standard", "Description": f"Copied from Secrets Manager {name}, version {version}",
        })
        del value
        copied += 1
    print(f"::notice title=Small server keys::{copied} copied to Parameter Store, {same} unchanged"
          + (f", {len(problems)} skipped" if problems else ""))
    for p in problems:
        print(f"::warning title=Small server keys::{p}")
    return 0


def put_settings(param_path, path):
    text = open(path).read()
    name = f"{param_path}/server/settings"
    r = aws("ssm", "get-parameter", "--name", name, "--query", "Parameter.Value", "--output", "text", check=False)
    if r.returncode == 0 and r.stdout.decode().rstrip("\n") == text.rstrip("\n"):
        print("::notice title=Small server settings::unchanged")
        return 0
    put_parameter({"Name": name, "Value": text, "Type": "String", "Overwrite": True, "Tier": "Standard",
                   "Description": "Navilife small server settings (no secrets; written by the deploy)"})
    print(f"::notice title=Small server settings::{len(text.splitlines())} settings written")
    return 0


def ec2_name(address, region):
    ip = ipaddress.IPv4Address(address)
    return f"ec2-{str(ip).replace('.', '-')}.{region}.compute.amazonaws.com"


def forward(name):
    try:
        return set(socket.gethostbyname_ex(name)[2])
    except OSError:
        return set()


def reverse(address):
    try:
        return socket.gethostbyaddr(address)[0]
    except OSError:
        return None


def pick_origin(address, region, fwd=forward, rev=reverse):
    """(name, how) for the first candidate that resolves back to the address, else (None, why)."""
    first = ec2_name(address, region)
    if address in fwd(first):
        return first, "EC2's public name for the address"
    back = rev(address)
    if back and address in fwd(back):
        return back.rstrip("."), "the address's reverse name"
    return None, "neither EC2's public name nor a reverse name resolves to the address"


def origin_name(address, region):
    name, how = pick_origin(address, region)
    if not name:
        print(f"::warning title=Hosting switch::CloudFront can't name the small server: {how}. Needs Meka: a name for it")
        return 1
    print(f"::notice title=Hosting switch::CloudFront can name the small server ({how}; it resolves back to the address)")
    out = os.environ.get("GITHUB_OUTPUT")
    if out:
        with open(out, "a") as f:
            f.write(f"name={name}\n")
    return 0


def self_test():
    arn = "arn:aws:secretsmanager:eu-west-2:111111111111:secret:meka-os-dev/oauth/google-AbC123"
    assert secret_name(arn) == "meka-os-dev/oauth/google"
    assert secret_name("meka-os-dev/rail/darwin") == "meka-os-dev/rail/darwin"
    assert parameter_for("meka-os-dev/ai/gemini", "meka-os-dev", "/meka-os/dev") == "/meka-os/dev/ai/gemini"
    assert parameter_for("other/thing", "meka-os-dev", "/meka-os/dev") == "/meka-os/dev/other-thing"
    td = {"taskDefinition": {"containerDefinitions": [{"environment": [
        {"name": "PORT", "value": "8080"},
        {"name": "MEKA_DB_URL", "value": "jdbc:postgresql://db.example:5432/meka?sslmode=require"},
        {"name": "MEKA_OAUTH_GOOGLE_SECRET", "value": arn},
        {"name": "MEKA_RAIL_DARWIN_SECRET", "value": "meka-os-dev/rail/darwin"},
        {"name": "MEKA_LIVE_BUDGET_GBP", "value": "15"},
        {"name": "MEKA_PUBLIC_URL", "value": "https://d111111abcdef8.cloudfront.net"},
    ]}]}}
    text, names = settings(td, "/meka-os/dev")
    assert text == ("MEKA_LIVE_BUDGET_GBP=15\nMEKA_OAUTH_GOOGLE_SECRET=/meka-os/dev/oauth/google\n"
                    "MEKA_PUBLIC_URL=https://d111111abcdef8.cloudfront.net\nMEKA_RAIL_DARWIN_SECRET=/meka-os/dev/rail/darwin\n"), text
    assert names == ["meka-os-dev/enrol-token", "meka-os-dev/oauth/google", "meka-os-dev/origin-verify",
                     "meka-os-dev/rail/darwin"], names
    assert "PORT" not in text and "DB_URL" not in text and "111111111111" not in text
    # The release publisher's PRIVATE key is never in the task's environment, so it is never copied.
    assert not any(n.endswith("/release-publisher") for n in names)
    assert mask("denied for arn:aws:iam::111111111111:role/x in 111111111111") == "denied for … in …"
    try:
        settings({"containerDefinitions": [{"environment": [{"name": "X", "value": "a\nb"}]}]}, "/meka-os/dev")
        raise AssertionError("a line break must be refused")
    except ValueError:
        pass
    assert ec2_name("3.8.10.200", "eu-west-2") == "ec2-3-8-10-200.eu-west-2.compute.amazonaws.com"
    try:
        ec2_name("3.8.10", "eu-west-2"); raise AssertionError("a bad address must be refused")
    except ValueError:
        pass
    good = {"ec2-3-8-10-200.eu-west-2.compute.amazonaws.com": {"3.8.10.200"}, "host.example.": {"3.8.10.200"}}
    fwd = lambda n: good.get(n, set())
    assert pick_origin("3.8.10.200", "eu-west-2", fwd, lambda a: None)[0] == "ec2-3-8-10-200.eu-west-2.compute.amazonaws.com"
    assert pick_origin("3.8.10.200", "eu-west-1", fwd, lambda a: "host.example.")[0] == "host.example"
    assert pick_origin("3.8.10.200", "eu-west-1", fwd, lambda a: "elsewhere.example")[0] is None
    assert pick_origin("3.8.10.201", "eu-west-2", fwd, lambda a: None)[0] is None
    print("small-server self-test ok")
    return 0


def main(argv):
    if argv[:1] == ["--self-test"]:
        return self_test()
    if argv[:1] == ["settings"] and len(argv) == 3:
        text, names = settings(json.load(open(argv[1])), argv[2])
        print(json.dumps({"settings": text, "secrets": names}))
        return 0
    if argv[:1] == ["copy"] and len(argv) >= 3:
        return copy(argv[1], argv[2], argv[3:])
    if argv[:1] == ["origin-name"] and len(argv) == 3:
        return origin_name(argv[1], argv[2])
    if argv[:1] == ["put-settings"] and len(argv) == 3:
        return put_settings(argv[1], argv[2])
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    try:
        sys.exit(main(sys.argv[1:]))
    except RuntimeError as e:
        print(f"::warning title=Small server::{e}")
        sys.exit(1)
