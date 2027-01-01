#!/usr/bin/env bash
# 権限を 1 つも宣言していないことを確かめる。
# 使い方: scripts/check_no_permissions.sh [APK]
#   APK を渡すと、依存ライブラリが足した権限も含めて調べる（ANDROID_HOME が必要）。
#   AAB は、scripts/aab_base_as_apk.sh で詰め直したものを渡す。
set -euo pipefail
cd "$(dirname "$0")/.."

# 依存物が足した権限を取り除く指定は、この 1 行だけを通す。
# shellcheck disable=SC2016  # ${applicationId} は Gradle が置き換える文字列で、ここでは展開しない
allowed='    <uses-permission android:name="${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" tools:node="remove" />'
if grep '<uses-permission' app/src/main/AndroidManifest.xml | grep -vxF "$allowed"; then
  echo "AndroidManifest.xml に uses-permission がある" >&2
  exit 1
fi

if [[ $# -ge 1 ]]; then
  : "${ANDROID_HOME:?ANDROID_HOME を設定する}"
  aapt2=$(find "$ANDROID_HOME/build-tools" -name aapt2 | sort -V | tail -n 1)
  [[ -n "$aapt2" ]] || { echo "aapt2 がない" >&2; exit 1; }
  permissions=$("$aapt2" dump permissions "$1")
  # マニフェストを読めずに何も出なかったときに、「権限なし」としない。
  grep -q '^package: ' <<<"$permissions" || { echo "APK のマニフェストを読めない" >&2; exit 1; }
  if grep 'permission' <<<"$permissions"; then
    echo "APK が権限を宣言している" >&2
    exit 1
  fi
  # 依存物の emoji2 は、起動時に Google Play 開発者サービスから絵文字のフォントを取り込む処理を持つ。
  # 入っていないこと（入るなら AndroidManifest.xml で止めてあること）を確かめる。
  manifest=$("$aapt2" dump xmltree --file AndroidManifest.xml "$1")
  grep -q 'E: application' <<<"$manifest" || { echo "APK のマニフェストを読めない" >&2; exit 1; }
  grep -E 'E: (provider|receiver|service|activity)|name\(0x01010003\)="androidx' <<<"$manifest" || true
  if grep 'EmojiCompatInitializer' <<<"$manifest"; then
    echo "APK が、絵文字のフォントを取り込む処理を含んでいる" >&2
    exit 1
  fi
fi
echo "権限なし"
