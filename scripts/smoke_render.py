#!/usr/bin/env python3
"""Assertion-based checks for the render tool."""
import json, struct, sys, urllib.request, base64, os, tempfile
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
    text = next(c["text"] for c in res["content"] if c["type"] == "text")
    image = next((c for c in res["content"] if c["type"] == "image"), None)
    return res["isError"], text, res.get("structuredContent"), image

def check(name, cond, detail=""):
    global failures
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + str(detail)[:220]))
    if not cond:
        failures += 1

def png_size(data):
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    w, h = struct.unpack(">II", data[16:24])
    return w, h

print("== setup")
call("set_origin", x=600, y=100, z=600, facing="south")
call("fill", **{"from": [-2, 0, -2], "size": [30, 20, 30], "pattern": "air"})
call("fill", **{"from": [0, 0, 0], "size": [20, 1, 20], "pattern": "grass_block"})
call("fill", **{"from": [4, 1, 4], "size": [8, 5, 8], "pattern": "stone_bricks", "mode": "walls"})
call("fill", **{"from": [4, 6, 4], "size": [8, 1, 8], "pattern": "dark_oak_planks"})
call("sphere", center=[15, 4, 15], radius=3, pattern="glass", hollow=True)

print("== image plumbing")
err, text, st, img = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22]})
check("returns an image", not err and img is not None and img.get("mimeType") == "image/png", text)
data = base64.b64decode(img["data"])
check("default size 800x600", png_size(data) == (800, 600), png_size(data))
check("coverage reported and plausible", 0.05 < st["coverage"] < 0.9 and "cover" in text, (st["coverage"], text))
check("textures were used (dev classpath has the client assets)", st.get("textured") is True, text)
check("text names the view and axes", "north-east" in text and "+x" in text and "+z" in text, text)
open(os.path.join(tempfile.gettempdir(), "voxelmcp_render_test.png"), "wb").write(data)  # for eyeballing

err, text, st, img = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "width": 320, "height": 240, "view": "top"})
check("custom size honoured", png_size(base64.b64decode(img["data"])) == (320, 240))
check("top view reported", "from the top" in text, text)

err, text, st, img = call("render", **{"from": [0, 12, 0], "size": [5, 5, 5]})
check("empty box: coverage 0 and says so", not err and st["coverage"] == 0 and "Nothing but sky" in text, text)

print("== yaw and supersampling")
err, text, sty, imgy = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "yaw": 26.57, "pitch": 30})
check("yaw renders and is reported", not err and "heading 26.6°" in text and abs(sty["yaw"] - 26.57) < 0.01, text)
err, text, st45, _ = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "yaw": 45, "pitch": 30})
err, text, stne, _ = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "view": "north-east", "pitch": 30})
check("yaw 45 matches the north-east view", abs(st45["coverage"] - stne["coverage"]) < 0.002, (st45["coverage"], stne["coverage"]))
err, text, sts, imgs = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "width": 200, "height": 150, "supersample": 3})
check("supersampled image keeps its size", not err and png_size(base64.b64decode(imgs["data"])) == (200, 150) and sts["supersample"] == 3, text)
err, text, st1, _ = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "width": 200, "height": 150})
check("supersampling does not change coverage much", abs(sts["coverage"] - st1["coverage"]) < 0.02, (sts["coverage"], st1["coverage"]))

print("== views and zoom")
cov = {}
for view in ["north", "east", "south", "west", "north-west", "south-east"]:
    err, text, st, img = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "view": view, "pitch": 25})
    cov[view] = st["coverage"]
    check(f"view {view} renders", not err and st["coverage"] > 0.05, text)
err, text, st1, _ = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "zoom": 1})
err, text, st2, _ = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "zoom": 2})
check("zoom 2 doubles pixels per block", abs(st2["pixelsPerBlock"] / st1["pixelsPerBlock"] - 2) < 0.01, (st1["pixelsPerBlock"], st2["pixelsPerBlock"]))
err, text, st3, img3 = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "zoom": 4, "focus": [15, 4, 15], "view": "top"})
check("focus + zoom: centred on the glass sphere, still covered", not err and "centred on (15, 4, 15)" in text and st3["coverage"] > 0.3, (text, st3.get("coverage")))
err, text, st4, _ = call("render", **{"from": [-1, 0, -1], "size": [22, 10, 22], "zoom": 4, "focus": [10, 9, 10], "view": "north", "pitch": 10})
check("focus above the roof at zoom 4 shows less than the sphere focus", not err and st4["coverage"] < st3["coverage"], (st3.get("coverage"), st4.get("coverage")))

print("== non-full blocks keep their shape")
call("fill", **{"from": [-2, 0, -2], "size": [30, 20, 30], "pattern": "air"})
call("set_block", x=0, y=1, z=0, block="stone_bricks")
err, text, cube, _ = call("render", **{"from": [0, 1, 0], "size": [1, 1, 1], "view": "north", "pitch": 0, "width": 200, "height": 200})
call("set_block", x=0, y=1, z=0, block="stone_brick_stairs[facing=north,half=bottom]")
err, text, stair, _ = call("render", **{"from": [0, 1, 0], "size": [1, 1, 1], "view": "east", "pitch": 0, "width": 200, "height": 200})
check("a stair seen from the side covers about 3/4 of a cube's silhouette", 0.6 < stair["coverage"] / cube["coverage"] < 0.85, (cube["coverage"], stair["coverage"]))
call("set_block", x=0, y=1, z=0, block="stone_brick_slab")
err, text, slab, _ = call("render", **{"from": [0, 1, 0], "size": [1, 1, 1], "view": "east", "pitch": 0, "width": 200, "height": 200})
check("a bottom slab covers about half", 0.4 < slab["coverage"] / cube["coverage"] < 0.6, (cube["coverage"], slab["coverage"]))
call("set_block", x=0, y=1, z=0, block="air")
call("fill", **{"from": [0, 0, 0], "size": [20, 1, 20], "pattern": "grass_block"})
call("fill", **{"from": [4, 1, 4], "size": [8, 5, 8], "pattern": "stone_bricks", "mode": "walls"})
call("fill", **{"from": [4, 6, 4], "size": [8, 1, 8], "pattern": "dark_oak_planks"})
call("sphere", center=[15, 4, 15], radius=3, pattern="glass", hollow=True)

print("== rotated frame renders the same scene")
call("set_origin", x=600, y=100, z=600, facing="east")
err, text, st, img = call("render", **{"from": [0, 0, 0], "size": [3, 3, 3]})
check("rotated frame render works", not err, text)
call("set_origin", x=600, y=100, z=600, facing="south")

print("== errors")
err, text, _, _ = call("render", **{"from": [0, 0, 0], "size": [5, 5, 5], "view": "behind"})
check("bad view", err and "view must be" in text, text)
err, text, _, _ = call("render", **{"from": [0, 0, 0], "size": [3000, 300, 3000]})
check("volume cap", err and "render at most" in text, text)
err, text, _, _ = call("render", **{"from": [0, 0, 0]})
check("needs to or size", err and "exactly one" in text, text)

print("== cleanup")
call("fill", **{"from": [-2, 0, -2], "size": [30, 20, 30], "pattern": "air"})
print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
