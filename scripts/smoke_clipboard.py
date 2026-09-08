#!/usr/bin/env python3
"""Assertion-based checks for copy, paste (rotate/flip/mask), stack, move, and schematics."""
import json, os, sys, urllib.request
sys.stdout.reconfigure(line_buffering=True)

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8643"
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
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + str(detail)[:260]))
    if not cond:
        failures += 1

def block(x, y, z):
    return call("get_block", x=x, y=y, z=z)[1]

def prop(state, name):
    if "[" not in state:
        return None
    for kv in state[state.index("[") + 1:-1].split(","):
        k, v = kv.split("=")
        if k == name:
            return v
    return None

def clear():
    call("fill", **{"from": [-20, 0, -20], "size": [80, 30, 80], "pattern": "air"})

print("== setup: an L-shaped marker with directional blocks")
call("set_origin", x=1000, y=100, z=1000, facing="south")
clear()
# 3x2x2 box at (0..2, 1..2, 0..1): stone floor row, a north-facing stair at (0,2,0), a log along x at (2,2,1), air elsewhere
call("fill", **{"from": [0, 1, 0], "size": [3, 1, 2], "pattern": "stone"})
call("set_block", x=0, y=2, z=0, block="oak_stairs[facing=north,half=bottom]")
call("set_block", x=2, y=2, z=1, block="oak_log[axis=x]")
err, text, st = call("copy", **{"from": [0, 1, 0], "size": [3, 2, 2]})
check("copy reports size and non-air", not err and st["width"] == 3 and st["height"] == 2 and st["depth"] == 2 and st["nonAir"] == 8, text)

print("== paste identity")
err, text, st = call("paste", at=[10, 1, 0])
check("paste places 8 (air skipped)", not err and st["changed"] == 8, text)
check("  ...stair and log land where expected", block(10, 2, 0).startswith("oak_stairs[facing=north") and "axis=x" in block(12, 2, 1), (block(10, 2, 0), block(12, 2, 1)))
check("  ...air cell not pasted over", block(11, 2, 0) == "air")
call("set_block", x=11, y=2, z=0, block="glass")
err, text, st = call("paste", at=[10, 1, 0], paste_air=True)
check("paste_air clears the glass", not err and block(11, 2, 0) == "air", (text, block(11, 2, 0)))

print("== rotation")
err, text, st = call("paste", at=[20, 1, 0], rotate="90")
# clockwise 90 about the anchor (min corner): local (x,z) -> (-z, x). The stair at (0,0) stays at the anchor; the log at (2,1) -> (-1, 2)
check("rotate 90 maps positions", not err and block(20, 2, 0).startswith("oak_stairs") and "oak_log" in block(19, 2, 2), (text, block(20, 2, 0), block(19, 2, 2)))
check("  ...stair facing turns north -> east, log axis x -> z", prop(block(20, 2, 0), "facing") == "east" and prop(block(19, 2, 2), "axis") == "z", (block(20, 2, 0), block(19, 2, 2)))
err, text, st = call("paste", at=[30, 1, 0], rotate="180")
check("rotate 180: stair faces south, log at (-2,-1)", prop(block(30, 2, 0), "facing") == "south" and "oak_log" in block(28, 2, -1) and prop(block(28, 2, -1), "axis") == "x", (block(30, 2, 0), block(28, 2, -1)))
err, text, st = call("paste", at=[40, 1, 0], rotate="270")
check("rotate 270: stair faces west, log at (1,-2)", prop(block(40, 2, 0), "facing") == "west" and "oak_log" in block(41, 2, -2), (block(40, 2, 0), block(41, 2, -2)))

print("== flips")
err, text, st = call("paste", at=[0, 10, 0], flip="x")
check("flip x mirrors east-west: log at (-2, 1), stair still north", "oak_log" in block(-2, 11, 1) and prop(block(0, 11, 0), "facing") == "north", (block(-2, 11, 1), block(0, 11, 0)))
err, text, st = call("paste", at=[10, 10, 0], flip="z")
check("flip z mirrors north-south: log at (2, -1), stair faces south", "oak_log" in block(12, 11, -1) and prop(block(10, 11, 0), "facing") == "south", (block(12, 11, -1), block(10, 11, 0)))
err, text, st = call("paste", at=[20, 10, 0], flip="y")
# the flip mirrors through the anchor (the floor block), so the stair ends up below it, upside down
check("flip y: stair below the anchor becomes half=top, floor stays at the anchor", prop(block(20, 9, 0), "half") == "top" and block(20, 10, 0) == "stone", (block(20, 9, 0), block(20, 10, 0)))
err, text, st = call("paste", at=[30, 10, 0], rotate="90", flip="x")
check("flip then rotate composes", not err and st["changed"] == 8, text)

print("== masks and anchors")
call("fill", **{"from": [50, 1, 0], "size": [3, 1, 2], "pattern": "bedrock"})
err, text, st = call("paste", at=[50, 1, 0], mask="air")
check("mask air keeps the bedrock floor, places the rest", not err and st["changed"] == 2 and block(50, 1, 0) == "bedrock", (text, block(50, 1, 0)))
err, text, st = call("copy", **{"from": [0, 1, 0], "size": [3, 2, 2], "anchor": [2, 2, 1]})
check("copy with anchor on the log", not err, text)
err, text, st = call("paste", at=[60, 5, 5])
check("anchored paste puts the log at 'at'", "oak_log" in block(60, 5, 5) and block(58, 4, 4) == "stone", (block(60, 5, 5), block(58, 4, 4)))

print("== cut")
call("fill", **{"from": [0, 20, 0], "size": [2, 2, 2], "pattern": "stone"})
err, text, st = call("copy", **{"from": [0, 20, 0], "size": [2, 2, 2], "cut": True})
check("cut copies then clears", not err and st["cleared"] == 8 and block(0, 20, 0) == "air", (text, block(0, 20, 0)))
err, text, st = call("undo")
check("cut is one undo step", not err and block(0, 20, 0) == "stone", (text, block(0, 20, 0)))

print("== stack")
clear()
call("fill", **{"from": [0, 1, 0], "size": [2, 3, 2], "pattern": "stone_bricks", "mode": "walls"})
call("set_block", x=0, y=4, z=0, block="torch")
err, text, st = call("stack", **{"from": [0, 1, 0], "size": [2, 4, 2], "count": 3, "direction": "east", "spacing": 1})
check("stack east x3 with spacing 1", not err and st["changed"] == 3 * (8 + 4 + 1), text)
check("  ...copies at x=3, 6, 9 and gaps empty", block(3, 1, 0) == "stone_bricks" and block(9, 4, 0) == "torch" and block(2, 1, 0) == "air" and block(12, 1, 0) == "air", (block(3, 1, 0), block(9, 4, 0), block(2, 1, 0), block(12, 1, 0)))
err, text, st = call("stack", **{"from": [0, 1, 0], "size": [2, 4, 2], "count": 2, "offset": [0, 5, 0]})
check("stack with explicit offset up", not err and block(0, 6, 0) == "stone_bricks" and block(0, 11, 0) == "stone_bricks", (text, block(0, 6, 0), block(0, 11, 0)))
err, text, st = call("undo", steps=2)
check("stack undoes as one step each", st["performed"] == 2 and block(3, 1, 0) == "air" and block(0, 6, 0) == "air")

print("== move")
clear()
call("fill", **{"from": [0, 1, 0], "size": [3, 3, 3], "pattern": "bricks", "mode": "faces"})
err, text, st = call("move", **{"from": [0, 1, 0], "size": [3, 3, 3], "direction": "east", "distance": 2})
check("move east 2 (overlapping)", not err and block(2, 1, 0) == "bricks" and block(4, 1, 0) == "bricks" and block(0, 1, 0) == "air" and block(1, 1, 0) == "air", (text, block(2, 1, 0), block(4, 1, 0), block(0, 1, 0), block(1, 1, 0)))
check("  ...hollow interior moved too (air overwrote what was there)", block(3, 2, 1) == "air")
err, text, st = call("undo")
check("move undoes cleanly", block(0, 1, 0) == "bricks" and block(4, 1, 0) == "air", (block(0, 1, 0), block(4, 1, 0)))
err, text, st = call("move", **{"from": [0, 1, 0], "size": [3, 3, 3], "offset": [0, 5, 0], "leave": "glass"})
check("move up with leave=glass", not err and block(0, 6, 0) == "bricks" and block(0, 1, 0) == "glass", (text, block(0, 6, 0), block(0, 1, 0)))

print("== schematics")
clear()
call("fill", **{"from": [0, 1, 0], "size": [4, 3, 4], "pattern": "60%stone_bricks,40%mossy_stone_bricks", "mode": "walls"})
call("set_block", x=1, y=3, z=0, block="stone_brick_stairs[facing=south,half=top]")
call("copy", **{"from": [0, 1, 0], "size": [4, 3, 4], "anchor": [1, 1, 1]})
original = {(x, y, z): block(x, y, z) for x in range(4) for y in range(1, 4) for z in range(4)}
err, text, st = call("schematic", action="save", name="smoke_test", overwrite=True)
check("save", not err and st["file"].endswith("smoke_test.schem") and os.path.exists(st["file"]), text)
err, text, st = call("schematic", action="list")
check("list shows it", not err and "smoke_test" in st["names"], text)
err, text, st = call("schematic", action="info", name="smoke_test")
check("info reads size back", not err and st["width"] == 4 and st["height"] == 3 and st["depth"] == 4 and st["unknownStates"] == 0, text)
call("copy", **{"from": [0, 1, 0], "size": [1, 1, 1]})  # overwrite the clipboard
err, text, st = call("schematic", action="load", name="smoke_test")
check("load restores the clipboard", not err and st["nonAir"] == sum(1 for v in original.values() if v != "air"), text)
err, text, st = call("paste", at=[21, 1, 21], paste_air=True)
check("paste of the loaded schematic is an exact copy", all(block(20 + x, y, 20 + z) == original[(x, y, z)] for (x, y, z) in original), text)
err, text, st = call("schematic", action="save", name="smoke_test")
check("save refuses to overwrite without the flag", err and "overwrite" in text, text)
err, text, _ = call("schematic", action="load", name="does-not-exist")
check("load of a missing name explains", err and "no schematic" in text, text)
err, text, _ = call("schematic", action="save", name="bad name!")
check("bad name rejected", err and "letters, digits" in text, text)
err, text, _ = call("schematic", action="delete", name="smoke_test")
check("delete", not err)

print("== errors")
call("set_origin", x=1000, y=100, z=1000, facing="south")
err, text, _ = call("paste", at=[0, 1, 0], rotate="45")
check("bad rotation", err and "rotate must be" in text, text)
err, text, _ = call("stack", **{"from": [0, 1, 0], "size": [2, 2, 2], "count": 2})
check("stack needs direction or offset", err and "direction" in text, text)
err, text, _ = call("move", **{"from": [0, 1, 0], "size": [2, 2, 2], "offset": [0, 0, 0]})
check("zero move rejected", err and "zero" in text, text)
clear()

print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
