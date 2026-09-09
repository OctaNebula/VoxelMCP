#!/usr/bin/env python3
"""Builds and renders the VoxelMCP logo through the mod's own MCP tools.

    python3 docs/img/logo.py [http://127.0.0.1:8642] [out_dir]

Writes logo.png (the mark, 512 px), icon.png (128 px) and header.png (mark + wordmark) into out_dir.
Needs a running VoxelMCP server with nobody building near world (0, 120, 200), and ImageMagick's
`magick` for the trim/scale/compose step. Everything visible in the images is blocks the tools placed
and pixels the `render` tool produced.
"""
import base64, json, os, subprocess, sys, tempfile, time, urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8642"
OUT = sys.argv[2] if len(sys.argv) > 2 else os.path.dirname(os.path.abspath(__file__))
MCP = BASE + "/mcp"


def call(tool, **args):
    body = {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": tool, "arguments": args}}
    req = urllib.request.Request(MCP, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    r = json.load(urllib.request.urlopen(req, timeout=600))
    if "error" in r:
        raise RuntimeError(r["error"])
    res = r["result"]
    text = next(c["text"] for c in res["content"] if c["type"] == "text")
    if res["isError"]:
        raise RuntimeError(text)
    return text, next((c for c in res["content"] if c["type"] == "image"), None)


def render(path, lo, hi, view, pitch, w, h):
    text, img = call("render", **{"from": lo, "to": hi, "view": view, "pitch": pitch, "width": w, "height": h,
                                  "background": "transparent"})
    open(path, "wb").write(base64.b64decode(img["data"]))
    print(text.splitlines()[0])


def clear():
    call("fill", **{"from": [-20, 0, -20], "size": [80, 40, 60], "pattern": "air"})


# ---- the mark: a banded cube whose top north-east corner is still being placed ------------------
N, CUT = 10, 5
BANDS = ["purple_concrete"] * 3 + ["blue_concrete"] * 3 + ["light_blue_concrete"] * 3 + ["white_concrete"]


def mark(path):
    clear()
    for y in range(1, N + 1):
        call("fill", **{"from": [0, y, 0], "size": [N, 1, N], "pattern": BANDS[y - 1]})
    # cut the corner at (x=N-1, y=N, z=0) along a diagonal plane: Manhattan distance < CUT
    gone = [[x, y, z, 0] for x in range(N) for y in range(1, N + 1) for z in range(N)
            if (N - 1 - x) + (N - y) + z < CUT]
    call("set_blocks", blocks=gone, palette=["air"])
    # the missing blocks on their way in: up and out of the north face, shrinking with distance
    cx, cy, cz = N - 1, N, 0
    incoming = []
    for dist, size in [(2, 2), (5, 2), (8, 1), (10, 1), (13, 1)]:
        for dx in range(size):
            for dy in range(size):
                for dz in range(size):
                    incoming.append([cx + dx - (size - 1), cy + dist + dy, cz - dist - dz, 0])
    for dx, dy, dz in [(-1, 5, -3), (1, 6, -7), (0, 9, -6), (-1, 9, -11)]:
        incoming.append([cx + dx, cy + dy, cz + dz, 0])
    call("set_blocks", blocks=incoming, palette=["orange_concrete"])
    render(path, [-2, 1, -16], [N - 1, N + 16, N - 1], "north-east", 30, 1024, 1024)


# ---- the wordmark: a 7-block pixel font, two blocks deep, seen from the south -------------------
FONT = {
    "V": ["X...X", "X...X", "X...X", "X...X", "X...X", ".X.X.", "..X.."],
    "o": [".....", ".....", ".XXX.", "X...X", "X...X", "X...X", ".XXX."],
    "x": [".....", ".....", "X...X", ".X.X.", "..X..", ".X.X.", "X...X"],
    "e": [".....", ".....", ".XXX.", "X...X", "XXXXX", "X....", ".XXXX"],
    "l": ["X", "X", "X", "X", "X", "X", "X"],
    "M": ["X...X", "XX.XX", "X.X.X", "X...X", "X...X", "X...X", "X...X"],
    "C": [".XXX.", "X...X", "X....", "X....", "X....", "X...X", ".XXX."],
    "P": ["XXXX.", "X...X", "X...X", "XXXX.", "X....", "X....", "X...."],
    " ": [".", ".", ".", ".", ".", ".", "."],
}
COLOURS = {"Voxel": "light_blue_concrete", "MCP": "orange_concrete"}


def wordmark(path, depth=2):
    clear()
    palette, blocks, x = [], [], 0
    for word in ["Voxel", " ", "MCP"]:
        for ch in word:
            block = COLOURS.get(word, "air")
            if block not in palette and block != "air":
                palette.append(block)
            rows = FONT[ch]
            for r, row in enumerate(rows):
                for c, cell in enumerate(row):
                    if cell == "X":
                        for z in range(depth):
                            blocks.append([x + c, 7 - r, z, palette.index(block)])
            x += len(rows[0]) + 1
    call("set_blocks", blocks=blocks, palette=palette)
    render(path, [0, 1, 0], [x - 2, 7, depth - 1], "south", 15, 1600, 400)


def magick(*args):
    subprocess.run(["magick", *args], check=True)


for _ in range(60):
    try:
        urllib.request.urlopen(BASE + "/health", timeout=2)
        break
    except Exception:
        time.sleep(1)
print(call("set_origin", x=0, y=120, z=200, facing="south")[0].splitlines()[0])
call("edit_settings", updates="none", physics=False)
tmp = tempfile.mkdtemp()
m, t = os.path.join(tmp, "mark.png"), os.path.join(tmp, "text.png")
mark(m)
wordmark(t)
clear()

# trim, scale, compose
magick(m, "-trim", "+repage", "-resize", "480x480", "-gravity", "center", "-background", "none", "-extent", "512x512",
       "-strip", os.path.join(OUT, "logo.png"))
magick(os.path.join(OUT, "logo.png"), "-filter", "Lanczos", "-resize", "128x128", "-strip", os.path.join(OUT, "icon.png"))
mh, th, gap, pad = 300, 150, 50, 20
magick(m, "-trim", "+repage", "-resize", f"x{mh}", os.path.join(tmp, "m.png"))
magick(t, "-trim", "+repage", "-resize", f"x{th}", os.path.join(tmp, "t.png"))
mw = int(subprocess.check_output(["magick", os.path.join(tmp, "m.png"), "-format", "%w", "info:"]))
tw = int(subprocess.check_output(["magick", os.path.join(tmp, "t.png"), "-format", "%w", "info:"]))
w, h = mw + gap + tw + 2 * pad, mh + 2 * pad
ty = pad + mh * 62 // 100 - th // 2  # centre the text on the cube body, below the incoming blocks
magick("-size", f"{w}x{h}", "xc:none", os.path.join(tmp, "m.png"), "-geometry", f"+{pad}+{pad}", "-composite",
       os.path.join(tmp, "t.png"), "-geometry", f"+{pad + mw + gap}+{ty}", "-composite", "-strip",
       os.path.join(OUT, "header.png"))
print("wrote logo.png, icon.png, header.png to", OUT)
