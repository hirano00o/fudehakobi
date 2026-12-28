#!/usr/bin/env bash
# APK が、渡したキーストアの鍵で署名されていることを確かめる。
# 使い方: HITOIKI_DEBUG_KEYSTORE_PASSWORD=... scripts/check_apk_signature.sh APK キーストア
#   ANDROID_HOME が必要。証明書の指紋（SHA-256）を出力する。指紋は秘密ではない。
set -euo pipefail

apk=$1
keystore=$2
: "${ANDROID_HOME:?ANDROID_HOME を設定する}"
: "${HITOIKI_DEBUG_KEYSTORE_PASSWORD:?HITOIKI_DEBUG_KEYSTORE_PASSWORD を設定する}"

# 16 進の指紋を、区切りなしの小文字にそろえる。
normalize() { tr -d ':' | tr '[:upper:]' '[:lower:]'; }

expected=$(keytool -list -keystore "$keystore" -storepass:env HITOIKI_DEBUG_KEYSTORE_PASSWORD -alias hitoiki-debug |
  sed -n 's/.*(SHA-256): *//p' | normalize) || true
[[ -n "$expected" ]] || { echo "キーストアから hitoiki-debug の証明書を読めない（中身、パスワード、別名のどれかが違う）" >&2; exit 1; }

apksigner=$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -n 1)
[[ -n "$apksigner" ]] || { echo "apksigner がない" >&2; exit 1; }
actual=$("$apksigner" verify --print-certs "$apk" | sed -n 's/^Signer #1 certificate SHA-256 digest: *//p' | normalize)

if [[ "$actual" != "$expected" ]]; then
  echo "APK の署名がキーストアの鍵と違う（APK: ${actual:-なし}、キーストア: $expected）" >&2
  exit 1
fi
echo "署名の証明書（SHA-256）: $actual"
