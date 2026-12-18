#!/bin/sh
set -eu
base=http://127.0.0.1:8114/api
cookie=$(mktemp)
trap 'rm -f "$cookie"' EXIT
for tenant in acacia bamboo cedar; do
  curl -fsS -c "$cookie" -H 'Content-Type: application/json' -d "{\"company\":\"$tenant\",\"id\":31}" "$base/session" >/dev/null
  curl -fsS -b "$cookie" "$base/example" | grep -qi "$tenant"
  curl -fsS -b "$cookie" "$base/routes" >/dev/null
  curl -fsS -b "$cookie" "$base/departments" >/dev/null
  curl -fsS -b "$cookie" "$base/agents" >/dev/null
  echo "Verified $tenant"
done
curl -fsS http://127.0.0.1:8114/actuator/health | grep -q UP && echo "Health UP"
