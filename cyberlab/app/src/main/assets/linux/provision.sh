#!/bin/bash
# CyberLab — one-shot provisioning of the defensive tool set.
# Run from the app: ACTIONS › "Install tooling". Requires network.
set -euo pipefail

export DEBIAN_FRONTEND=noninteractive
export APT_LISTCHANGES_FRONTEND=none

echo "› apt-get update"
apt-get update

echo "› installing nmap, iproute2, procps, python3, ca-certificates, less"
apt-get install -y --no-install-recommends \
  ca-certificates \
  nmap \
  iproute2 \
  procps \
  python3 \
  less \
  curl

echo "› cleaning apt caches"
apt-get clean
rm -rf /var/lib/apt/lists/*

echo
echo "✓ provisioning complete"
nmap --version | head -n 2
