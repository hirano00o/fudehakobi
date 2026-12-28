#!/usr/bin/env bash
# gradle-wrapper.jar が、gradle-wrapper.properties が指す版の Gradle の公式のものと同じであることを確かめる。
# 通信が必要。版を上げるときは `./gradlew wrapper --gradle-version <版>` で jar も作り直す。
set -euo pipefail
cd "$(dirname "$0")/.."

sha256() { if command -v sha256sum >/dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -d' ' -f1; }

version=$(sed -n 's|^distributionUrl=.*/gradle-\(.*\)-bin\.zip$|\1|p' gradle/wrapper/gradle-wrapper.properties)
[[ -n "$version" ]] || { echo "Gradle の版を読み取れない" >&2; exit 1; }
expected=$(curl -fsSL --retry 3 "https://services.gradle.org/distributions/gradle-${version}-wrapper.jar.sha256")
actual=$(sha256 gradle/wrapper/gradle-wrapper.jar)
if [[ "$actual" != "$expected" ]]; then
  echo "gradle-wrapper.jar が Gradle ${version} の公式のものと一致しない（期待 ${expected}、実際 ${actual}）" >&2
  exit 1
fi
echo "gradle-wrapper.jar は Gradle ${version} のものと一致"
