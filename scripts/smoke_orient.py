#!/usr/bin/env python3
"""Assertion-based checks for auto orientation: facing=inward/outward, half=auto, axis=auto."""
import json, sys, urllib.request, collections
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

def prop(state, name):
    if "[" not in state:
        return None
    for kv in state[state.index("[") + 1:-1].split(","):
        k, v = kv.split("=")
        if k == name:
            return v
    return None

def clear():
    call("fill", **{"from": [-12, 0, -12], "size": [40, 20, 40], "pattern": "air"})

print("== setup")
call("set_origin", x=500, y=100, z=500, facing="south")
clear()

print("== stair dome: facing=inward, half=auto on a hollow sphere")
err, text, st = call("sphere", center=[0, 8, 0], radius=4, pattern="stone_brick_stairs[facing=inward,half=auto]", hollow=True)
check("placed", not err and st["changed"] > 0, text)
# ring at the equator: east side faces west (toward centre), west side faces east, north side faces south, south side faces north
east, west, north, south = block(4, 8, 0), block(-4, 8, 0), block(0, 8, -4), block(0, 8, 4)
check("equator stairs face the centre", prop(east, "facing") == "west" and prop(west, "facing") == "east" and prop(north, "facing") == "south" and prop(south, "facing") == "north", (east, west, north, south))
check("equator and above: half=bottom", prop(east, "half") == "bottom" and prop(block(4, 9, 0), "half") == "bottom" and prop(block(0, 12, 0), "half") == "bottom", (east, block(4, 9, 0), block(0, 12, 0)))
check("below the equator: half=top", prop(block(4, 7, 0), "half") == "top" and prop(block(0, 7, 4), "half") == "top" and prop(block(0, 4, 0), "half") == "top", (block(4, 7, 0), block(0, 7, 4), block(0, 4, 0)))
facings = collections.Counter(prop(block(x, 8, z), "facing") for x in range(-4, 5) for z in range(-4, 5) if block(x, 8, z).startswith("stone_brick_stairs"))
check("all four facings used around the ring", set(facings) == {"north", "south", "east", "west"}, dict(facings))
# 45° cells: the ring is a rotation of itself, so each corner's facing is the previous corner's facing turned 90°
corners = {(2, 2): prop(block(3, 8, 3), "facing"), (-2, 2): prop(block(-3, 8, 3), "facing"), (-2, -2): prop(block(-3, 8, -3), "facing"), (2, -2): prop(block(3, 8, -3), "facing")}
turn = {"west": "north", "north": "east", "east": "south", "south": "west"}  # rotating the ring 90° clockwise (x,z)->(-z,x)
check("diagonal cells are 4-fold rotationally symmetric", all(v is not None for v in corners.values())
      and turn[corners[(2, 2)]] == corners[(-2, 2)] and turn[corners[(-2, 2)]] == corners[(-2, -2)] and turn[corners[(-2, -2)]] == corners[(2, -2)], corners)
check("radial ring stays straight (vanilla only corners front/back neighbours)", all("shape=straight" in block(x, 8, z) for x in range(-4, 5) for z in range(-4, 5) if block(x, 8, z).startswith("stone_brick_stairs")))
clear()

print("== facing=outward")
call("sphere", center=[0, 8, 0], radius=3, pattern="stone_brick_stairs[facing=outward]", hollow=True)
check("outward: east side faces east", prop(block(3, 8, 0), "facing") == "east" and prop(block(0, 8, -3), "facing") == "north", (block(3, 8, 0), block(0, 8, -3)))
clear()

print("== eave: fill walls mode with facing=inward")
call("fill", **{"from": [0, 5, 0], "size": [7, 1, 5], "pattern": "oak_stairs[facing=inward]", "mode": "walls"})
check("west wall faces east, east wall faces west, north wall faces south, south wall faces north",
      prop(block(0, 5, 2), "facing") == "east" and prop(block(6, 5, 2), "facing") == "west" and prop(block(3, 5, 0), "facing") == "south" and prop(block(3, 5, 4), "facing") == "north",
      (block(0, 5, 2), block(6, 5, 2), block(3, 5, 0), block(3, 5, 4)))
ring = [block(x, 5, z) for x in range(7) for z in range(5) if block(x, 5, z).startswith("oak_stairs")]
check("eave ring gets corner shapes where facings turn", any("shape=outer" in b or "shape=inner" in b for b in ring), ring[:4])
clear()

print("== cylinder wall of stairs faces the axis")
call("cylinder", base=[0, 1, 0], radius=4, height=3, pattern="stone_brick_stairs[facing=inward]", hollow=True)
check("cylinder: east wall faces west, half stays bottom (centre at base height)", prop(block(4, 2, 0), "facing") == "west" and prop(block(4, 2, 0), "half") == "bottom", block(4, 2, 0))
clear()

print("== axis=auto on lines")
call("line", **{"from": [0, 3, 0], "to": [8, 3, 0], "pattern": "oak_log[axis=auto]"})
check("x line -> axis=x", prop(block(4, 3, 0), "axis") == "x", block(4, 3, 0))
call("line", **{"from": [0, 3, 5], "to": [0, 9, 5], "pattern": "oak_log[axis=auto]"})
check("vertical line -> axis=y", prop(block(0, 6, 5), "axis") == "y", block(0, 6, 5))
call("line", **{"from": [10, 3, 0], "to": [12, 3, 9], "pattern": "oak_log[axis=auto]"})
check("mostly-z diagonal -> axis=z", prop(block(11, 3, 4), "axis") == "z", block(11, 3, 4))
clear()

print("== explicit properties still win, mixed patterns are safe")
call("sphere", center=[0, 8, 0], radius=3, pattern="stone_brick_stairs[facing=inward,half=top]", hollow=True)
check("explicit half=top kept above the equator", prop(block(0, 11, 0), "half") == "top" and prop(block(3, 8, 0), "facing") == "west", (block(0, 11, 0), block(3, 8, 0)))
clear()
err, text, st = call("sphere", center=[0, 8, 0], radius=3, pattern="50%stone_bricks,50%stone_brick_stairs[facing=inward]", hollow=True)
check("mix of plain blocks and oriented stairs places fine", not err and st["changed"] > 0, text)
clear()
call("fill", **{"from": [0, 1, 0], "size": [5, 1, 5], "pattern": "oak_stairs[facing=north]"})
err, text, st = call("replace", **{"from": [0, 1, 0], "size": [5, 1, 5], "mask": "oak_stairs", "pattern": "^stone_brick_stairs[facing=inward]"})
check("^type-swap plus inward: keeps other props, re-faces toward the box centre", not err and prop(block(0, 1, 2), "facing") == "east", (text, block(0, 1, 2)))
clear()

print("== errors")
err, text, _ = call("set_block", x=0, y=1, z=0, block="oak_stairs[facing=inward]")
check("set_block rejects auto keywords with guidance", err and "needs a shape" in text, text)
err, text, _ = call("sphere", center=[0, 8, 0], radius=3, pattern="oak_stairs[shape=auto]")
check("unsupported auto keyword explained", err and "auto orientation exists for" in text, text)
err, text, _ = call("sphere", center=[0, 8, 0], radius=3, pattern="oak_stairs[facing=inwards]")
check("typo still goes through the vanilla parser error", err and "does not accept" in text, text)

print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
