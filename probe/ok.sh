#!/usr/bin/env bash
set -euo pipefail
mkdir -p "$BAZEL_DISK_CACHE"
echo ok > "$BAZEL_DISK_CACHE/marker"
echo "probe: built"
