#!/usr/bin/env python3
"""Exercises the screenshot channel end to end with a fake game client: it long-polls the
endpoint like the real client mod, answers one request with a PNG and another with an error."""
import json, struct, sys, threading, time, urllib.request, zlib, base64
sys.stdout.reconfigure(line_buffering=True)

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8643"
MCP = BASE + "/mcp"
failures = 0

def check(name, cond, detail=""):
    global failures
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + str(detail)[:260]))
    if not cond:
        failures += 1

def call(tool, **args):
    body = {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": tool, "arguments": args}}
    req = urllib.request.Request(MCP, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    r = json.load(urllib.request.urlopen(req, timeout=120))["result"]
    text = next(c["text"] for c in r["content"] if c["type"] == "text")
    image = next((c for c in r["content"] if c["type"] == "image"), None)
    return r["isError"], text, r.get("structuredContent"), image

def tiny_png(w=64, h=48, rgb=(200, 30, 30)):
    raw = b"".join(b"\x00" + bytes(rgb) * w for _ in range(h))
    def chunk(tag, data):
        c = tag + data
        return struct.pack(">I", len(data)) + c + struct.pack(">I", zlib.crc32(c) & 0xffffffff)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")

PNG = tiny_png()
seen = []
stop = False
import os
NAME = "FakePlayer%d" % (os.getpid() % 10000)

def fake_client(name, fail_first=False):
    failed = [False]
    while not stop:
        try:
            req = urllib.request.Request(BASE + "/client/poll?player=" + name)
            with urllib.request.urlopen(req, timeout=40) as res:
                if res.status != 200 or stop:
                    continue
                r = json.load(res)
            seen.append(r)
            if fail_first and not failed[0]:
                failed[0] = True
                body, ctype = json.dumps({"error": "simulated GPU failure"}).encode(), "application/json"
            else:
                body, ctype = PNG, "image/png"
            time.sleep(0.2)
            urllib.request.urlopen(urllib.request.Request(BASE + "/client/result/%d" % r["id"], data=body, headers={"Content-Type": ctype}, method="POST"), timeout=10).read()
        except Exception:
            time.sleep(0.5)

print("== channel plumbing")
err, text, _, _ = call("set_origin", x=1400, y=100, z=1400, facing="east")
err, text, _, _ = call("screenshot", at=[0, 5, 0], look_at=[10, 1, 10])
check("no client connected -> clear error", err and ("not running VoxelMCP" in text or "nobody is online" in text), text)
try:
    urllib.request.urlopen(BASE + "/client/poll", timeout=10)
    check("poll without player is rejected", False)
except urllib.error.HTTPError as e:
    check("poll without player is rejected", e.code == 400, e.code)
try:
    urllib.request.urlopen(urllib.request.Request(BASE + "/client/result/999999", data=PNG, headers={"Content-Type": "image/png"}, method="POST"), timeout=10)
    check("result for unknown id is 404", False)
except urllib.error.HTTPError as e:
    check("result for unknown id is 404", e.code == 404, e.code)

print("== fake client answers")
t = threading.Thread(target=fake_client, args=(NAME, True), daemon=True)
t.start()
time.sleep(1.0)
err, text, st, img = call("screenshot", at=[0, 5, 0], look_at=[10, 1, 10], fov=70)
check("client error is surfaced", err and "simulated GPU failure" in text, text)
err, text, st, img = call("screenshot", at=[3, 4, 2], look_at=[10, 1, 10], fov=70, delay_ticks=2)
check("screenshot returns the client's PNG", not err and img is not None and base64.b64decode(img["data"]) == PNG, text)
check("text names the client (original case) and camera", NAME in text and "(3, 4, 2)" in text and "fov 70" in text, text)
r = seen[-1]
# camera pose: local (3,4,2) in an east-facing frame -> world x = 1400 + 2, z = 1400 - 3, eye at block centres
check("request carries the world pose", abs(r["x"] - 1402.5) < 1e-6 and abs(r["y"] - 104.5) < 1e-6 and abs(r["z"] - 1397.5) < 1e-6 and r["fov"] == 70 and r["delayTicks"] == 2, r)
check("yaw/pitch are finite", all(isinstance(r[k], (int, float)) for k in ("yaw", "pitch")), r)
err, text, st, img = call("screenshot", at=[0, 5, 0], yaw=90, pitch=20, max_width=640)
check("yaw/pitch form and max_width pass through", not err and seen[-1]["maxWidth"] == 640, (text, seen[-1]))
stop = True
urllib.request.urlopen(urllib.request.Request(BASE + "/client/poll?player=" + NAME, method="DELETE"), timeout=10)
t.join(35)
check("fake client thread exited after unregistering", not t.is_alive())
urllib.request.urlopen(urllib.request.Request(BASE + "/client/poll?player=" + NAME, method="DELETE"), timeout=10)
err, text, _, _ = call("screenshot", at=[0, 5, 0], look_at=[10, 1, 10])
check("after the client unregisters, the tool refuses again", err and ("not running VoxelMCP" in text or "nobody is online" in text), text)

print("== errors")
err, text, _, _ = call("screenshot", at=[0, 5, 0], fov=200)
check("bad fov", err and "30 and 110" in text, text)
err, text, _, _ = call("screenshot", at=[0, 5, 0], player="Nobody")
check("unknown player named", err and "Nobody" in text, text)

print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
