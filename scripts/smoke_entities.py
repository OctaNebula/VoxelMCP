#!/usr/bin/env python3
"""Assertion-based checks for set_properties, block_entity, set_sign, set_container, and set_block data."""
import json, sys, urllib.request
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
    print(("  ok   " if cond else "  FAIL ") + name + ("" if cond else "  -> " + str(detail)[:280]))
    if not cond:
        failures += 1

def block(x, y, z):
    return call("get_block", x=x, y=y, z=z)[1]

def prop(state, name):
    if "[" not in state:
        return None
    for kv in state[state.index("[") + 1:state.index("]")].split(","):
        k, v = kv.split("=")
        if k == name:
            return v
    return None

print("== setup")
call("set_origin", x=1200, y=100, z=1200, facing="south")
call("fill", **{"from": [-2, 0, -2], "size": [30, 12, 30], "pattern": "air"})

print("== set_properties: single block")
call("set_block", x=0, y=1, z=0, block="oak_stairs[facing=north]")
err, text, st = call("set_properties", x=0, y=1, z=0, properties={"facing": "west", "half": "top"})
check("turn and flip a stair", not err and prop(block(0, 1, 0), "facing") == "west" and prop(block(0, 1, 0), "half") == "top", (text, block(0, 1, 0)))
call("set_block", x=1, y=1, z=0, block="oak_door[half=lower,facing=north]", updates="none")
call("set_block", x=1, y=2, z=0, block="oak_door[half=upper,facing=north]", updates="none")
err, text, st = call("set_properties", x=1, y=1, z=0, properties={"open": True})
check("open a door with a boolean", not err and prop(block(1, 1, 0), "open") == "true", (text, block(1, 1, 0)))
call("set_block", x=2, y=1, z=0, block="furnace[facing=north]")
err, text, st = call("set_properties", x=2, y=1, z=0, properties={"lit": "true"})
check("light a furnace", not err and prop(block(2, 1, 0), "lit") == "true", (text, block(2, 1, 0)))
err, text, _ = call("set_properties", x=2, y=1, z=0, properties={"half": "top"})
check("missing property explained with the block's properties", err and "has no property 'half'" in text and "facing=" in text, text)
err, text, _ = call("set_properties", x=0, y=1, z=0, properties={"facing": "up"})
check("invalid value explained with valid ones", err and "not a valid facing" in text and "north|south|west|east" in text, text)
err, text, st = call("undo")
check("property edits are undoable", not err and prop(block(2, 1, 0), "lit") == "false", (text, block(2, 1, 0)))

print("== set_properties: region with mask")
call("fill", **{"from": [10, 1, 0], "size": [5, 1, 1], "pattern": "oak_stairs[facing=north]"})
call("set_block", x=12, y=1, z=0, block="stone")
call("fill", **{"from": [10, 1, 1], "size": [5, 1, 1], "pattern": "oak_trapdoor[facing=north]"})
err, text, st = call("set_properties", **{"from": [10, 1, 0], "size": [5, 1, 2], "properties": {"facing": "south"}})
check("region: stairs and trapdoors turned, stone skipped", not err and st["changed"] == 9 and st["withoutProperty"] == 1 and prop(block(10, 1, 0), "facing") == "south" and prop(block(14, 1, 1), "facing") == "south", (text, block(10, 1, 0), block(14, 1, 1)))
err, text, st = call("set_properties", **{"from": [10, 1, 0], "size": [5, 1, 2], "properties": {"open": "true"}, "mask": "oak_trapdoor"})
check("region with mask: only trapdoors opened", not err and st["changed"] == 5 and prop(block(11, 1, 1), "open") == "true" and "open" not in block(11, 1, 0), (text, block(11, 1, 1)))
err, text, st = call("set_properties", **{"from": [10, 1, 0], "size": [5, 1, 2], "properties": {"half": "top"}})
check("value valid for some blocks, invalid for none here", not err and st["changed"] == 9, text)
err, text, _ = call("set_properties", x=10, y=1, z=0, properties={})
check("empty properties rejected", err and "non-empty" in text, text)

print("== block_entity get / merge")
call("set_block", x=0, y=5, z=0, block="chest[facing=north]")
err, text, st = call("block_entity", action="get", x=0, y=5, z=0)
check("get on an empty chest returns data", not err and "Items" in st["data"], text)
err, text, st = call("block_entity", action="merge", x=0, y=5, z=0, data='{Items:[{Slot:0b,id:"minecraft:diamond",count:3}]}')
check("merge items", not err and "diamond" in st["data"] and "count:3" in st["data"].replace(" ", ""), text)
err, text, st = call("block_entity", action="get", x=0, y=5, z=0)
check("get reads them back", "diamond" in st["data"], text)
check("get_block flags block entity data", "block entity data" in block(0, 5, 0))
err, text, _ = call("block_entity", action="get", x=5, y=5, z=5)
check("get on air says no data", not err and "no block entity data" in text, text)
err, text, _ = call("block_entity", action="merge", x=5, y=5, z=5, data="{Items:[]}")
check("merge on air explains", err and "no block entity" in text, text)
err, text, _ = call("block_entity", action="merge", x=0, y=5, z=0, data="{Items:[")
check("bad SNBT explained with an example", err and "invalid SNBT" in text and "Example" in text, text)

print("== set_sign")
call("set_block", x=2, y=5, z=0, block="oak_sign[rotation=8]")
err, text, st = call("set_sign", x=2, y=5, z=0, lines=["Hello", "VoxelMCP"], color="red", glowing=True, waxed=True)
check("write a standing sign", not err and "Hello / VoxelMCP" in text, text)
err, text, st = call("block_entity", action="get", x=2, y=5, z=0)
d = st["data"]
check("  ...text, colour, glow and wax stored", "Hello" in d and "VoxelMCP" in d and "red" in d and "has_glowing_text:1b" in d.replace(" ", "") and "is_waxed:1b" in d.replace(" ", ""), d)
call("set_block", x=3, y=5, z=0, block="oak_wall_sign[facing=north]")
err, text, st = call("set_sign", x=3, y=5, z=0, lines=["back"], side="back")
check("wall sign back side", not err and "back_text" in st["data"] and "back" in st["data"], text)
err, text, _ = call("set_sign", x=4, y=5, z=0, lines=["x"])
check("no sign explains how to place one", err and "no sign" in text and "oak_sign" in text, text)
err, text, _ = call("set_sign", x=2, y=5, z=0, lines=["1", "2", "3", "4", "5"])
check("too many lines", err and "up to 4" in text, text)

print("== set_container")
call("set_block", x=5, y=5, z=0, block="barrel[facing=up]")
err, text, st = call("set_container", x=5, y=5, z=0, items=[{"slot": 0, "item": "diamond", "count": 5}, {"slot": 26, "item": "minecraft:oak_log", "count": 64}])
check("fill a barrel", not err and st["slots"] == 27 and "diamond" in st["data"] and "oak_log" in st["data"], text)
err, text, st = call("set_container", x=5, y=5, z=0, items=[{"slot": 1, "item": "emerald"}], keep=True)
check("keep merges with existing", not err and "diamond" in st["data"] and "emerald" in st["data"], text)
err, text, st = call("set_container", x=5, y=5, z=0, items=[{"slot": 2, "item": "apple"}])
check("without keep replaces contents", not err and "diamond" not in st["data"] and "apple" in st["data"], text)
err, text, st = call("set_container", x=5, y=5, z=0, items=[{"slot": 3, "item": "diamond_sword", "components": "{custom_name:'Excalibur'}"}])
check("per-item components", not err and "Excalibur" in st["data"], text)
err, text, _ = call("set_container", x=5, y=5, z=0, items=[{"slot": 30, "item": "stone"}])
check("slot beyond size rejected", err and "beyond" in text, text)
err, text, _ = call("set_container", x=5, y=5, z=0, items=[{"slot": 0, "item": "diamnd"}])
check("unknown item with suggestion", err and "unknown item" in text and "diamond" in text, text)
err, text, _ = call("set_container", x=6, y=5, z=0, items=[{"slot": 0, "item": "stone"}])
check("no container explains", err and "no container" in text, text)
call("set_block", x=7, y=5, z=0, block="hopper")
err, text, st = call("set_container", x=7, y=5, z=0, items=[{"slot": 4, "item": "stone"}])
check("hopper has 5 slots", not err and st["slots"] == 5, text)

print("== set_block with data")
err, text, st = call("set_block", x=8, y=5, z=0, block="chest[facing=south]", data='{Items:[{Slot:13b,id:"minecraft:gold_ingot",count:9}]}')
check("set_block places and fills in one call", not err and "gold_ingot" in st["data"], text)
err, text, _ = call("set_block", x=9, y=5, z=0, block="stone", data="{a:1}")
check("data on a plain block errors clearly", err and "no block entity" in text, text)

print("== cleanup")
call("fill", **{"from": [-2, 0, -2], "size": [30, 12, 30], "pattern": "air"})
print(f"\n{'ALL PASSED' if failures == 0 else str(failures) + ' FAILED'}")
sys.exit(1 if failures else 0)
