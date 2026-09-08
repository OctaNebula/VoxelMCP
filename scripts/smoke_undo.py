#!/usr/bin/env python3
"""Assertion-based checks for undo, redo, and history."""
import json, sys, urllib.request
sys.stdout.reconfigure(line_buffering=True)

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8642"
MCP = BASE + "/mcp"
failures = 0

def call(tool, **args):
    body = {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": tool, "arguments": args}}
    req = urllib.request.Request(MCP, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    r = json.load(urllib.request.urlopen(req, timeout=600))
    if "error" in r:
        raise RuntimeError(r["error"])
    res = r["result"]
    return res["isError"], res["content"][0]["text"], res.get("structuredContent")

def check(name, cond, detail=""):
    global failures
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + str(detail)[:220]))
    if not cond:
        failures += 1

def block(x, y, z):
    return call("get_block", x=x, y=y, z=z)[1]

def count(pred, xs, ys, zs):
    return sum(1 for x in xs for y in ys for z in zs if pred(block(x, y, z)))

print("== origin + clean slate")
call("set_origin", x=400, y=100, z=400, facing="south")
call("fill", **{"from": [-2, 0, -2], "size": [24, 16, 24], "pattern": "air"})
# drain any history left by earlier scripts so counts below are exact
for _ in range(200):
    err, text, st = call("undo", steps=50)
    if st["performed"] == 0:
        break
call("fill", **{"from": [-2, 0, -2], "size": [24, 16, 24], "pattern": "air"})  # the undos may have restored old test blocks
for _ in range(10):
    call("undo", steps=50)
err, text, st = call("history")
check("history empty at start", "No edits to undo" in text and not st["undo"] and not st["redo"], text)

print("== undo / redo a fill")
call("fill", **{"from": [0, 1, 0], "size": [5, 5, 5], "pattern": "stone"})
check("stone placed", block(2, 3, 2) == "stone")
err, text, st = call("undo")
check("undo reports the fill", not err and "undid fill" in text and st["performed"] == 1, text)
check("stone gone", count(lambda b: b != "air", range(5), range(1, 6), range(5)) == 0)
err, text, st = call("redo")
check("redo reports the fill", not err and "redid fill" in text and st["performed"] == 1, text)
check("stone back (125)", count(lambda b: b == "stone", range(5), range(1, 6), range(5)) == 125)
err, text, st = call("redo")
check("nothing to redo", not err and "nothing to redo" in text and st["performed"] == 0, text)

print("== restore exactness: states, not just block types")
call("fill", **{"from": [0, 1, 0], "size": [5, 5, 5], "pattern": "air"})
call("fill", **{"from": [0, 1, 0], "size": [4, 1, 1], "pattern": "oak_fence"})   # fences connect: east/west true in the middle
before = block(1, 1, 0)
check("fences connected", "east=true" in before and "west=true" in before, before)
call("fill", **{"from": [0, 1, 0], "size": [4, 1, 1], "pattern": "stone"})
call("undo")
after = block(1, 1, 0)
check("undo restores the connected fence state exactly", after == before, (before, after))

print("== multi-step, ordering, and history listing")
call("fill", **{"from": [10, 1, 10], "size": [3, 3, 3], "pattern": "air"})
call("fill", **{"from": [10, 1, 10], "size": [3, 3, 3], "pattern": "dirt"})
call("sphere", center=[11, 2, 11], radius=1, pattern="glass")
call("set_block", x=11, y=6, z=11, block="torch")
err, text, st = call("history")
check("history lists newest first", st["undo"][0]["description"].startswith("set_block") and st["undo"][1]["description"].startswith("sphere") and st["undo"][2]["description"].startswith("fill"), text)
err, text, st = call("undo", steps=2)
check("undo 2 performs 2", st["performed"] == 2 and "undid set_block" in text and "undid sphere" in text, text)
check("torch and glass gone, dirt intact", block(11, 6, 11) == "air" and block(11, 2, 11) == "dirt" and block(10, 1, 10) == "dirt", (block(11, 6, 11), block(11, 2, 11), block(10, 1, 10)))
err, text, st = call("history")
check("history shows 2 redo entries", len(st["redo"]) == 2 and st["redo"][0]["description"].startswith("sphere"), text)
err, text, st = call("undo", steps=99)
check("undo more than available stops gracefully", st["performed"] >= 1 and "nothing to undo" in text, text)
check("everything reverted to air", count(lambda b: b != "air", range(10, 13), range(1, 4), range(10, 13)) == 0)
err, text, st = call("redo", steps=99)
check("redo everything", st["performed"] >= 3 and "nothing to redo" in text, text)
check("torch, glass, dirt all back", block(11, 6, 11) == "torch" and block(11, 2, 11) == "glass" and block(10, 1, 10) == "dirt")
call("fill", **{"from": [10, 1, 10], "size": [3, 6, 3], "pattern": "air"})
err, text, st = call("redo")
check("new edit clears redo", st["performed"] == 0, text)

print("== undo through a rotated frame and a big edit")
call("set_origin", x=400, y=100, z=400, facing="east")
call("fill", **{"from": [0, 1, 0], "size": [60, 30, 60], "pattern": "50%stone,50%andesite"})
err, text, st = call("undo")
check("undo of 108k blocks reports the count", not err and st["steps"][0]["changed"] == 108000, text)
call("set_origin", x=400, y=100, z=400, facing="south")
check("area air again (sampled)", count(lambda b: b != "air", range(0, 60, 7), range(1, 31, 7), range(-59, 1, 7)) == 0)

print("== error")
err, text, _ = call("undo", steps=0)
check("steps 0 rejected", err and "at least 1" in text, text)

print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
