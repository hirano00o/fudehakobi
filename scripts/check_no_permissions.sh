#!/usr/bin/env bash
# 権限を 1 つも宣言していないことを確かめる。
# 使い方: scripts/check_no_permissions.sh [APK]
#   APK を渡すと、依存ライブラリが足した権限も含めて調べる（ANDROID_HOME が必要）。
#   CI が調べるのは debug の APK だけ。
set -euo pipefail
cd "$(dirname "$0")/.."

# 依存物が足した権限を取り除く指定（tools:node="remove" を同じ行に書いたもの）だけは通す。
if grep -n '<uses-permission' app/src/main/AndroidManifest.xml | grep -v 'tools:node="remove"'; then
  echo "AndroidManifest.xml に uses-permission がある" >&2
  exit 1
fi

if [[ $# -ge 1 ]]; then
  : "${ANDROID_HOME:?ANDROID_HOME を設定する}"
  aapt2=$(find "$ANDROID_HOME/build-tools" -name aapt2 | sort -V | tail -n 1)
  [[ -n "$aapt2" ]] || { echo "aapt2 がない" >&2; exit 1; }
  permissions=$("$aapt2" dump permissions "$1")
  if grep 'permission' <<<"$permissions"; then
    echo "APK が権限を宣言している" >&2
    exit 1
  fi
fi
echo "権限なし"
