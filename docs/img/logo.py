#!/usr/bin/env python3
"""Builds and renders the VoxelMCP logo through the mod's own MCP tools. Nothing else touches the pixels.

    python3 docs/img/logo.py [http://127.0.0.1:8642] [out_dir]

Writes header.png (the README header: mark and wordmark in one render), logo.png (the mark, 512 px) and
icon.png (the mark, 128 px) into out_dir. Each file is the PNG the `render` tool returned, byte for byte.
Needs a running VoxelMCP server with nobody building near world (0, 120, 200).
"""
import base64, json, math, os, sys, time, urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8642"
OUT = sys.argv[2] if len(sys.argv) > 2 else os.path.dirname(os.path.abspath(__file__))
MCP = BASE + "/mcp"
VIEW, PITCH = "north-east", 30  # the isometric view: 45° heading, 30° down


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


# ---- the scene ---------------------------------------------------------------------------------
N, CUT = 10, 5
BANDS = ["purple_concrete"] * 3 + ["blue_concrete"] * 3 + ["light_blue_concrete"] * 3 + ["white_concrete"]
FONT = {  # 5x9: a corner-on cube is wider than it is tall on screen, so the letters are drawn tall
    "V": ["X...X", "X...X", "X...X", "X...X", "X...X", "X...X", "X...X", ".X.X.", "..X.."],
    "o": [".....", ".....", ".....", ".XXX.", "X...X", "X...X", "X...X", "X...X", ".XXX."],
    "x": [".....", ".....", ".....", "X...X", "X...X", ".X.X.", "..X..", ".X.X.", "X...X"],
    "e": [".....", ".....", ".....", ".XXX.", "X...X", "X...X", "XXXXX", "X....", ".XXXX"],
    "l": ["X", "X", "X", "X", "X", "X", "X", "X", "X"],
    "M": ["X...X", "XX.XX", "X.X.X", "X.X.X", "X...X", "X...X", "X...X", "X...X", "X...X"],
    "C": [".XXX.", "X...X", "X....", "X....", "X....", "X....", "X....", "X...X", ".XXX."],
    "P": ["XXXX.", "X...X", "X...X", "X...X", "XXXX.", "X....", "X....", "X....", "X...."],
    " ": [".", ".", ".", ".", ".", ".", ".", ".", "."],
}
WORDS = [("Voxel", "light_blue_concrete"), (" ", None), ("MCP", "orange_concrete")]


def build():
    """Places the scene and returns every block position, for framing."""
    call("fill", **{"from": [-70, 0, -70], "size": [100, 40, 100], "pattern": "air"})
    placed = []
    # a banded cube; its top north-east corner cut along a diagonal plane (Manhattan distance < CUT)
    for y in range(1, N + 1):
        call("fill", **{"from": [0, y, 0], "size": [N, 1, N], "pattern": BANDS[y - 1]})
    gone = []
    for x in range(N):
        for y in range(1, N + 1):
            for z in range(N):
                if (N - 1 - x) + (N - y) + z < CUT:
                    gone.append([x, y, z, 0])
                else:
                    placed.append((x, y, z))
    call("set_blocks", blocks=gone, palette=["air"])
    # the missing blocks on their way in: up and out of the north face, shrinking with distance
    cx, cy, cz = N - 1, N, 0
    incoming = []
    for dist, size in [(2, 2), (5, 2), (8, 1), (10, 1), (13, 1)]:
        for dx in range(size):
            for dy in range(size):
                for dz in range(size):
                    incoming.append((cx + dx - (size - 1), cy + dist + dy, cz - dist - dz))
    for dx, dy, dz in [(-1, 5, -3), (1, 6, -7), (0, 9, -6), (-1, 9, -11)]:
        incoming.append((cx + dx, cy + dy, cz + dz))
    call("set_blocks", blocks=[[*p, 0] for p in incoming], palette=["orange_concrete"])
    placed += incoming
    # the wordmark, legible at 45°: every pixel is one cube on the (-x, -z) diagonal, which the camera sees
    # corner-on, north and east face side by side; a row of pixels is then horizontal on screen and no
    # face lands in a neighbouring gap. Column i sits at (-i, y, -i), starting three steps past the
    # cube's right-hand corner (0, 0), standing on the same ground.
    letters, palette, col = [], [], 3
    for word, block in WORDS:
        if block and block not in palette:
            palette.append(block)
        for ch in word:
            rows = FONT[ch]
            for r, row in enumerate(rows):
                for c, cell in enumerate(row):
                    if cell == "X":
                        p = (-(col + c), 1 + len(rows) - 1 - r, -(col + c))
                        letters.append([*p, palette.index(block)])
                        placed.append(p)
            col += len(rows[0]) + 1
    call("set_blocks", blocks=letters, palette=palette)
    return placed


# ---- framing: choose zoom and focus so the blocks, not their bounding box, fill the image --------
def framing(placed, width, height=None, margin=0.03):
    cam = (1 / math.sqrt(2), 0, -1 / math.sqrt(2))  # the north-east camera, as RenderTool places it
    cp, sp = math.cos(math.radians(PITCH)), math.sin(math.radians(PITCH))
    f = (-cam[0] * cp, -sp, -cam[2] * cp)

    def cross(a, b):
        return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    def norm(v):
        l = math.sqrt(sum(c * c for c in v))
        return tuple(c / l for c in v)

    right = norm(cross(f, (0, 1, 0)))
    up = norm(cross(right, f))

    def proj(p):
        return sum(p[i] * right[i] for i in range(3)), sum(p[i] * up[i] for i in range(3))

    corners = [(x + dx, y + dy, z + dz) for (x, y, z) in placed for dx in (0, 1) for dy in (0, 1) for dz in (0, 1)]
    rs, us = zip(*(proj(p) for p in corners))
    cw, ch = max(rs) - min(rs), max(us) - min(us)
    cr, cu = (max(rs) + min(rs)) / 2, (max(us) + min(us)) / 2
    if height is None:
        height = max(64, round(width * ch / cw))
    xs, ys, zs = zip(*placed)
    lo, hi = [min(xs), min(ys), min(zs)], [max(xs), max(ys), max(zs)]
    box = [(bx, by, bz) for bx in (lo[0], hi[0] + 1) for by in (lo[1], hi[1] + 1) for bz in (lo[2], hi[2] + 1)]
    brs, bus = zip(*(proj(p) for p in box))
    scale_box = max((max(brs) - min(brs)) / (width * 0.94), (max(bus) - min(bus)) / (height * 0.94))
    scale_want = max(cw / (width * (1 - 2 * margin)), ch / (height * (1 - 2 * margin)))
    ymid = (lo[1] + hi[1] + 1) / 2  # focus: a block whose centre projects onto the content centre
    a, b, c, d = right[0], right[2], up[0], up[2]
    e1, e2 = cr - right[1] * ymid, cu - up[1] * ymid
    det = a * d - b * c
    fx, fz = (e1 * d - b * e2) / det, (a * e2 - e1 * c) / det
    return lo, hi, [round(fx - 0.5), round(ymid - 0.5), round(fz - 0.5)], scale_box / scale_want, height


def render(path, placed, width, height=None, margin=0.03):
    lo, hi, focus, zoom, height = framing(placed, width, height, margin)
    text, img = call("render", **{"from": lo, "to": hi, "view": VIEW, "pitch": PITCH, "zoom": round(zoom, 4), "focus": focus,
                                  "width": width, "height": height, "background": "transparent", "supersample": 2})
    open(path, "wb").write(base64.b64decode(img["data"]))
    print(os.path.basename(path), f"{width}x{height}:", text.split(". ")[0])


for _ in range(60):
    try:
        urllib.request.urlopen(BASE + "/health", timeout=2)
        break
    except Exception:
        time.sleep(1)
print(call("set_origin", x=0, y=120, z=200, facing="south")[0].splitlines()[0])
call("edit_settings", updates="none", physics=False)
scene = build()
mark = [p for p in scene if p[0] >= -1]  # the cube and its incoming blocks
render(os.path.join(OUT, "header.png"), scene, 1600)
render(os.path.join(OUT, "logo.png"), mark, 512, 512, margin=0.04)
render(os.path.join(OUT, "icon.png"), mark, 128, 128, margin=0.04)
call("fill", **{"from": [-70, 0, -70], "size": [100, 40, 100], "pattern": "air"})
