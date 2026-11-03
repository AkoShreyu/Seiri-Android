#!/bin/bash
# Stop gate: run unit tests + lint when source changed; block finishing until they pass.
cd "$GROK_WORKSPACE_ROOT" 2>/dev/null || exit 0
input=$(cat)
read -r sid reason <<<"$(printf '%s' "$input" | python3 -c 'import json,sys;d=json.load(sys.stdin);print(d.get("sessionId","-"),d.get("reason","end_turn"))' 2>/dev/null)"
[ "$reason" = "end_turn" ] || exit 0
paths="app core feature baselineprofile"
base=$(cat ".git/grok-hooks/$sid" 2>/dev/null)
changed=$( { git status --porcelain -- $paths; [ -n "$base" ] && git diff --name-only "$base" HEAD -- $paths; } 2>/dev/null )
[ -n "$changed" ] || exit 0
source ~/.android-env
log=$(mktemp)
if ./gradlew -q testDebugUnitTest lint >"$log" 2>&1; then rm -f "$log"; exit 0; fi
tail -c 6000 "$log" | python3 -c 'import json,sys;print(json.dumps({"decision":"block","reason":"Stop gate: ./gradlew testDebugUnitTest lint failed after source changes. Fix the real failure (no suppressions), re-run, then finish.\n\n"+sys.stdin.read()}))'
rm -f "$log"
