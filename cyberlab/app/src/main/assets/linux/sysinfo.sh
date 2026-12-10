#!/bin/sh
# CyberLab — Linux health snapshot (read-only).
set -u

echo "── kernel ─────────────────────────────"
uname -srm
echo
echo "── uptime ─────────────────────────────"
if [ -r /proc/uptime ]; then
  awk '{ printf "up %.0f min\n", $1/60 }' /proc/uptime
fi
echo
echo "── identity ───────────────────────────"
id 2>/dev/null || echo "id unavailable"
echo
echo "── disk ───────────────────────────────"
df -h / /exchange 2>/dev/null
echo
echo "── memory ─────────────────────────────"
if command -v free >/dev/null 2>&1; then
  free -m
else
  head -n 4 /proc/meminfo 2>/dev/null
fi
echo
echo "── load ───────────────────────────────"
cat /proc/loadavg 2>/dev/null
