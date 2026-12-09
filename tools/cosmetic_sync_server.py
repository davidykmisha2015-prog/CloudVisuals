#!/usr/bin/env python3
"""
CloudVisuals — легкий сервер синхронізації 3D-косметики (без зовнішніх залежностей).

Запуск:
    python3 tools/cosmetic_sync_server.py
    python3 tools/cosmetic_sync_server.py --host 0.0.0.0 --port 8765

Для гри з друзями без VPS можна прокинути порт через playit.gg / ngrok / Radmin VPN
і вставити отриманий URL в ClickGUI -> Клієнт -> CosmeticSync -> Сервер.
"""

import argparse
import json
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TTL_SECONDS = 15.0
LOCK = threading.Lock()
# rooms[room][uuid] = {"name": str, "hat": str, "wings": str, "pet": str, "ts": float}
ROOMS: dict[str, dict[str, dict]] = {}


def prune_locked(now: float) -> None:
    empty_rooms = []
    for room, players in ROOMS.items():
        expired = [uid for uid, data in players.items() if now - data["ts"] > TTL_SECONDS]
        for uid in expired:
            name = players[uid].get("name", uid)
            del players[uid]
            print(f"[CosmeticSync] - {name} (timeout, room={room})", flush=True)
        if not players:
            empty_rooms.append(room)
    for room in empty_rooms:
        del ROOMS[room]


class SyncHandler(BaseHTTPRequestHandler):
    def log_message(self, fmt: str, *args) -> None:
        return  # quiet HTTP logs

    def _read_json(self) -> dict | None:
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if length <= 0 or length > 16384:
                return None
            raw = self.rfile.read(length)
            parsed = json.loads(raw.decode("utf-8"))
            return parsed if isinstance(parsed, dict) else None
        except Exception:
            return None

    def _send_json(self, code: int, payload: dict) -> None:
        body = json.dumps(payload, separators=(",", ":")).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:
        if self.path == "/health" or self.path == "/":
            with LOCK:
                prune_locked(time.monotonic())
                total = sum(len(p) for p in ROOMS.values())
            self._send_json(200, {"status": "ok", "online": total})
        else:
            self._send_json(404, {"error": "not_found"})

    def do_POST(self) -> None:
        data = self._read_json()
        if data is None:
            self._send_json(400, {"error": "invalid_json"})
            return

        room = str(data.get("room") or "global").strip()[:32] or "global"
        uid = str(data.get("uuid") or "").strip().lower()[:64]
        name = str(data.get("name") or "").strip()[:32]
        key = uid or f"name:{name.lower()}"
        if not key or key == "name:":
            self._send_json(400, {"error": "missing_identity"})
            return

        now = time.monotonic()
        if self.path == "/leave":
            with LOCK:
                players = ROOMS.get(room)
                if players and key in players:
                    del players[key]
                    print(f"[CosmeticSync] - {name or key} (left room={room})", flush=True)
                prune_locked(now)
            self._send_json(200, {"ok": True})
            return

        if self.path == "/sync":
            entry = {
                "name": name,
                "hat": str(data.get("hat") or "").strip()[:64],
                "wings": str(data.get("wings") or "").strip()[:64],
                "pet": str(data.get("pet") or "").strip()[:64],
                "ts": now,
            }
            with LOCK:
                prune_locked(now)
                players = ROOMS.setdefault(room, {})
                prev = players.get(key)
                players[key] = entry
                if prev is None:
                    print(f"[CosmeticSync] + {name or key} joined room={room}", flush=True)
                elif (prev["hat"], prev["wings"], prev["pet"]) != (entry["hat"], entry["wings"], entry["pet"]):
                    print(
                        f"[CosmeticSync] ~ {name or key}: hat={entry['hat'] or '-'} "
                        f"wings={entry['wings'] or '-'} pet={entry['pet'] or '-'}",
                        flush=True,
                    )
                snapshot = {
                    k: {"name": v["name"], "hat": v["hat"], "wings": v["wings"], "pet": v["pet"]}
                    for k, v in players.items()
                }
            self._send_json(200, {"players": snapshot})
            return

        self._send_json(404, {"error": "not_found"})


def main() -> None:
    parser = argparse.ArgumentParser(description="CloudVisuals Cosmetic Sync Server")
    parser.add_argument("--host", default="0.0.0.0", help="Bind host (default: 0.0.0.0)")
    parser.add_argument("--port", type=int, default=8765, help="Bind port (default: 8765)")
    args = parser.parse_args()

    server = ThreadingHTTPServer((args.host, args.port), SyncHandler)
    print(f"[CosmeticSync] Server listening on http://{args.host}:{args.port}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[CosmeticSync] Stopped.", flush=True)
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
