#!/usr/bin/env bash
# End-to-end smoke test against a running VoxelMCP endpoint.
# Usage: scripts/smoke.sh [http://127.0.0.1:8642]
set -euo pipefail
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

section "set_block stone at 0 100 0"
call set_block '{"x":0,"y":100,"z":0,"block":"stone"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "get_block 0 100 0 -> expect stone"
call get_block '{"x":0,"y":100,"z":0}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "set_block with block state, then read back"
call set_block '{"x":1,"y":100,"z":0,"block":"oak_stairs[facing=north,half=top]"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: misspelled block -> expect did-you-mean"
call set_block '{"x":0,"y":100,"z":0,"block":"oak_wood_planks"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: bad property -> expect property list"
call set_block '{"x":0,"y":100,"z":0,"block":"oak_stairs[facing=up]"}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: missing argument"
call get_block '{"x":0,"y":100}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: out of bounds"
call get_block '{"x":0,"y":900,"z":0}' | python3 -c 'import sys,json; r=json.load(sys.stdin)["result"]; print("isError=%s:"%r["isError"], r["content"][0]["text"])'

section "error: unknown tool -> JSON-RPC error"
call nope '{}' | python3 -c 'import sys,json; print(json.load(sys.stdin)["error"])'

section "error: unknown method"
rpc 3 foo/bar | python3 -c 'import sys,json; print(json.load(sys.stdin)["error"])'

section "cleanup: restore air"
call set_block '{"x":0,"y":100,"z":0,"block":"air"}' >/dev/null
call set_block '{"x":1,"y":100,"z":0,"block":"air"}' >/dev/null
echo done
