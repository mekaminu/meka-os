#!/usr/bin/env python3
"""Hosting cost cut, step 3: the fuller checks after the switch (and on every deploy's report).

    hosting-check.py URL --cli BACKEND_CLI --out FILE [--baseline FILE] [--strict]
    hosting-check.py --self-test

Five checks through Navilife's public address (CloudFront), each ok, off (not set up on that server) or fail:
  sync     a signed request reaches the app and its database      (the backend CLI's `publisher-hosting`)
  mail     the mail poll has had a turn in the last 10 minutes     (same)
  speech   Navilife's voice probe makes a clip                      (same)
  twilio   the call service's webhook reaches the app, which refuses an unsigned call (403 "forbidden")
  live     the Live call stream's WebSocket upgrades (101) through CloudFront and the server's proxy

The results go to --out as JSON. With --baseline (the same checks taken on today's server just before the switch),
--strict fails when a check that was ok before is not ok now: nothing that worked before the move may be broken by
it. Without a baseline, --strict fails on any `fail`. Without --strict the tool only reports (exit 0).
The publisher's key comes from MEKA_PUBLISHER_PRIVATE_KEY in the environment, never an argument. Prints GitHub
annotations; never an address or a key.
"""
import http.client
import json
import os
import subprocess
import sys
import urllib.parse

NAMES = ["sync", "mail", "speech", "twilio", "live"]
TWILIO_PATH = "/v1/voice/twilio/status"
LIVE_PATH = "/v1/voice/twilio/stream"


def _conn(url):
    u = urllib.parse.urlsplit(url)
    cls = http.client.HTTPSConnection if u.scheme == "https" else http.client.HTTPConnection
    return cls(u.hostname, u.port, timeout=15), u.path.rstrip("/")


def probe_twilio(url):
    """(status, body) of an unsigned webhook call."""
    c, base = _conn(url)
    try:
        c.request("POST", base + TWILIO_PATH, body="CallSid=CAcheck&CallStatus=completed",
                  headers={"Content-Type": "application/x-www-form-urlencoded"})
        r = c.getresponse()
        return r.status, r.read(200).decode("utf-8", "replace")
    finally:
        c.close()


def probe_live(url):
    """Status of a WebSocket upgrade on the Live call stream (closed at once; the server ends it after 10 s anyway)."""
    c, base = _conn(url)
    try:
        c.request("GET", base + LIVE_PATH, headers={
            "Connection": "Upgrade", "Upgrade": "websocket", "Sec-WebSocket-Version": "13",
            "Sec-WebSocket-Key": "bmF2aWxpZmUtY2hlY2sxMg==",
        })
        return c.getresponse().status, ""
    finally:
        c.close()


def twilio_check(status, body):
    if status == 403 and "forbidden" in body:
        return "ok", "the call service's webhook reaches the app, which refuses an unsigned call"
    if status == 404:
        return "off", "no call service on this server (404)"
    return "fail", f"the webhook answered {status}"


def live_check(status):
    if status == 101:
        return "ok", "the Live call stream's WebSocket opens through CloudFront"
    if status == 404:
        return "off", "no Live call stream on this server (404)"
    return "fail", f"the WebSocket upgrade answered {status}"


def parse_cli(text):
    """The CLI's `hosting <name> <state> <detail>` lines as {name: (state, detail)}."""
    out = {}
    for line in text.splitlines():
        parts = line.strip().split(" ", 3)
        if len(parts) >= 3 and parts[0] == "hosting" and parts[2] in ("ok", "off", "fail"):
            out[parts[1]] = (parts[2], parts[3] if len(parts) > 3 else "")
    return out


def regressions(now, baseline):
    """Checks ok before the switch and not ok now."""
    return [n for n in NAMES if baseline.get(n) == "ok" and now.get(n) != "ok"]


def verdict(results, baseline, strict):
    """(exit code, message)."""
    states = {n: results[n][0] for n in results}
    if baseline is not None:
        bad = regressions(states, baseline)
        if bad:
            return (1 if strict else 0), "worked before the switch, not now: " + ", ".join(bad)
        return 0, "everything that worked before the switch works now"
    bad = [n for n in NAMES if states.get(n) == "fail"]
    if bad:
        return (1 if strict else 0), "failing: " + ", ".join(bad)
    return 0, "no check failing"


def annotate(name, state, detail, strict):
    level = "notice" if state != "fail" else ("error" if strict else "warning")
    return f"::{level} title=Hosting check · {name}::{state} · {detail}".replace("%", "%25")


def run_checks(url, cli):
    results = {}
    try:
        p = subprocess.run([cli, "publisher-hosting", url], capture_output=True, text=True, timeout=600)
        got = parse_cli(p.stdout)
    except Exception as e:  # noqa: BLE001 - reported, never raised
        got = {}
        err = type(e).__name__
    else:
        err = f"exit {p.returncode}"
    for n in ("sync", "mail", "speech"):
        results[n] = got.get(n, ("fail", f"the checks' tool gave no answer ({err})"))
    for n, probe, judge in (("twilio", probe_twilio, lambda s, b: twilio_check(s, b)), ("live", probe_live, lambda s, b: live_check(s))):
        try:
            results[n] = judge(*probe(url))
        except Exception as e:  # noqa: BLE001
            results[n] = ("fail", f"no answer ({type(e).__name__})")
    return results


def main(argv):
    if argv[1:] == ["--self-test"]:
        return self_test()
    args = argv[1:]
    def opt(name):
        if name in args:
            i = args.index(name)
            return args[i + 1]
        return None
    url = args[0] if args and not args[0].startswith("--") else None
    cli, out, base = opt("--cli"), opt("--out"), opt("--baseline")
    strict = "--strict" in args
    if not url or not cli or not out:
        print("usage: hosting-check.py URL --cli BACKEND_CLI --out FILE [--baseline FILE] [--strict]", file=sys.stderr)
        return 2
    baseline = None
    if base:
        with open(base) as f:
            baseline = json.load(f)
    results = run_checks(url, cli)
    for n in NAMES:
        print(annotate(n, *results[n], strict))
    with open(out, "w") as f:
        json.dump({n: results[n][0] for n in NAMES}, f)
    code, msg = verdict(results, baseline, strict)
    level = "notice" if code == 0 and not msg.startswith(("failing", "worked before")) else ("error" if code else "warning")
    print(f"::{level} title=Hosting checks::{msg}")
    return code


def self_test():
    assert twilio_check(403, "forbidden")[0] == "ok"
    assert twilio_check(403, "<html>CloudFront</html>")[0] == "fail"  # the proxy's or CloudFront's refusal isn't the app's
    assert twilio_check(404, "unknown provider")[0] == "off"
    assert twilio_check(502, "")[0] == "fail"
    assert live_check(101)[0] == "ok" and live_check(404)[0] == "off" and live_check(400)[0] == "fail"
    got = parse_cli("noise\nhosting sync ok a signed request\nhosting mail fail the mail poll hasn't finished\nhosting speech off\n")
    assert got == {"sync": ("ok", "a signed request"), "mail": ("fail", "the mail poll hasn't finished"), "speech": ("off", "")}, got
    ok = {n: ("ok", "") for n in NAMES}
    assert verdict(ok, {n: "ok" for n in NAMES}, True)[0] == 0
    worse = dict(ok, live=("fail", "x"))
    assert verdict(worse, {n: "ok" for n in NAMES}, True)[0] == 1
    assert verdict(worse, {n: "ok" for n in NAMES}, False)[0] == 0  # reporting only
    # Off before and off after is no regression; off after ok is.
    assert verdict(dict(ok, twilio=("off", "")), dict({n: "ok" for n in NAMES}, twilio="off"), True)[0] == 0
    assert verdict(dict(ok, twilio=("off", "")), {n: "ok" for n in NAMES}, True)[0] == 1
    assert regressions({"sync": "ok", "mail": "fail"}, {"sync": "ok", "mail": "fail"}) == []
    assert verdict(worse, None, True)[0] == 1 and verdict(ok, None, True)[0] == 0
    assert annotate("live", "fail", "50% x", True).startswith("::error") and "50%25" in annotate("live", "fail", "50% x", True)
    assert annotate("live", "fail", "x", False).startswith("::warning")
    # End to end against a local server standing in for CloudFront and the app, with a fake CLI. Its annotations are
    # kept off the job's log, so CI shows no made-up errors.
    import contextlib
    import http.server
    import io
    import tempfile
    import threading

    class App(http.server.BaseHTTPRequestHandler):
        def do_POST(self):
            self.rfile.read(int(self.headers.get("Content-Length", 0)))
            self.send_response(403 if self.path == TWILIO_PATH else 404); self.end_headers(); self.wfile.write(b"forbidden")
        def do_GET(self):
            if self.path == LIVE_PATH and self.headers.get("Upgrade") == "websocket":
                self.send_response(101); self.send_header("Upgrade", "websocket"); self.send_header("Connection", "Upgrade"); self.end_headers()
            else:
                self.send_response(404); self.end_headers()
        def log_message(self, *a):
            pass

    srv = http.server.HTTPServer(("127.0.0.1", 0), App)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    url = f"http://127.0.0.1:{srv.server_port}"
    with tempfile.TemporaryDirectory() as d, contextlib.redirect_stdout(io.StringIO()):
        cli = os.path.join(d, "backend")
        with open(cli, "w") as f:
            f.write("#!/bin/sh\necho 'hosting sync ok s'\necho 'hosting mail ok m'\necho 'hosting speech ok v'\n")
        os.chmod(cli, 0o755)
        r = run_checks(url, cli)
        assert {n: r[n][0] for n in NAMES} == {n: "ok" for n in NAMES}, r
        out = os.path.join(d, "now.json")
        assert main(["x", url, "--cli", cli, "--out", out, "--strict"]) == 0
        base = os.path.join(d, "base.json")
        with open(base, "w") as f:
            json.dump({n: "ok" for n in NAMES}, f)
        assert main(["x", url, "--cli", cli, "--out", out, "--baseline", base, "--strict"]) == 0
        with open(cli, "w") as f:
            f.write("#!/bin/sh\nexit 3\n")
        assert main(["x", url, "--cli", cli, "--out", out, "--baseline", base, "--strict"]) == 1
        with open(out) as f:
            assert json.load(f)["sync"] == "fail"
    srv.shutdown()
    print("hosting-check self-test: ok")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
