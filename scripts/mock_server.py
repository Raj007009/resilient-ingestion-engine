#!/usr/bin/env python3
"""Tiny local API for trying the ingestion engine without a real service.

Serves 25 records with cursor pagination, requires Basic Auth (alice / s3cret), and is
deliberately flaky: page 2 answers 429 once and page 3 answers 503 once, so you can watch
the retry logic work.

Usage: python3 scripts/mock_server.py [port]    (default port 8080)
"""
import base64
import json
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import parse_qs, urlparse

USER, PASSWORD = "alice", "s3cret"
PAGE_SIZE, TOTAL = 10, 25
RECORDS = [{"id": i, "name": f"Record {i}", "active": i % 2 == 0} for i in range(1, TOTAL + 1)]
EXPECTED_AUTH = "Basic " + base64.b64encode(f"{USER}:{PASSWORD}".encode()).decode()
failures_left = {"page-2": ("429", 1), "page-3": ("503", 1)}


class Handler(BaseHTTPRequestHandler):
    def _send(self, status, payload):
        body = json.dumps(payload).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        url = urlparse(self.path)
        if url.path != "/v1/records":
            return self._send(404, {"error": "not found"})
        if self.headers.get("Authorization") != EXPECTED_AUTH:
            return self._send(401, {"error": "bad credentials"})

        cursor = parse_qs(url.query).get("cursor", [None])[0]
        if cursor in failures_left:
            status, remaining = failures_left[cursor]
            if remaining > 0:
                failures_left[cursor] = (status, remaining - 1)
                return self._send(int(status), {"error": "temporary failure, try again"})

        page = 1 if cursor is None else int(cursor.split("-")[1])
        start = (page - 1) * PAGE_SIZE
        chunk = RECORDS[start:start + PAGE_SIZE]
        next_cursor = f"page-{page + 1}" if start + PAGE_SIZE < TOTAL else None
        self._send(200, {"data": chunk, "next_cursor": next_cursor})

    def log_message(self, fmt, *args):
        print(f"[mock-api] {self.command} {self.path} -> {args[1]}")


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8080
    print(f"Mock API on http://localhost:{port}/v1/records  (user={USER}, password={PASSWORD})")
    HTTPServer(("127.0.0.1", port), Handler).serve_forever()
