#!/usr/bin/env python3
"""Assertion-based checks for fill and replace against a running VoxelMCP endpoint."""
import json, sys, urllib.request, collections
sys.stdout.reconfigure(line_buffering=True)

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8642"
MCP = BASE + "/mcp"
failures = 0

def call(tool, **args):
    body = {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": tool, "arguments": args}}
    req = urllib.request.Request(MCP, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    r = json.load(urllib.request.urlopen(req))
    if "error" in r:
        raise RuntimeError(r["error"])
    res = r["result"]
    return res["isError"], res["content"][0]["text"], res.get("structuredContent")

def check(name, cond, detail=""):
    global failures
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + detail))
    if not cond:
        failures += 1

def expect_changed(name, n, **args):
    tool = args.pop("_tool", "fill")
    err, text, st = call(tool, **args)
    check(name, not err and st and st["changed"] == n, text)
    return st

def expect_error(name, needle, **args):
    tool = args.pop("_tool", "fill")
    err, text, _ = call(tool, **args)
    check(name, err and needle in text, text[:160])

def block(x, y, z):
    return call("get_block", x=x, y=y, z=z)[1]

print("== origin")
err, text, _ = call("set_origin", x=100, y=100, z=100, facing="south")
check("set_origin explicit", not err, text)

print("== setup: clear the test area")
err, text, _ = call("fill", **{"from": [-1, 0, -1], "size": [62, 13, 12], "pattern": "air"})
check("area cleared", not err, text)

print("== fill basics")
expect_changed("solid 10x5x10 stone -> 500", 500, **{"from": [0, 1, 0], "size": [10, 5, 10], "pattern": "stone"})
st = expect_changed("same fill again -> 0 changed", 0, **{"from": [0, 1, 0], "size": [10, 5, 10], "pattern": "stone"})
check("  ...and 500 already as requested", st and st["unchanged"] == 500, str(st))
expect_changed("faces 5x5x5 -> 98", 98, **{"from": [0, 7, 0], "size": [5, 5, 5], "pattern": "stone_bricks", "mode": "faces"})
expect_changed("walls 4x3x4 fence -> 36", 36, **{"from": [10, 1, 0], "size": [4, 3, 4], "pattern": "oak_fence", "mode": "walls"})
b = block(10, 1, 0)
check("fence corner connected east+south (shape updates ran)", "east=true" in b and "south=true" in b and "north=false" in b and "west=false" in b, b)
expect_changed("'to' form equals 'size' form (2x2x2 -> 8)", 8, **{"from": [20, 1, 0], "to": [21, 2, 1], "pattern": "glass"})

print("== masks")
expect_changed("replace stone->cobblestone -> 500", 500, _tool="replace", **{"from": [0, 1, 0], "size": [10, 5, 10], "mask": "stone", "pattern": "cobblestone"})
expect_changed("#surface on the box -> top layer 100", 100, **{"from": [0, 1, 0], "size": [10, 6, 10], "pattern": "grass_block", "mask": "#surface"})
expect_changed("air >grass_block -> torches above 100", 100, **{"from": [0, 1, 0], "size": [10, 7, 10], "pattern": "torch", "mask": "air >grass_block"})
check("torch landed at y=6", block(3, 6, 3) == "torch", block(3, 6, 3))
expect_changed("!air fill over box incl. torches -> 600", 600, **{"from": [0, 1, 0], "size": [10, 6, 10], "pattern": "andesite", "mask": "!air"})
expect_changed("##stairs tag mask on non-stairs -> 0", 0, _tool="replace", **{"from": [0, 1, 0], "size": [10, 6, 10], "mask": "##stairs", "pattern": "air"})
# exposed = surface of an isolated 10x6x10 solid box (air all around, incl. below) = 600 - interior 8*4*8 = 344
expect_changed("isolated 10x6x10 box", 600, **{"from": [50, 1, 0], "size": [10, 6, 10], "pattern": "andesite"})
expect_changed("#exposed on it -> 344", 344, **{"from": [50, 1, 0], "size": [10, 6, 10], "pattern": "diorite", "mask": "#exposed"})
expect_changed("#exposed again -> 0 (already diorite), interior masked", 0, **{"from": [50, 1, 0], "size": [10, 6, 10], "pattern": "diorite", "mask": "#exposed"})

print("== patterns")
expect_changed("random 50/50 over 500", 500, _tool="replace", **{"from": [0, 1, 0], "size": [10, 5, 10], "mask": "#existing", "pattern": "50%stone,50%deepslate"})
counts = collections.Counter(block(x, y, z).split("[")[0] for x in range(10) for z in range(10) for y in range(1, 6))
check("random mix over 500 in plausible ratio", set(counts) == {"stone", "deepslate"} and 200 <= counts["stone"] <= 300 and counts["stone"] != 250, str(counts))
expect_changed("stairs row", 3, **{"from": [30, 1, 0], "size": [3, 1, 1], "pattern": "oak_stairs[facing=north,half=top]"})
expect_changed("^stone_brick_stairs keeps facing/half", 3, _tool="replace", **{"from": [30, 1, 0], "size": [3, 1, 1], "mask": "oak_stairs", "pattern": "^stone_brick_stairs"})
b = block(31, 1, 0)
check("  ...result", b.startswith("stone_brick_stairs[facing=north,half=top"), b)
expect_changed("^ with explicit override", 3, _tool="replace", **{"from": [30, 1, 0], "size": [3, 1, 1], "mask": "stone_brick_stairs", "pattern": "^oak_stairs[half=bottom]"})
b = block(31, 1, 0)
check("  ...result keeps facing, overrides half", b.startswith("oak_stairs[facing=north,half=bottom"), b)
expect_changed("fuzzy mask oak_stairs[facing=south] matches none", 0, _tool="replace", **{"from": [30, 1, 0], "size": [3, 1, 1], "mask": "oak_stairs[facing=south]", "pattern": "air"})
expect_changed("fuzzy mask oak_stairs[facing=north] matches all 3", 3, _tool="replace", **{"from": [30, 1, 0], "size": [3, 1, 1], "mask": "oak_stairs[facing=north]", "pattern": "air"})

print("== rotation through fill")
call("set_origin", x=100, y=100, z=100, facing="east")
expect_changed("east frame: stairs facing north at local z=5..7", 3, **{"from": [0, 1, 5], "size": [1, 1, 3], "pattern": "oak_stairs[facing=north]"})
call("set_origin", x=100, y=100, z=100, facing="south")
b = block(5, 1, 0)
check("identity frame reads world (105,101,100) as facing=west", b.startswith("oak_stairs[facing=west"), b)
expect_changed("cleanup rotated stairs", 3, **{"from": [5, 1, 0], "size": [3, 1, 1], "pattern": "air"})

print("== errors")
expect_error("empty pattern entry", "empty entry", **{"from": [0, 1, 0], "size": [2, 2, 2], "pattern": "stone,,dirt"})
expect_error("unknown block in pattern", "Did you mean", **{"from": [0, 1, 0], "size": [2, 2, 2], "pattern": "stone_brick"})
expect_error("unknown mask keyword", "unknown mask", **{"from": [0, 1, 0], "size": [2, 2, 2], "pattern": "stone", "mask": "#nope"})
expect_error("neither to nor size", "exactly one", **{"from": [0, 1, 0], "pattern": "stone"})
expect_error("both to and size", "exactly one", **{"from": [0, 1, 0], "to": [1, 1, 1], "size": [2, 2, 2], "pattern": "stone"})
expect_error("zero size", "at least 1", **{"from": [0, 1, 0], "size": [0, 2, 2], "pattern": "stone"})
expect_error("bad position shape", "three integers", **{"from": [0, 1], "size": [2, 2, 2], "pattern": "stone"})
expect_error("too large", "limit", **{"from": [0, 0, 0], "size": [2000, 300, 2000], "pattern": "stone"})
expect_error("bad mode", "solid, walls, or faces", **{"from": [0, 1, 0], "size": [2, 2, 2], "pattern": "stone", "mode": "hollow"})

print("== cleanup")
call("fill", **{"from": [-1, 1, -1], "size": [62, 12, 12], "pattern": "air"})
left = sum(1 for x in range(0, 60, 2) for z in range(0, 10, 2) for y in (1, 6, 11) if block(x, y, z) != "air")
check("area is clear", left == 0, f"{left} non-air blocks left")

print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
