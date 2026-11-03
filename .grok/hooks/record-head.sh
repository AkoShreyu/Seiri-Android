#!/bin/sh
# SessionStart: remember HEAD so the Stop gate can see commits made this session.
cd "$GROK_WORKSPACE_ROOT" 2>/dev/null || exit 0
sid=$(python3 -c 'import json,sys;print(json.load(sys.stdin).get("sessionId",""))' 2>/dev/null)
[ -n "$sid" ] || exit 0
mkdir -p .git/grok-hooks && git rev-parse HEAD > ".git/grok-hooks/$sid" 2>/dev/null
exit 0
