#!/usr/bin/env python3
"""Assertion-based checks for set_blocks and run_script."""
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
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + str(detail)[:260]))
    if not cond:
        failures += 1

def block(x, y, z):
    return call("get_block", x=x, y=y, z=z)[1]

def clear():
    call("fill", **{"from": [-5, 0, -5], "size": [60, 40, 60], "pattern": "air"})

print("== setup")
call("set_origin", x=800, y=100, z=800, facing="south")
clear()

print("== set_blocks")
err, text, st = call("set_blocks", blocks=[[0, 1, 0, "stone"], [1, 1, 0, "oak_planks"], [2, 1, 0, "oak_stairs[facing=north,half=top]"]])
check("three blocks with strings", not err and st["changed"] == 3, text)
check("  ...states kept", block(2, 1, 0).startswith("oak_stairs[facing=north,half=top"), block(2, 1, 0))
err, text, st = call("set_blocks", palette=["stone", "glass"], blocks=[[0, 2, 0, 0], [1, 2, 0, 1], [2, 2, 0, 0]])
check("palette indices", not err and st["changed"] == 3 and block(1, 2, 0) == "glass", (text, block(1, 2, 0)))
err, text, st = call("set_blocks", blocks=[[5, 1, 5, "stone"], [5, 1, 5, "dirt"]])
check("last write wins, counted once", not err and st["changed"] == 1 and block(5, 1, 5) == "dirt", (text, block(5, 1, 5)))
err, text, st = call("set_blocks", blocks=[[5, 1, 5, "dirt"]])
check("unchanged reported", not err and st["changed"] == 0 and st["unchanged"] == 1, text)
err, text, st = call("undo")
check("undo reverts the deduplicated batch to air (stone never landed)", not err and block(5, 1, 5) == "air", (text, block(5, 1, 5)))
big = [[x, 3, z, 0] for x in range(40) for z in range(40)]
err, text, st = call("set_blocks", palette=["stone"], blocks=big)
check("1600-block batch", not err and st["changed"] == 1600, text)
err, text, _ = call("set_blocks", blocks=[[0, 1, 0, 7]])
check("palette index without palette", err and "palette has 0" in text, text)
err, text, _ = call("set_blocks", blocks=[[0, 1, "a", "stone"]])
check("bad coordinate", err and "must be an integer" in text, text)
err, text, _ = call("set_blocks", blocks=[[0, 1, 0, "oak_wood_planks"]])
check("did-you-mean surfaces", err and "Did you mean" in text, text)
err, text, _ = call("set_blocks", blocks=[[0, 1, 0, "oak_stairs[facing=inward]"]])
check("auto orientation rejected with guidance", err and "needs a shape" in text, text)
clear()

print("== run_script basics")
err, text, st = call("run_script", script="for (let x = 0; x < 10; x++) set(x, 1, 0, 'stone'); count()")
check("loop of set() places 10, completion value returned", not err and st["changed"] == 10 and st.get("value") == "10", text)
err, text, st = call("run_script", script="log('hello', 42); const n = fill(0, 2, 0, 4, 2, 4, 'oak_planks'); log('filled', n); n")
check("log lines and fill count", not err and "hello 42" in text and "filled 25" in text and st["changed"] == 25, text)
err, text, st = call("run_script", script="sphere(10, 8, 10, 4, 'glass', {hollow: true})")
check("hollow sphere via script", not err and st["changed"] > 0 and block(10, 8, 10) == "air" and block(14, 8, 10) == "glass", (text, block(10, 8, 10), block(14, 8, 10)))
err, text, st = call("run_script", script="cylinder(20, 1, 20, 3, 5, 'stone_bricks', {hollow: true}); pyramid(30, 1, 30, 4, 'sandstone'); line(0, 5, 20, 9, 9, 25, 'oak_log[axis=auto]', {thickness: 0})")
check("cylinder, pyramid, line in one script", not err and st["changed"] > 100, text)
check("  ...line axis=auto resolved", "axis=x" in block(4, 7, 22) or "axis=" in block(0, 5, 20), (block(4, 7, 22), block(0, 5, 20)))
err, text, st = call("run_script", script="sphere(10, 20, 10, 3, 'stone_brick_stairs[facing=inward,half=auto]', {hollow: true})")
check("auto orientation inside script shapes", not err and "facing=west" in block(13, 20, 10) and "half=top" in block(13, 19, 10), (block(13, 20, 10), block(13, 19, 10)))
err, text, st = call("run_script", script="set(0, 30, 0, '70%stone,30%andesite'); get(0, 30, 0) === 'air' ? 'missed' : 'buffered-only'")
check("get() reads the world before apply (buffer not yet applied)", not err and st.get("value") == "missed", text)
check("  ...and the block landed after the script", block(0, 30, 0) in ("stone", "andesite"), block(0, 30, 0))
err, text, st = call("run_script", script="set(1, 30, 0, 'stone'); get(1, 30, 0)")
err2, text2, st2 = call("run_script", script="get(1, 30, 0)")
check("get() sees a previous script's blocks", not err2 and st2.get("value") == "stone", text2)
err, text, st = call("run_script", script="""
  // procedural: a ring of pillars with random heights and a perlin-shaped mound
  for (let i = 0; i < 8; i++) {
    const a = i / 8 * Math.PI * 2, x = Math.round(25 + Math.cos(a) * 8), z = Math.round(25 + Math.sin(a) * 8);
    cylinder(x, 1, z, 0, 3 + (i % 3), 'stone_bricks');
  }
  let placed = 0;
  for (let x = 15; x <= 35; x++) for (let z = 15; z <= 35; z++) {
    const h = Math.max(0, Math.round(2 + perlin(3, x, 0, z, 0.15, 2, 0.5) * 2));
    for (let y = 1; y <= h; y++) { set(x, y, z, 'dirt'); placed++; }
  }
  log('mound blocks', placed);
  count()
""", description="pillars and mound")
check("procedural script with math + noise", not err and st["changed"] > 200 and "mound blocks" in text, text)
err, text, st = call("history")
check("history label from description", st["undo"][0]["description"].startswith("script: pillars and mound"), st["undo"][0]["description"])
err, text, st = call("run_script", script="const a = []; for (let i = 0; i < 5; i++) a.push(i * i); a.map(v => v + 1).join(',')")
check("ES6 features, no placement", not err and st.get("value") == "1,2,5,10,17" and "placed nothing" in text, text)
clear()

print("== run_script errors")
err, text, _ = call("run_script", script="set(0, 1, 0, 'stone'")
check("syntax error with line", err and "script error at line 1" in text, text)
err, text, _ = call("run_script", script="log('before'); nope()")
check("runtime error keeps the log", err and "nope" in text and "before" in text, text)
err, text, _ = call("run_script", script="set(0, 1, 0, 'stonee')")
check("bad block string explained", err and "Did you mean" in text, text)
err, text, _ = call("run_script", script="set('a', 1, 0, 'stone')")
check("bad argument named", err and "argument 'x'" in text, text)
err, text, _ = call("run_script", script="while (true) {}")
check("infinite loop hits the time limit", err and "time limit" in text, text)
err, text, _ = call("run_script", script="java.lang.System.exit(1)")
check("no Java access from scripts", err and ("java" in text.lower() or "not defined" in text), text)
err, text, _ = call("run_script", script="fill(0,0,0, 3000, 300, 3000, 'stone')")
check("oversized shape rejected", err and "limit" in text, text)

print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
