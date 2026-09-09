#!/usr/bin/env python3
"""Assertion-based checks for per-client origin and history, and their persistence.
Usage: smoke_sessions.py [base] [world-dir] [--phase2]   (phase2 runs after a server restart)"""
import time, json, sys, os, glob, urllib.request
sys.stdout.reconfigure(line_buffering=True)

args = [a for a in sys.argv[1:] if not a.startswith("--")]
BASE = args[0] if args else "http://127.0.0.1:8643"
WORLD = args[1] if len(args) > 1 else "run-test/world"
PHASE2 = "--phase2" in sys.argv
MCP = BASE + "/mcp"
failures = 0

class Client:
    def __init__(self, name):
        self.name = name
        self.sid = None
        if name is not None:
            body = {"jsonrpc": "2.0", "id": 0, "method": "initialize", "params": {"protocolVersion": "2025-06-18", "capabilities": {}, "clientInfo": {"name": name, "version": "0"}}}
            req = urllib.request.Request(MCP, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
            with urllib.request.urlopen(req) as res:
                self.sid = res.headers.get("Mcp-Session-Id")
                json.load(res)
    def call(self, tool, **a):
        body = {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": tool, "arguments": a}}
        h = {"Content-Type": "application/json"}
        if self.sid:
            h["Mcp-Session-Id"] = self.sid
        req = urllib.request.Request(MCP, data=json.dumps(body).encode(), headers=h)
        r = json.load(urllib.request.urlopen(req, timeout=600))
        if "error" in r:
            raise RuntimeError(r["error"])
        res = r["result"]
        return res["isError"], res["content"][0]["text"], res.get("structuredContent")

def check(name, cond, detail=""):
    global failures
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + str(detail)[:240]))
    if not cond:
        failures += 1

if PHASE2:
    print("== phase 2: after restart")
    a = Client("Smoke A")
    err, text, st = a.call("get_origin")
    check("A's origin survived the restart", not err and "world (900, 100, 900)" in text, text)
    err, text, st = a.call("history")
    check("A's history survived the restart", not err and st["undo"] and st["undo"][0]["description"].startswith("fill"), text)
    err, text, st = a.call("undo")
    check("A can undo an edit made before the restart", not err and st["performed"] == 1 and "undid fill" in text, text)
    err, text, _ = a.call("get_block", x=0, y=1, z=0)
    check("  ...and the blocks are gone", text == "air", text)
    b = Client("Smoke B")
    err, text, st = b.call("get_origin")
    check("B's origin survived too", not err and "world (900, 100, 950)" in text, text)
    print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
    sys.exit(1 if failures else 0)

print("== sessions")
a = Client("Smoke A")
b = Client("Smoke B")
anon = Client(None)
check("initialize returns session ids", a.sid and b.sid and a.sid != b.sid, (a.sid, b.sid))

print("== unknown session ids are refused so clients re-initialise")
try:
    req = urllib.request.Request(MCP, data=json.dumps({"jsonrpc": "2.0", "id": 1, "method": "tools/list"}).encode(),
                                 headers={"Content-Type": "application/json", "Mcp-Session-Id": "stale-after-restart"})
    urllib.request.urlopen(req, timeout=10)
    check("stale session id -> 404", False)
except urllib.error.HTTPError as e:
    check("stale session id -> 404", e.code == 404, e.code)

print("== origins are per client")
err, text, _ = a.call("set_origin", x=900, y=100, z=900, facing="south")
err2, text2, _ = b.call("set_origin", x=900, y=100, z=950, facing="east")
err3, text3, _ = a.call("get_origin")
check("A keeps its origin after B sets one", "world (900, 100, 900)" in text3 and "south" in text3, text3)
err4, text4, _ = b.call("get_origin")
check("B has its own", "world (900, 100, 950)" in text4 and "east" in text4, text4)
err5, text5, _ = anon.call("set_origin", x=900, y=100, z=1000, facing="south")
err6, text6, _ = a.call("get_origin")
check("anonymous origin does not override A's", "world (900, 100, 900)" in text6, text6)
c = Client("Smoke C")
err7, text7, _ = c.call("get_origin")
check("a client with no origin inherits the anonymous one", not err7 and "world (900, 100, 1000)" in text7, text7)

print("== histories are per client")
for cl in (a, b, anon):
    while True:
        err, text, st = cl.call("undo", steps=50)
        if st["performed"] == 0:
            break
a.call("fill", **{"from": [0, 0, 0], "size": [12, 12, 12], "pattern": "air"})
b.call("fill", **{"from": [0, 0, 0], "size": [12, 12, 12], "pattern": "air"})
for cl in (a, b):
    while cl.call("undo", steps=50)[2]["performed"]:
        pass
a.call("fill", **{"from": [0, 0, 0], "size": [12, 12, 12], "pattern": "air"})
b.call("fill", **{"from": [0, 0, 0], "size": [12, 12, 12], "pattern": "air"})
err, text, st = a.call("fill", **{"from": [0, 1, 0], "size": [3, 3, 3], "pattern": "stone"})
check("A fills 27", not err and st["changed"] == 27, text)
err, text, st = b.call("history")
check("B's history does not show A's fill", not err and all(not e["description"].startswith("fill solid (0, 1, 0)") for e in st["undo"]), text)
err, text, st = a.call("history")
check("A's history shows it and names the client", "smoke-a" in text and st["undo"][0]["description"].startswith("fill solid (0, 1, 0)"), text)
err, text, st = b.call("fill", **{"from": [0, 1, 0], "size": [3, 3, 3], "pattern": "glass"})
check("B fills 27 glass in its own frame", not err and st["changed"] == 27, text)
err, text, st = a.call("history")
check("A's history lists other clients once they have edits", "Other clients" in text and "smoke-b" in text, text)
err, text, st = a.call("undo")
check("A's undo reverts A's stone only", not err and "undid fill solid (0, 1, 0)" in text, text)
err, text, _ = a.call("get_block", x=1, y=2, z=1)
check("  ...A's cell is air again", text == "air", text)
err, text, _ = b.call("get_block", x=1, y=2, z=1)
check("  ...B's glass untouched", text == "glass", text)
err, text, st = b.call("undo")
check("B's undo reverts B's glass", not err and "undid fill" in text, text)
a.call("fill", **{"from": [0, 1, 0], "size": [3, 3, 3], "pattern": "stone"})  # leave A with one undoable edit for phase 2

print("== persistence on disk")

def settle(read, ok, timeout=15):
    """History and origin files are written by a background thread; wait for them to catch up."""
    deadline = time.time() + timeout
    while True:
        try:
            value = read()
            if ok(value):
                return value
        except (OSError, ValueError):
            value = None
        if time.time() > deadline:
            return value
        time.sleep(0.2)

idx = os.path.join(WORLD, "voxelmcp", "history", "smoke-a", "index.json")
fill_listed = lambda d: bool(d and d.get("undo")) and d["undo"][0]["size"] == 27 and d["undo"][0]["description"].startswith("fill")
d = settle(lambda: json.load(open(idx)), fill_listed)
check("A's history index written", os.path.exists(idx), idx)
check("  ...index lists the fill with its size", fill_listed(d), d)
chg = settle(lambda: glob.glob(os.path.join(WORLD, "voxelmcp", "history", "smoke-a", "*.chg")), lambda c: len(c) >= 1)
check("  ...change set file exists", len(chg) >= 1, chg)
origin_file = os.path.join(WORLD, "voxelmcp", "origins", "smoke-a.json")
check("A's origin file written", settle(lambda: os.path.exists(origin_file), bool, timeout=5) is True, origin_file)
check("B's origin file written", os.path.exists(os.path.join(WORLD, "voxelmcp", "origins", "smoke-b.json")))

print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
