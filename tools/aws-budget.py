#!/usr/bin/env python3
"""The monthly AWS spending alert (hosting cost cut, step 5; Meka 2027-01-01: "an AWS Budget alert at £15 that emails
him").

Keeps one AWS Budget, `navilife-monthly`, in Navilife's own account: a monthly cost budget of $19 (about £15, tax
included, as the bill shows it) that emails Meka when the month's actual cost passes it and when AWS forecasts the month
will. Budgets without actions cost nothing. Idempotent: run by the deploy workflow's `cost` job once a UTC day; it creates
the budget, or brings its limit, alerts and address back to these values, and touches no other budget.

His email address never enters this repository or a log (build plan rule 13): it is read at run time from the
Parameter Store parameter ALERT_PARAM (he or a build run with his say-so puts it there once), else from the account's
own billing contact (AWS → Account → Alternate contacts → Billing). With neither, the budget is still kept (it shows in
the Billing console) and the report says where to add the address. Nothing it prints carries the address, the account
number or an ARN; the address goes to the AWS CLI only through a file under $RUNNER_TEMP.

Usage: python3 tools/aws-budget.py            (needs AWS credentials; notices on stdout)
       python3 tools/aws-budget.py --self-test
"""
import json
import os
import re
import subprocess
import sys
import tempfile

NAME = "navilife-monthly"
LIMIT_USD = "19.0"  # about £15 at $1.27 to the pound, VAT included (Budgets counts tax unless told not to)
ALERT_PARAM = "/meka-os/dev/owner/alert-email"
ALERTS = [("ACTUAL", 100.0), ("FORECASTED", 100.0)]
EMAIL = re.compile(r"^[^@\s]+@[^@\s]+\.[^@\s]+$")
ID = re.compile(r"\b\d{12}\b|arn:aws[\w:/.\-*]*|[^@\s]+@[^@\s]+", re.I)


def mask(s):
    return ID.sub("…", s or "")


def desired_budget():
    return {
        "BudgetName": NAME,
        "BudgetLimit": {"Amount": LIMIT_USD, "Unit": "USD"},
        "TimeUnit": "MONTHLY",
        "BudgetType": "COST",
    }


def notification(kind, pct):
    return {"NotificationType": kind, "ComparisonOperator": "GREATER_THAN", "Threshold": pct,
            "ThresholdType": "PERCENTAGE"}


def same_amount(a, b):
    try:
        return abs(float(a) - float(b)) < 0.005
    except (TypeError, ValueError):
        return False


def plan(existing, notifications, subscribers, email):
    """What to change. existing: the budget (dict) or None; notifications: the budget's notifications; subscribers:
    {(type, threshold): [address, ...]}; email: the address to alert, or None. Returns a list of (op, args)."""
    ops = []
    if existing is None:
        ops.append(("create", {"budget": desired_budget(),
                               "alerts": [notification(k, p) for k, p in ALERTS] if email else []}))
        return ops
    limit = (existing.get("BudgetLimit") or {})
    if not same_amount(limit.get("Amount"), LIMIT_USD) or limit.get("Unit") != "USD" or \
            existing.get("TimeUnit") != "MONTHLY":
        ops.append(("update", {"budget": desired_budget()}))
    if not email:
        return ops
    have = {(n.get("NotificationType"), float(n.get("Threshold", 0))): n for n in notifications
            if n.get("ComparisonOperator") == "GREATER_THAN" and n.get("ThresholdType", "PERCENTAGE") == "PERCENTAGE"}
    for kind, pct in ALERTS:
        n = have.get((kind, pct))
        if n is None:
            ops.append(("add-alert", {"alert": notification(kind, pct)}))
            continue
        addrs = subscribers.get((kind, pct), [])
        if email not in addrs:
            if addrs:
                ops.append(("move-subscriber", {"alert": notification(kind, pct), "old": addrs[0]}))
            else:
                ops.append(("add-subscriber", {"alert": notification(kind, pct)}))
    return ops


def describe(ops, email):
    """The report's line: never the address."""
    where = "emails you" if email else "has no address to email yet"
    when = "when the month's cost passes it and when AWS forecasts it will"
    if not ops:
        head = f"unchanged: ${float(LIMIT_USD):.0f} a month (about £15, VAT included), {where}"
    else:
        done = {"create": "created", "update": "limit set", "add-alert": "alert added",
                "add-subscriber": "address added", "move-subscriber": "address changed"}
        head = ", ".join(dict.fromkeys(done[o] for o, _ in ops)) + \
            f": ${float(LIMIT_USD):.0f} a month (about £15, VAT included), {where}"
    return head + (f" {when}" if email else "")


class Aws:
    """The few AWS CLI calls this needs. Errors come back as (False, stderr); output is never printed whole."""

    def __init__(self, tmp):
        self.tmp = tmp

    def call(self, *args):
        p = subprocess.run(["aws", *args, "--output", "json"], capture_output=True, text=True)
        if p.returncode != 0:
            return False, p.stderr
        return True, json.loads(p.stdout) if p.stdout.strip() else {}

    def file(self, name, doc):
        path = os.path.join(self.tmp, name)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(doc, f)
        os.chmod(path, 0o600)
        return "file://" + path


def find_email(aws):
    ok, out = aws.call("ssm", "get-parameter", "--name", ALERT_PARAM, "--with-decryption")
    if ok:
        v = (out.get("Parameter") or {}).get("Value", "").strip()
        if EMAIL.match(v):
            return v, "Parameter Store"
    ok, out = aws.call("account", "get-alternate-contact", "--alternate-contact-type", "BILLING")
    if ok:
        v = (out.get("AlternateContact") or {}).get("EmailAddress", "").strip()
        if EMAIL.match(v):
            return v, "the account's billing contact"
    return None, None


def refused(err):
    if re.search(r"AccessDenied|not authorized|UnauthorizedOperation", err or "", re.I):
        return ("the deploy role may not manage budgets: it needs budgets:ViewBudget and budgets:ModifyBudget on "
                f"budget/{NAME} (and ssm:GetParameter on {ALERT_PARAM} to read the address)")
    return None


def run(aws, account):
    email, source = find_email(aws)
    ok, out = aws.call("budgets", "describe-budget", "--account-id", account, "--budget-name", NAME,
                       "--region", "us-east-1")
    if not ok and "NotFound" not in out:
        return False, out
    existing = out.get("Budget") if ok else None
    notes, subs = [], {}
    if existing is not None:
        ok, out = aws.call("budgets", "describe-notifications-for-budget", "--account-id", account,
                           "--budget-name", NAME, "--region", "us-east-1")
        if not ok:
            return False, out
        notes = out.get("Notifications", [])
        for n in notes:
            ok, out = aws.call("budgets", "describe-subscribers-for-notification", "--account-id", account,
                               "--budget-name", NAME, "--notification", aws.file("n.json", n), "--region", "us-east-1")
            if ok:
                subs[(n.get("NotificationType"), float(n.get("Threshold", 0)))] = \
                    [s.get("Address") for s in out.get("Subscribers", []) if s.get("SubscriptionType") == "EMAIL"]
    ops = plan(existing, notes, subs, email)
    sub = {"SubscriptionType": "EMAIL", "Address": email} if email else None
    for op, a in ops:
        base = ["budgets", None, "--account-id", account, "--region", "us-east-1"]
        if op == "create":
            args = ["create-budget", "--budget", aws.file("b.json", a["budget"])]
            if a["alerts"]:
                args += ["--notifications-with-subscribers",
                         aws.file("ns.json", [{"Notification": n, "Subscribers": [sub]} for n in a["alerts"]])]
        elif op == "update":
            args = ["update-budget", "--new-budget", aws.file("b.json", a["budget"])]
        elif op == "add-alert":
            args = ["create-notification", "--budget-name", NAME, "--notification", aws.file("n.json", a["alert"]),
                    "--subscribers", aws.file("s.json", [sub])]
        elif op == "add-subscriber":
            args = ["create-subscriber", "--budget-name", NAME, "--notification", aws.file("n.json", a["alert"]),
                    "--subscriber", aws.file("s.json", sub)]
        else:
            args = ["update-subscriber", "--budget-name", NAME, "--notification", aws.file("n.json", a["alert"]),
                    "--old-subscriber", aws.file("o.json", {"SubscriptionType": "EMAIL", "Address": a["old"]}),
                    "--new-subscriber", aws.file("s.json", sub)]
        base[1:2] = [args[0]]
        ok, out = aws.call(*base, *args[1:])
        if not ok:
            return False, out
    line = describe(ops, email)
    if source:
        line += f" (address from {source})"
    return True, line


def self_test():
    assert plan(None, [], {}, None) == [("create", {"budget": desired_budget(), "alerts": []})]
    c = plan(None, [], {}, "a@example.com")
    assert c[0][0] == "create" and [n["NotificationType"] for n in c[0][1]["alerts"]] == ["ACTUAL", "FORECASTED"]
    good = {"BudgetName": NAME, "BudgetLimit": {"Amount": "19.0", "Unit": "USD"}, "TimeUnit": "MONTHLY"}
    notes = [notification("ACTUAL", 100.0), notification("FORECASTED", 100.0)]
    subs = {("ACTUAL", 100.0): ["a@example.com"], ("FORECASTED", 100.0): ["a@example.com"]}
    assert plan(good, notes, subs, "a@example.com") == []
    assert plan(good, [], {}, None) == []
    moved = dict(good, BudgetLimit={"Amount": "50", "Unit": "USD"})
    assert plan(moved, notes, subs, "a@example.com") == [("update", {"budget": desired_budget()})]
    assert [o for o, _ in plan(good, notes[:1], subs, "a@example.com")] == ["add-alert"]
    assert [o for o, _ in plan(good, notes, {("ACTUAL", 100.0): ["b@example.com"]}, "a@example.com")] == \
        ["move-subscriber", "add-subscriber"]
    for ops, email in [([], "a@example.com"), (c, "a@example.com"), ([], None)]:
        line = describe(ops, email)
        assert "@" not in line and "$19 a month" in line, line
    assert describe(c, "x@y.z").startswith("created: $19 a month")
    assert "no address" in describe([], None)
    assert mask("arn:aws:budgets::123456789012:budget/x for me@example.com") == "… for …"
    assert "budgets:ModifyBudget" in refused("An error occurred (AccessDeniedException) when calling DescribeBudget")
    assert refused("Could not connect") is None

    class Fake:
        """Stands in for the AWS CLI: records calls, answers from a table."""
        def __init__(self, answers):
            self.answers, self.calls, self.tmp = answers, [], tempfile.mkdtemp()

        def call(self, *args):
            self.calls.append(args)
            return self.answers.get(args[1], (True, {}))

        file = Aws.file

    f = Fake({"get-parameter": (True, {"Parameter": {"Value": "a@example.com"}}),
              "describe-budget": (False, "NotFoundException: no budget")})
    ok, line = run(f, "000000000000")
    assert ok and line.startswith("created") and "Parameter Store" in line and "@" not in line, line
    made = [c for c in f.calls if c[1] == "create-budget"][0]
    ns = json.load(open(made[made.index("--notifications-with-subscribers") + 1][7:]))
    assert ns[0]["Subscribers"][0]["Address"] == "a@example.com" and "a@example.com" not in " ".join(made)
    f = Fake({"get-parameter": (False, "ParameterNotFound"), "get-alternate-contact": (False, "ResourceNotFound"),
              "describe-budget": (True, {"Budget": good}), "describe-notifications-for-budget": (True, {})})
    ok, line = run(f, "000000000000")
    assert ok and line.startswith("unchanged") and "no address" in line, line
    f = Fake({"describe-budget": (False, "AccessDeniedException")})
    assert run(f, "000000000000") == (False, "AccessDeniedException")
    print("aws-budget self-test ok")


def main(argv):
    if argv[1:] == ["--self-test"]:
        self_test()
        return 0
    with tempfile.TemporaryDirectory(dir=os.environ.get("RUNNER_TEMP")) as tmp:
        aws = Aws(tmp)
        ok, out = aws.call("sts", "get-caller-identity")
        if not ok:
            print("::warning title=AWS budget::couldn't read who the deploy role is; the next day's deploy tries again")
            return 0
        ok, out = run(aws, out["Account"])
    if ok:
        print(f"::notice title=AWS budget::{mask(out)}")
        if "no address" in out:
            print(f"::warning title=AWS budget::no address to email: put yours in Parameter Store as {ALERT_PARAM} "
                  "(SecureString), or set the account's billing contact; the next day's deploy adds it")
    else:
        why = refused(out)
        print(f"::warning title=AWS budget::{why or 'AWS Budgets could not be reached this time; the next day tries again'}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
