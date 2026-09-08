#!/usr/bin/env python3
"""Assertion-based checks for shapes, generate, and edit settings. Expected counts come from
independent re-implementations of WorldEdit's placement loops, not from the Java filters."""
import json, math, sys, urllib.request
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
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + str(detail)[:200]))
    if not cond:
        failures += 1

def changed(name, n, tool, **args):
    err, text, st = call(tool, **args)
    check(name, not err and st and st["changed"] == n, text)
    return st

def expect_error(name, needle, tool, **args):
    err, text, _ = call(tool, **args)
    check(name, err and needle in text, text[:200])

def block(x, y, z):
    return call("get_block", x=x, y=y, z=z)[1]

def clear():
    call("fill", **{"from": [-40, 0, -40], "size": [81, 40, 81], "pattern": "air"})

# ---- reference implementations of WorldEdit's loops (EditSession) ----
def we_sphere(rx, ry, rz, filled):
    rx += 0.5; ry += 0.5; rz += 0.5
    ix, iy, iz = 1 / rx, 1 / ry, 1 / rz
    pts = set()
    nextXn = 0.0
    for x in range(0, math.ceil(rx) + 1):
        xn = nextXn; nextXn = (x + 1) * ix
        nextYn = 0.0
        brk_x = False
        for y in range(0, math.ceil(ry) + 1):
            yn = nextYn; nextYn = (y + 1) * iy
            nextZn = 0.0
            brk_y = False
            for z in range(0, math.ceil(rz) + 1):
                zn = nextZn; nextZn = (z + 1) * iz
                d = xn * xn + yn * yn + zn * zn
                if d > 1:
                    if z == 0:
                        if y == 0:
                            brk_x = True
                        brk_y = True
                    break
                if not filled:
                    if (nextXn ** 2 + yn ** 2 + zn ** 2 <= 1 and xn ** 2 + nextYn ** 2 + zn ** 2 <= 1 and xn ** 2 + yn ** 2 + nextZn ** 2 <= 1):
                        continue
                for sx in (x, -x):
                    for sy in (y, -y):
                        for sz in (z, -z):
                            pts.add((sx, sy, sz))
            if brk_y:
                break
        if brk_x:
            break
    return len(pts)

def we_cylinder(rx, rz, height, filled):
    rx += 0.5; rz += 0.5
    ix, iz = 1 / rx, 1 / rz
    pts = set()
    nextXn = 0.0
    for x in range(0, math.ceil(rx) + 1):
        xn = nextXn; nextXn = (x + 1) * ix
        nextZn = 0.0
        brk_x = False
        for z in range(0, math.ceil(rz) + 1):
            zn = nextZn; nextZn = (z + 1) * iz
            if xn * xn + zn * zn > 1:
                if z == 0:
                    brk_x = True
                break
            if not filled and (nextXn ** 2 + zn ** 2 <= 1 and xn ** 2 + nextZn ** 2 <= 1):
                continue
            for sx in (x, -x):
                for sz in (z, -z):
                    pts.add((sx, sz))
        if brk_x:
            break
    return len(pts) * abs(height)

def we_pyramid(size, filled):
    pts = set()
    height = size
    for y in range(0, height + 1):
        size -= 1
        for x in range(0, size + 1):
            for z in range(0, size + 1):
                if (filled and z <= size and x <= size) or z == size or x == size:
                    for sx in (x, -x):
                        for sz in (z, -z):
                            pts.add((sx, y, sz))
    return len(pts)

def unit_sphere_count(n):  # generate x^2+y^2+z^2<1 over an n^3 box, unit coords
    c = (n - 1) / 2.0; s = c if c else 1.0
    return sum(1 for x in range(n) for y in range(n) for z in range(n) if ((x - c) / s) ** 2 + ((y - c) / s) ** 2 + ((z - c) / s) ** 2 < 1)

print("== origin + clear")
err, text, _ = call("set_origin", x=200, y=100, z=200, facing="south")
check("set_origin", not err, text)
clear()

print("== sphere")
changed("sphere r=5 filled -> WE count %d" % we_sphere(5, 5, 5, True), we_sphere(5, 5, 5, True), "sphere", center=[0, 10, 0], radius=5, pattern="stone")
clear()
changed("sphere r=5 hollow -> WE count %d" % we_sphere(5, 5, 5, False), we_sphere(5, 5, 5, False), "sphere", center=[0, 10, 0], radius=5, pattern="stone", hollow=True)
check("hollow sphere centre is air", block(0, 10, 0) == "air", block(0, 10, 0))
clear()
changed("ellipsoid 6/3/4 -> %d" % we_sphere(6, 3, 4, True), we_sphere(6, 3, 4, True), "sphere", center=[0, 10, 0], radii=[6, 3, 4], pattern="stone")
clear()
changed("sphere r=0 -> 1 block", 1, "sphere", center=[0, 10, 0], radius=0, pattern="stone")
changed("sphere r=2.5 -> %d" % we_sphere(2.5, 2.5, 2.5, True), we_sphere(2.5, 2.5, 2.5, True), "sphere", center=[10, 10, 0], radius=2.5, pattern="stone")
clear()

print("== cylinder")
changed("cylinder r=4 h=5 -> %d" % we_cylinder(4, 4, 5, True), we_cylinder(4, 4, 5, True), "cylinder", base=[0, 1, 0], radius=4, height=5, pattern="stone")
clear()
changed("hollow cylinder r=4 h=5 -> %d" % we_cylinder(4, 4, 5, False), we_cylinder(4, 4, 5, False), "cylinder", base=[0, 1, 0], radius=4, height=5, pattern="stone", hollow=True)
check("hollow cylinder centre is air", block(0, 3, 0) == "air", block(0, 3, 0))
clear()
changed("cylinder negative height goes down (r=2 h=-3)", we_cylinder(2, 2, 3, True), "cylinder", base=[0, 10, 0], radius=2, height=-3, pattern="stone")
check("  ...top layer at y=9, base layer empty", block(0, 9, 0) == "stone" and block(0, 10, 0) == "air" and block(0, 7, 0) == "stone" and block(0, 6, 0) == "air", (block(0, 9, 0), block(0, 10, 0), block(0, 7, 0), block(0, 6, 0)))
clear()
changed("elliptic cylinder 5/2 h=2 -> %d" % we_cylinder(5, 2, 2, True), we_cylinder(5, 2, 2, True), "cylinder", base=[0, 1, 0], radii=[5, 2], height=2, pattern="stone")
clear()

print("== pyramid")
changed("pyramid size=4 -> %d" % we_pyramid(4, True), we_pyramid(4, True), "pyramid", base=[0, 1, 0], size=4, pattern="sandstone")
check("  ...apex at y=4, base corner at (3,1,3)", block(0, 4, 0) == "sandstone" and block(3, 1, 3) == "sandstone" and block(4, 1, 0) == "air", (block(0, 4, 0), block(3, 1, 3), block(4, 1, 0)))
clear()
changed("hollow pyramid size=4 -> %d" % we_pyramid(4, False), we_pyramid(4, False), "pyramid", base=[0, 1, 0], size=4, pattern="sandstone", hollow=True)
check("  ...base centre is air", block(0, 1, 0) == "air", block(0, 1, 0))
clear()

print("== line")
changed("axis line 10 long", 10, "line", **{"from": [0, 5, 0], "to": [9, 5, 0], "pattern": "oak_log[axis=x]"})
changed("diagonal (0,0,0)-(5,3,2) -> 6", 6, "line", **{"from": [0, 10, 0], "to": [5, 13, 2], "pattern": "stone"})
check("  ...endpoints placed", block(0, 10, 0) == "stone" and block(5, 13, 2) == "stone")
clear()
changed("thick line radius 1, 5 long -> 5 centres + 4 side neighbours each + 2 end caps = 27", 27, "line", **{"from": [0, 10, 0], "to": [4, 10, 0], "thickness": 1, "pattern": "stone"})
clear()

print("== generate")
changed("local: y < 3 over 5x5x5 at y=1 -> 50", 50, "generate", **{"from": [0, 1, 0], "size": [5, 5, 5], "expression": "y < 3", "coordinates": "local", "pattern": "stone"})
clear()
changed("local: column x==2 && z==2 -> 5", 5, "generate", **{"from": [0, 1, 0], "size": [5, 5, 5], "expression": "x == 2 && z == 2", "coordinates": "local", "pattern": "stone"})
clear()
n = 11
changed("unit sphere over 11^3 -> %d" % unit_sphere_count(n), unit_sphere_count(n), "generate", **{"from": [0, 1, 0], "size": [n, n, n], "expression": "x^2+y^2+z^2 < 1", "pattern": "stone"})
clear()
err, text, st = call("generate", **{"from": [0, 1, 0], "size": [n, n, n], "expression": "x^2+y^2+z^2 < 1", "pattern": "stone", "hollow": True})
check("hollow unit sphere: fewer blocks, centre air", not err and 0 < st["changed"] < unit_sphere_count(n) and block(5, 6, 5) == "air", (text, block(5, 6, 5)))
clear()
changed("center coords: abs(x) <= 1 && abs(z) <= 1 && y <= 0 over 11x5x11 -> 3*3*3=27", 27, "generate", **{"from": [0, 1, 0], "size": [11, 5, 11], "expression": "abs(x) <= 1 && abs(z) <= 1 && y <= 0", "coordinates": "center", "pattern": "stone"})
clear()
changed("assignment + sequence: r = sqrt(x^2+z^2); r < 0.3 && y < 0 (unit, 11^3)", sum(1 for x in range(11) for y in range(11) for z in range(11) if math.sqrt(((x-5)/5)**2 + ((z-5)/5)**2) < 0.3 and (y-5)/5 < 0), "generate", **{"from": [0, 1, 0], "size": [11, 11, 11], "expression": "r = sqrt(x^2+z^2); r < 0.3 && y < 0", "pattern": "stone"})
clear()
changed("ternary + power precedence: (y > 0 ? 1 : 0) over 3x2x3 local -> 9", 9, "generate", **{"from": [0, 0, 0], "size": [3, 2, 3], "expression": "y > 0 ? 1 : 0", "coordinates": "local", "pattern": "stone"})
clear()
changed("left-assoc power 2^3^2 == 64", 1, "generate", **{"from": [0, 1, 0], "size": [1, 1, 1], "expression": "2^3^2 == 64", "pattern": "stone"})
changed("modulo and unary minus: -7 % 3 == -1", 1, "generate", **{"from": [0, 2, 0], "size": [1, 1, 1], "expression": "-7 % 3 == -1", "pattern": "stone"})
changed("pi/e constants", 1, "generate", **{"from": [0, 3, 0], "size": [1, 1, 1], "expression": "abs(sin(pi)) < 0.001 && abs(log(e) - 1) < 0.001", "pattern": "stone"})
changed("min/max varargs, atan2, round", 1, "generate", **{"from": [0, 4, 0], "size": [1, 1, 1], "expression": "min(3,1,2) == 1 && max(3,1,2) == 3 && abs(atan2(1,1) - pi/4) < 0.001 && round(2.5) == 3", "pattern": "stone"})
clear()
err, text, st = call("generate", **{"from": [0, 1, 0], "size": [30, 12, 30], "expression": "y < 6 + perlin(7, x, 0, z, 0.1, 3, 0.5) * 5", "coordinates": "local", "pattern": "stone"})
check("perlin terrain: some but not all of 10800", not err and 1000 < st["changed"] < 10000, text)
err2, text2, st2 = call("generate", **{"from": [0, 1, 0], "size": [30, 12, 30], "expression": "y < 6 + perlin(7, x, 0, z, 0.1, 3, 0.5) * 5", "coordinates": "local", "pattern": "stone"})
check("perlin is deterministic (second run changes 0)", not err2 and st2["changed"] == 0 and st2["unchanged"] == st["changed"], text2)
top = [y for y in range(1, 13) if block(15, y, 15) != "air"]
check("terrain column at (15,*,15) is solid from the ground up", top == list(range(1, top[-1] + 1)) if top else False, top)
clear()
err, text, st = call("generate", **{"from": [0, 1, 0], "size": [20, 1, 20], "expression": "voronoi(3, x, 0, z, 0.2) > 0", "coordinates": "local", "pattern": "stone"})
check("voronoi splits the plane", not err and 50 < st["changed"] < 350, text)
err, text, st = call("generate", **{"from": [0, 1, 0], "size": [20, 1, 20], "expression": "ridgedmulti(3, x, 0, z, 0.1, 2) > 0", "coordinates": "local", "pattern": "stone"})
check("ridgedmulti produces a mix", not err and 20 < st["changed"] < 380, text)
clear()

print("== expression errors")
expect_error("unknown function", "unknown function 'sine'", "generate", **{"from": [0, 1, 0], "size": [2, 2, 2], "expression": "sine(x)", "pattern": "stone"})
expect_error("unknown variable", "unknown variable 'q'", "generate", **{"from": [0, 1, 0], "size": [2, 2, 2], "expression": "q < 1", "pattern": "stone"})
expect_error("if statement unsupported", "ternary", "generate", **{"from": [0, 1, 0], "size": [2, 2, 2], "expression": "if (x > 0) 1; else 0", "pattern": "stone"})
expect_error("syntax error position", "[HERE]", "generate", **{"from": [0, 1, 0], "size": [2, 2, 2], "expression": "x +* 2", "pattern": "stone"})
expect_error("arity", "takes 7 arguments", "generate", **{"from": [0, 1, 0], "size": [2, 2, 2], "expression": "perlin(1, x, y)", "pattern": "stone"})
expect_error("bad coordinates", "unit, center, or local", "generate", **{"from": [0, 1, 0], "size": [2, 2, 2], "expression": "1", "coordinates": "world", "pattern": "stone"})
expect_error("sphere needs radius or radii", "exactly one", "sphere", center=[0, 1, 0], pattern="stone")
expect_error("cylinder zero height", "must not be 0", "cylinder", base=[0, 1, 0], radius=2, height=0, pattern="stone")
expect_error("pyramid size 0", "at least 1", "pyramid", base=[0, 1, 0], size=0, pattern="stone")

print("== shapes respect masks and patterns")
call("fill", **{"from": [-6, 1, -6], "size": [13, 1, 13], "pattern": "grass_block"})
changed("sphere masked to the grass layer changes only its equatorial disc (%d)" % we_cylinder(5, 5, 1, True), we_cylinder(5, 5, 1, True), "sphere", center=[0, 1, 0], radius=5, pattern="stone", mask="grass_block")
clear()

print("== edit_settings / block updates")
err, text, st = call("edit_settings")
check("defaults: connect, no physics", not err and st["updates"] == "connect" and st["physics"] is False, text)
# floating torch: with 'connect', removing the block below pops it; with 'none', it stays
call("set_block", x=0, y=6, z=0, block="stone")
call("set_block", x=0, y=7, z=0, block="torch")
check("torch on stone", block(0, 7, 0) == "torch", block(0, 7, 0))
call("set_block", x=0, y=6, z=0, block="air")
check("connect: torch pops when support removed", block(0, 7, 0) == "air", block(0, 7, 0))
call("set_block", x=0, y=6, z=0, block="stone")
call("set_block", x=0, y=7, z=0, block="torch")
call("set_block", x=0, y=6, z=0, block="air", updates="none")
check("updates none: torch survives support removal", block(0, 7, 0) == "torch", block(0, 7, 0))
call("set_block", x=2, y=7, z=0, block="oak_door[half=lower,facing=north]", updates="none")
check("updates none: mid-air lower door half stays", block(2, 7, 0).startswith("oak_door"), block(2, 7, 0))
err, text, st = call("edit_settings", updates="none")
check("session default switched to none", not err and st["updates"] == "none", text)
call("set_block", x=4, y=7, z=0, block="torch")
check("session none: floating torch placed and kept", block(4, 7, 0) == "torch", block(4, 7, 0))
expect_error("physics with none is rejected", "physics needs block updates", "fill", **{"from": [0, 1, 0], "size": [2, 2, 2], "pattern": "stone", "physics": True})
call("edit_settings", updates="connect")
call("fill", **{"from": [10, 1, 0], "size": [4, 1, 1], "pattern": "oak_fence", "updates": "none"})
b = block(11, 1, 0)
check("updates none: fences do not auto-connect", "east=false" in b and "west=false" in b, b)
call("fill", **{"from": [10, 2, 0], "size": [4, 1, 1], "pattern": "oak_fence"})
b = block(11, 2, 0)
check("connect: fences connect", "east=true" in b and "west=true" in b, b)
clear()

print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
