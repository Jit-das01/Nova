#!/bin/zsh
# Share Nova privately with your own phones through Tailscale, and copy the link.
cd "$(dirname "$0")"
TS=/Applications/Tailscale.app/Contents/MacOS/Tailscale
[ -x "$TS" ] || { echo "Install Tailscale first: https://tailscale.com/download"; exit 1; }
[ -f config.json ] && grep -q '"key"' config.json || { echo "Start Nova once first."; exit 1; }
"$TS" serve --bg 8000 || exit 1
NAME=$("$TS" status --json | python3 -c 'import json,sys; print(json.load(sys.stdin)["Self"]["DNSName"].rstrip("."))')
KEY=$(python3 -c 'import json; print(json.load(open("config.json"))["key"])')
LINK="https://$NAME/remote.html#key=$KEY"
printf '%s' "$LINK" | pbcopy
echo "\nOpen this on your phones (copied, keep it private):\n$LINK"
echo "\niPhone Shortcut URL: https://$NAME/api/command\nX-Nova-Key: $KEY"
