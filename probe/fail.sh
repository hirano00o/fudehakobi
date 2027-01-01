#!/usr/bin/env bash
set -euo pipefail
mkdir -p "$BAZEL_DISK_CACHE"
echo part > "$BAZEL_DISK_CACHE/marker"
echo "probe: failing"
exit 1
