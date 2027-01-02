#!/usr/bin/env python3
"""Where the AWS money goes (hosting cost cut, step 0; Meka 2027-01-01).

Reads the JSON of one Cost Explorer call (GetCostAndUsage, MONTHLY, UnblendedCost, grouped by SERVICE and USAGE_TYPE,
from the first of last month to today) and prints the deploy report's lines: each month's total, its services largest
first, and each service's top usage types. Read-only; nothing here changes AWS.

The deploy role lives in Navilife's own member account, so everything Cost Explorer shows it is Navilife's; anything on
the bill beyond these totals belongs to the other account (see ADR-004). No account number, ARN or other identifier is
ever printed: usage types are AWS's own names (e.g. EUW2-PublicIPv4:InUseAddress), and anything that looks like an id is
masked anyway.

Cost Explorer charges $0.01 a request, so the deploy workflow calls it at most once a UTC day (a cache marker).

Usage: python3 tools/aws-cost-report.py <ce.json>     (notices on stdout, a table appended to $GITHUB_STEP_SUMMARY)
       python3 tools/aws-cost-report.py --error <stderr file>   (names what is missing when the call was refused)
       python3 tools/aws-cost-report.py --self-test
"""
import json
import os
import re
import sys

MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October",
          "November", "December"]

# What each AWS service is in Navilife's stack (infra/lib/meka-stack.ts), so the report reads without AWS's names.
WHAT = {
    "Amazon Relational Database Service": "the Postgres database (RDS)",
    "Elastic Load Balancing": "the load balancer in front of the server",
    "Amazon Elastic Load Balancing": "the load balancer in front of the server",
    "Amazon Elastic Container Service": "the server's container (Fargate)",
    "Amazon Virtual Private Cloud": "the network, mostly public IPv4 addresses",
    "EC2 - Other": "EC2 extras (public addresses, disks, data out)",
    "Amazon Elastic Compute Cloud - Compute": "EC2 servers",
    "AWS Secrets Manager": "the stored keys (Secrets Manager)",
    "AWS Key Management Service": "the encryption keys (KMS)",
    "Amazon Simple Storage Service": "the blobs bucket (S3)",
    "Amazon CloudFront": "the app's address (CloudFront)",
    "AmazonCloudWatch": "logs and metrics (CloudWatch)",
    "Amazon EC2 Container Registry (ECR)": "the server images (ECR)",
    "Amazon Lightsail": "the Lightsail server",
    "Amazon Polly": "Obi's fallback voice (Polly)",
    "Amazon Transcribe": "voice-message words (Transcribe)",
    "Amazon Simple Queue Service": "queues (SQS)",
    "AWS Cost Explorer": "this report's own look-ups",
    "Tax": "tax (VAT)",
}

ID = re.compile(r"\b\d{12}\b|arn:aws[\w:/.\-*]*|\b[0-9a-f]{20,}\b", re.I)


def mask(s):
    return ID.sub("…", s)


def money(amount, unit):
    sign = "$" if unit == "USD" else ("£" if unit == "GBP" else "")
    return f"{sign}{amount:,.2f}" + ("" if sign else f" {unit}")


def parse(doc):
    """[(label, total, unit, [(service, cost, [(usage type, cost)])])] per month, largest first, costs above a cent."""
    out = []
    for period in doc.get("ResultsByTime", []):
        start = period["TimePeriod"]["Start"]
        end = period["TimePeriod"]["End"]
        services = {}
        unit = "USD"
        for g in period.get("Groups", []):
            keys = g.get("Keys", [])
            service = keys[0] if keys else "?"
            usage = keys[1] if len(keys) > 1 else ""
            metric = g["Metrics"]["UnblendedCost"]
            cost = float(metric["Amount"])
            unit = metric.get("Unit", unit)
            s = services.setdefault(service, [0.0, {}])
            s[0] += cost
            s[1][usage] = s[1].get(usage, 0.0) + cost
        total = sum(v[0] for v in services.values())
        rows = []
        for name, (cost, usages) in sorted(services.items(), key=lambda kv: -kv[1][0]):
            if abs(cost) < 0.005:
                continue
            top = [(u, c) for u, c in sorted(usages.items(), key=lambda kv: -kv[1]) if abs(c) >= 0.005][:3]
            rows.append((name, cost, top))
        y, m, d = (int(x) for x in start.split("-"))
        ey, em, ed = (int(x) for x in end.split("-"))
        whole = d == 1 and ed == 1 and (ey * 12 + em) == (y * 12 + m + 1)
        label = f"{MONTHS[m - 1]} {y}" + ("" if whole else f" so far (to {end})")
        out.append((label, total, unit, rows))
    return out


def lines(doc):
    """The notices (title, message) and the markdown table."""
    notices = []
    md = ["## Where the AWS money goes", "",
          "Everything here is Navilife's own AWS account; anything else on the bill is the other account's.", ""]
    months = parse(doc)
    if not months:
        notices.append(("AWS cost", "Cost Explorer returned no months"))
    for label, total, unit, rows in months:
        parts = []
        md += [f"### {label}: {money(total, unit)}", "", "| Service | What it is | Cost | Top usage |", "|---|---|---:|---|"]
        for name, cost, top in rows:
            what = WHAT.get(name, "")
            usage = ", ".join(f"{mask(u)} {money(c, unit)}" for u, c in top)
            md.append(f"| {mask(name)} | {what} | {money(cost, unit)} | {usage} |")
            parts.append(f"{what or mask(name)} {money(cost, unit)}")
        md.append("")
        msg = f"total {money(total, unit)}" + (": " + "; ".join(parts[:8]) if parts else "")
        if len(parts) > 8:
            msg += f"; and {len(parts) - 8} more under a cent to a few"
        notices.append((f"AWS cost, {label}", msg))
        # The biggest line's top usage types, so the report says which part of a service is the money.
        if rows:
            name, cost, top = rows[0]
            notices.append((f"AWS cost, {label}, largest",
                            f"{WHAT.get(name, mask(name))} {money(cost, unit)}: " +
                            ", ".join(f"{mask(u)} {money(c, unit)}" for u, c in top)))
    if doc.get("NextPageToken"):
        notices.append(("AWS cost", "more rows than one page; only the first page is shown (each page is $0.01)"))
    return notices, md


def annotate(title, msg):
    esc = lambda s: s.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
    return f"::notice title={esc(title).replace(',', '%2C').replace(':', '%3A')}::{esc(msg)}"


def refused(err):
    """What to ask Meka for when the call was refused, or None when it's not a permission problem."""
    e = err or ""
    if re.search(r"not enabled for cost explorer|Cost Explorer.*(not|hasn't been) enabled|DataUnavailable", e, re.I):
        return ("Cost Explorer isn't switched on for Navilife's account: in the main (paying) account's Billing → "
                "Cost Explorer, enable it, and under Billing preferences allow member accounts to see their own costs")
    if re.search(r"AccessDenied|not authorized|UnauthorizedOperation|linked account", e, re.I):
        return ("the deploy role may not read costs: it needs ce:GetCostAndUsage, and the main (paying) account must "
                "allow member accounts to see their own costs (Billing preferences)")
    return None


def self_test():
    doc = {"ResultsByTime": [
        {"TimePeriod": {"Start": "2026-12-01", "End": "2027-01-01"}, "Groups": [
            {"Keys": ["Amazon Relational Database Service", "EUW2-InstanceUsage:db.t4g.micro"],
             "Metrics": {"UnblendedCost": {"Amount": "13.10", "Unit": "USD"}}},
            {"Keys": ["Amazon Relational Database Service", "EUW2-RDS:GP3-Storage"],
             "Metrics": {"UnblendedCost": {"Amount": "2.30", "Unit": "USD"}}},
            {"Keys": ["Amazon Virtual Private Cloud", "EUW2-PublicIPv4:InUseAddress"],
             "Metrics": {"UnblendedCost": {"Amount": "11.16", "Unit": "USD"}}},
            {"Keys": ["Elastic Load Balancing", "EUW2-LoadBalancerUsage"],
             "Metrics": {"UnblendedCost": {"Amount": "18.75", "Unit": "USD"}}},
            {"Keys": ["Amazon Simple Storage Service", "EUW2-Requests-Tier1 arn:aws:s3:::bucket-123456789012"],
             "Metrics": {"UnblendedCost": {"Amount": "0.001", "Unit": "USD"}}},
            {"Keys": ["Mystery 123456789012", "X"], "Metrics": {"UnblendedCost": {"Amount": "1", "Unit": "USD"}}},
        ]},
        {"TimePeriod": {"Start": "2027-01-01", "End": "2027-01-02"}, "Groups": [
            {"Keys": ["Elastic Load Balancing", "EUW2-LoadBalancerUsage"],
             "Metrics": {"UnblendedCost": {"Amount": "0.60", "Unit": "USD"}}},
        ]},
    ]}
    months = parse(doc)
    assert [m[0] for m in months] == ["December 2026", "January 2027 so far (to 2027-01-02)"], months
    label, total, unit, rows = months[0]
    assert abs(total - 46.311) < 1e-6, total
    assert [r[0] for r in rows] == ["Elastic Load Balancing", "Amazon Relational Database Service",
                                    "Amazon Virtual Private Cloud", "Mystery 123456789012"], rows
    assert [u for u, _ in rows[1][2]] == ["EUW2-InstanceUsage:db.t4g.micro", "EUW2-RDS:GP3-Storage"]
    notices, md = lines(doc)
    text = "\n".join(t + " " + m for t, m in notices) + "\n".join(md)
    assert "123456789012" not in text and "arn:aws" not in text, text
    assert notices[0] == ("AWS cost, December 2026", "total $46.31: the load balancer in front of the server $18.75; "
                          "the Postgres database (RDS) $15.40; the network, mostly public IPv4 addresses $11.16; "
                          "Mystery … $1.00"), notices[0]
    assert notices[1][1].startswith("the load balancer in front of the server $18.75: EUW2-LoadBalancerUsage $18.75")
    assert annotate("AWS cost, a: b", "x\ny") == "::notice title=AWS cost%2C a%3A b::x%0Ay"
    assert "ce:GetCostAndUsage" in refused("An error occurred (AccessDeniedException) when calling GetCostAndUsage")
    assert "enable it" in refused("User not enabled for cost explorer access")
    assert refused("Could not connect to the endpoint URL") is None
    print("aws-cost-report self-test ok")


def main(argv):
    if argv[1:] == ["--self-test"]:
        self_test()
        return 0
    if len(argv) == 3 and argv[1] == "--error":
        err = open(argv[2], encoding="utf-8", errors="replace").read()
        why = refused(err)
        if why:
            print(f"::warning title=AWS cost::Cost Explorer refused the look-up; {why}")
        else:
            print("::warning title=AWS cost::Cost Explorer couldn't be reached this time; the next day's deploy tries again")
        return 0
    doc = json.load(open(argv[1], encoding="utf-8"))
    notices, md = lines(doc)
    for t, m in notices:
        print(annotate(t, m))
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as f:
            f.write("\n".join(md) + "\n")
    else:
        print("\n".join(md))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
