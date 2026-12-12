#!/usr/bin/env python3
"""Reference HTTPS backend implementing the FieldSync v1 API contract.

Usage (requires Python 3.10+ and an SSL certificate/key pair):
  # Generate a self-signed cert for local/LAN testing:
  openssl req -x509 -newkey rsa:2048 -keyout key.pem -out cert.pem -days 30 -nodes -subj "/CN=localhost"

  # Run over HTTPS with Bearer token authentication:
  set FIELDSYNC_API_TOKEN=replace-with-your-secret-token
  python backend/reference_server.py --host 0.0.0.0 --port 8443 --cert cert.pem --key key.pem
"""

from __future__ import annotations

import argparse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
import ssl
import threading
import time
from typing import Any


class InMemoryStore:
    def __init__(self) -> None:
        self.lock = threading.Lock()
        self.records: dict[str, dict[str, Any]] = {}
        self.idempotency_cache: dict[str, tuple[int, dict[str, Any]]] = {}
        self.attachments: dict[str, dict[str, Any]] = {}


STORE = InMemoryStore()


class FieldSyncHandler(BaseHTTPRequestHandler):
    server_version = "FieldSyncReference/1.0"

    def _expected_token(self) -> str:
        return os.environ.get("FIELDSYNC_API_TOKEN", "")

    def _is_authorized(self) -> bool:
        expected = self._expected_token()
        if not expected:
            return False
        auth = self.headers.get("Authorization", "")
        return auth == f"Bearer {expected}"

    def _send_json(self, code: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:
        if self.path == "/api/v1/health":
            if self._expected_token() and not self._is_authorized():
                self._send_json(401, {"message": "Unauthorized"})
                return
            self._send_json(200, {"status": "ok", "https": True, "timestamp": int(time.time() * 1000)})
            return

        if self.path == "/api/v1/submissions":
            if not self._is_authorized():
                self._send_json(401, {"message": "Unauthorized"})
                return
            with STORE.lock:
                self._send_json(200, {"records": list(STORE.records.values())})
            return

        self._send_json(404, {"message": "Not found"})

    def do_POST(self) -> None:
        if not self._is_authorized():
            self._send_json(401, {"message": "Unauthorized"})
            return

        content_len = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(content_len)

        if self.path == "/api/v1/attachments":
            idem_key = self.headers.get("Idempotency-Key", "")
            sha = self.headers.get("X-Content-SHA256", "")
            with STORE.lock:
                STORE.attachments[idem_key or str(time.time())] = {
                    "sizeBytes": len(raw),
                    "sha256": sha,
                    "receivedAt": int(time.time() * 1000),
                }
            self._send_json(201, {"url": f"https://localhost/attachments/{idem_key}"})
            return

        if self.path == "/api/v1/submissions":
            try:
                payload = json.loads(raw.decode("utf-8"))
            except json.JSONDecodeError:
                self._send_json(400, {"message": "Invalid JSON body"})
                return

            record_id = payload.get("recordId")
            if not record_id:
                self._send_json(422, {"message": "recordId is required"})
                return

            idem_key = self.headers.get("Idempotency-Key", payload.get("idempotencyKey", ""))
            base_server_ver = int(payload.get("baseServerVersion", 0))

            with STORE.lock:
                if idem_key and idem_key in STORE.idempotency_cache:
                    cached_code, cached_body = STORE.idempotency_cache[idem_key]
                    self._send_json(cached_code, cached_body)
                    return

                existing = STORE.records.get(record_id)
                if existing and existing["serverVersion"] > base_server_ver:
                    self._send_json(
                        409,
                        {
                            "serverVersion": existing["serverVersion"],
                            "message": "Server has a newer version of this record.",
                            "serverRecord": existing,
                        },
                    )
                    return

                new_version = (existing["serverVersion"] if existing else 0) + 1
                synced_at = int(time.time() * 1000)
                stored = {
                    **payload,
                    "serverVersion": new_version,
                    "syncedAt": synced_at,
                }
                STORE.records[record_id] = stored
                response_body = {"serverVersion": new_version, "syncedAt": synced_at}
                if idem_key:
                    STORE.idempotency_cache[idem_key] = (201, response_body)

            self._send_json(201, response_body)
            return

        self._send_json(404, {"message": "Not found"})


def main() -> None:
    parser = argparse.ArgumentParser(description="FieldSync HTTPS Reference Server")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8443)
    parser.add_argument("--cert", required=True, help="Path to TLS certificate PEM")
    parser.add_argument("--key", required=True, help="Path to TLS private key PEM")
    args = parser.parse_args()

    if not os.environ.get("FIELDSYNC_API_TOKEN"):
        raise SystemExit("ERROR: Set FIELDSYNC_API_TOKEN environment variable before starting.")

    httpd = ThreadingHTTPServer((args.host, args.port), FieldSyncHandler)
    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.load_cert_chain(certfile=args.cert, keyfile=args.key)
    httpd.socket = ctx.wrap_socket(httpd.socket, server_side=True)
    print(f"FieldSync HTTPS reference server listening on https://{args.host}:{args.port}")
    httpd.serve_forever()


if __name__ == "__main__":
    main()
