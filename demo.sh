#!/usr/bin/env bash
# Sends a sample courier route to a running instance and prints the results.
# Usage: ./demo.sh [base-url]   (default: http://localhost:8080)
set -euo pipefail

BASE_URL="${1:-http://localhost:8080}"
COURIER="demo-courier-$(date +%s)"

post() {
  curl -s -X POST "$BASE_URL/api/couriers/locations" \
       -H "Content-Type: application/json" \
       -d "{\"time\": \"$1\", \"courierId\": \"$COURIER\", \"lat\": $2, \"lng\": 29.1244229}"
  echo
}

echo "== Sending locations for $COURIER around Ataşehir MMM Migros =="
post "2026-01-01T10:00:00Z" 40.9943307   # outside (~220 m)
post "2026-01-01T10:00:10Z" 40.9927807   # inside  -> entrance #1
post "2026-01-01T10:00:20Z" 40.9943307   # outside
post "2026-01-01T10:00:40Z" 40.9927807   # inside within 1 min -> not counted
post "2026-01-01T10:01:00Z" 40.9943307   # outside
post "2026-01-01T10:01:40Z" 40.9927807   # inside after 1 min -> entrance #2

echo
echo "== Store entrances (expect 2) =="
curl -s "$BASE_URL/api/couriers/$COURIER/store-entrances"
echo
echo
echo "== Total travel distance (expect ~862 m) =="
curl -s "$BASE_URL/api/couriers/$COURIER/total-distance"
echo
