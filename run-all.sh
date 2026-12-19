#!/usr/bin/env bash
# Starts the policy stub and the API, then tells you how to start the web view.
# Ctrl-C stops both background processes.
set -euo pipefail
cd "$(dirname "$0")"

command -v java >/dev/null || { echo "Java 21+ is required"; exit 1; }
command -v mvn  >/dev/null || { echo "Maven 3.9+ is required"; exit 1; }

echo "Starting the contact-policy stub on :8080"
python3 policy_stub/server.py --data ./data --port 8080 &
POLICY_PID=$!
trap 'kill $POLICY_PID 2>/dev/null || true' EXIT

sleep 1
curl -sf localhost:8080/health >/dev/null \
  && echo "  policy stub is up" \
  || { echo "  policy stub failed to start"; exit 1; }

echo "Starting the API on :8081 (loads ~250k rows, give it a few seconds)"
echo
echo "  When it is up:   cd web && npm install && npm run dev"
echo "  Then open:       http://localhost:3000"
echo
mvn spring-boot:run
