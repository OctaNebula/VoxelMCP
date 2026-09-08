#!/usr/bin/env bash
# End-to-end smoke test against a running VoxelMCP endpoint.
# Usage: scripts/smoke.sh [http://127.0.0.1:8642]
set -uo pipefail
FAILED_SUITES=0
BASE="${1:-http://127.0.0.1:8642}"
MCP="$BASE/mcp"
H=(-H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream')

rpc() { # rpc <id|null> <method> <params-json>
  local id="$1" method="$2" params="${3:-{\}}"
  curl -sS "${H[@]}" -X POST "$MCP" --data "{\"jsonrpc\":\"2.0\",\"id\":$id,\"method\":\"$method\",\"params\":$params}"
}
call() { # call <tool> <args-json>
  rpc 9 tools/call "{\"name\":\"$1\",\"arguments\":$2}"
}
section() { printf '\n== %s\n' "$1"; }

section "GET /health"
curl -sS "$BASE/health"; echo

section "initialize"
rpc 1 initialize '{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"smoke","version":"0"}}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print(r["protocolVersion"], r["serverInfo"]); print(r["instructions"][:80]+"...")'

section "notifications/initialized -> expect 202"
curl -sS -o /dev/null -w '%{http_code}\n' "${H[@]}" -X POST "$MCP" --data '{"jsonrpc":"2.0","method":"notifications/initialized"}'

section "GET /mcp -> expect 405"
curl -sS -o /dev/null -w '%{http_code}\n' "$MCP"

section "tools/list"
rpc 2 tools/list | python3 -c 'import sys,json; [print(" -", t["name"], "|", t["description"][:70]) for t in json.load(sys.stdin)["result"]["tools"]]'

section "server_info"
call server_info '{}' | python3 -c 'import sys,json; print(json.load(sys.stdin)["result"]["content"][0]["text"])'

section "set_block before origin -> helpful error, unless an origin was restored from disk"
call set_block '{"x":0,"y":0,"z":0,"block":"stone"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"][:90])'

section "set_origin with nobody online -> expect helpful error"
call set_origin '{}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "set_origin explicit at (100,100,100) facing east"
call set_origin '{"x":100,"y":100,"z":100,"facing":"east"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"]); print(r["content"][0]["text"])'

section "set_block local (0,0,5) oak_stairs[facing=north] (frame faces east)"
call set_block '{"x":0,"y":0,"z":5,"block":"oak_stairs[facing=north]"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "get_block local (0,0,5) -> expect facing=north (round trip)"
call get_block '{"x":0,"y":0,"z":5}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "re-anchor same origin facing south (identity); read world (105,100,100) = local (5,0,0) -> expect facing=west"
call set_origin '{"x":100,"y":100,"z":100,"facing":"south"}' >/dev/null
call get_block '{"x":5,"y":0,"z":0}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "get_origin"
call get_origin '{}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"]); print(r["content"][0]["text"].splitlines()[0])'

section "server_info shows origin"
call server_info '{}' | python3 -c 'import sys,json; print([l for l in json.load(sys.stdin)["result"]["content"][0]["text"].splitlines() if l.startswith("Origin")][0])'

section "set_block stone at local (0,1,0), read back"
call set_block '{"x":0,"y":1,"z":0,"block":"stone"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'
call get_block '{"x":0,"y":1,"z":0}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "run_command: time query time"
call run_command '{"command":"time query time"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "run_command: bad command -> error"
call run_command '{"command":"nonsense_cmd"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"][:80])'

section "error: misspelled block -> expect did-you-mean"
call set_block '{"x":0,"y":1,"z":0,"block":"oak_wood_planks"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: bad property -> expect property list"
call set_block '{"x":0,"y":1,"z":0,"block":"oak_stairs[facing=up]"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: missing argument"
call get_block '{"x":0,"y":1}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: out of bounds"
call get_block '{"x":0,"y":900,"z":0}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: unknown tool -> JSON-RPC error"
call nope '{}' | python3 -c 'import sys,json; print(json.load(sys.stdin)["error"])'

section "error: unknown method"
rpc 3 foo/bar | python3 -c 'import sys,json; print(json.load(sys.stdin)["error"])'

section "cleanup: restore air"
call set_block '{"x":0,"y":0,"z":0,"block":"air"}' >/dev/null
call set_block '{"x":0,"y":1,"z":0,"block":"air"}' >/dev/null
call set_block '{"x":5,"y":0,"z":0,"block":"air"}' >/dev/null
echo done

section "fill / replace assertions"
python3 "$(dirname "$0")/smoke_fill.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

section "shapes / generate / edit settings assertions"
python3 "$(dirname "$0")/smoke_shapes.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

section "undo / redo / history assertions"
python3 "$(dirname "$0")/smoke_undo.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

section "auto orientation assertions"
python3 "$(dirname "$0")/smoke_orient.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

section "render assertions"
python3 "$(dirname "$0")/smoke_render.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

section "set_blocks / run_script assertions"
python3 "$(dirname "$0")/smoke_script.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

section "per-client origin and history assertions"
python3 "$(dirname "$0")/smoke_sessions.py" "$BASE" "${WORLD_DIR:-run-test/world}" || FAILED_SUITES=$((FAILED_SUITES+1))

section "copy / paste / stack / move / schematic assertions"
python3 "$(dirname "$0")/smoke_clipboard.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

section "properties / block entity / sign / container assertions"
python3 "$(dirname "$0")/smoke_entities.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

section "screenshot channel assertions (fake client)"
python3 "$(dirname "$0")/smoke_screenshot.py" "$BASE" || FAILED_SUITES=$((FAILED_SUITES+1))

if [ "$FAILED_SUITES" -ne 0 ]; then echo "$FAILED_SUITES suite(s) failed"; exit 1; fi
echo "all suites passed"
