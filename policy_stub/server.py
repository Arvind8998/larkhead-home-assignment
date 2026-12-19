"""Larkfield contact-policy service (local stub).

Run:  python3 policy_stub/server.py --data ./data --port 8080
Needs Python 3.9+ and nothing else.
"""
import argparse
import csv
import json
import os
import random
import threading
from datetime import datetime, timedelta
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from zoneinfo import ZoneInfo

CHANNELS = {"email", "sms", "push", "in_app"}
CATEGORIES = {"marketing", "engagement", "clinical", "transactional"}


def parse_ts(s):
    return datetime.fromisoformat(s.replace("Z", "+00:00"))


class Policy:
    def __init__(self, data_dir):
        self.members = {}
        with open(os.path.join(data_dir, "members.csv")) as f:
            for r in csv.DictReader(f):
                self.members[r["member_id"]] = r
        self.consent = {}
        with open(os.path.join(data_dir, "consent_events.csv")) as f:
            for r in csv.DictReader(f):
                self.consent.setdefault((r["member_id"], r["channel"]), []).append((parse_ts(r["occurred_at"]), r["event"]))
        for v in self.consent.values():
            v.sort()
        self.sent = {}
        with open(os.path.join(data_dir, "outreach_log.csv")) as f:
            for r in csv.DictReader(f):
                if r["source_system"] != "coach":
                    self.sent.setdefault(r["member_id"], []).append(parse_ts(r["sent_at"]))
        self.lock = threading.Lock()
        self.rng = random.Random(7)

    def check(self, body):
        mid, ch, cat, send_at = body.get("member_id"), body.get("channel"), body.get("category"), body.get("send_at")
        if not (mid and ch and cat and send_at):
            return 400, {"error": "member_id, channel, category and send_at are required"}
        if ch not in CHANNELS:
            return 400, {"error": f"channel must be one of {sorted(CHANNELS)}"}
        if cat not in CATEGORIES:
            return 400, {"error": f"category must be one of {sorted(CATEGORIES)}"}
        try:
            t = parse_ts(send_at)
        except ValueError:
            return 400, {"error": "send_at must be an ISO-8601 timestamp, e.g. 2026-11-29T15:00:00Z"}
        m = self.members.get(mid)
        if m is None:
            return 404, {"error": "unknown member_id"}
        with self.lock:
            if self.rng.random() < 0.02:
                return 503, {"error": "temporarily unavailable, retry later"}
        if m["status"] != "active":
            return 200, self._res("block", "member_not_active")
        hist = [e for ts, e in self.consent.get((mid, ch), []) if ts <= t]
        if hist and hist[-1] == "opt_out":
            return 200, self._res("block", "opted_out")
        if not m["timezone"]:
            return 200, self._res("block", "timezone_unknown")
        local = t.astimezone(ZoneInfo(m["timezone"]))
        if local.hour >= 21 or local.hour < 8:
            return 200, self._res("block", "quiet_hours")
        with self.lock:
            recent = [s for s in self.sent.get(mid, []) if t - timedelta(hours=24) < s <= t + timedelta(hours=24)]
            if recent:
                return 200, self._res("block", "frequency_limit")
            self.sent.setdefault(mid, []).append(t)
        return 200, self._res("allow", None)

    @staticmethod
    def _res(decision, reason):
        out = {"decision": decision}
        if reason:
            out["reason"] = reason
        return out


def make_handler(policy):
    class H(BaseHTTPRequestHandler):
        def _send(self, code, obj):
            data = json.dumps(obj).encode()
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_POST(self):
            if self.path != "/check":
                return self._send(404, {"error": "not found"})
            try:
                n = int(self.headers.get("Content-Length", 0))
                body = json.loads(self.rfile.read(n) or b"{}")
            except (ValueError, json.JSONDecodeError):
                return self._send(400, {"error": "body must be JSON"})
            code, obj = policy.check(body)
            self._send(code, obj)

        def do_GET(self):
            if self.path == "/health":
                return self._send(200, {"status": "ok"})
            self._send(404, {"error": "not found"})

        def log_message(self, *a):
            pass

    return H


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", default=os.path.join(os.path.dirname(__file__), "..", "data"))
    ap.add_argument("--port", type=int, default=8080)
    a = ap.parse_args()
    p = Policy(a.data)
    print(f"Contact-policy stub listening on http://localhost:{a.port}  (POST /check, GET /health)")
    ThreadingHTTPServer(("0.0.0.0", a.port), make_handler(p)).serve_forever()
