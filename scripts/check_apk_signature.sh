#!/usr/bin/env bash
# APK が、固定の鍵（シークレットに置いたキーストアの別名 hitoiki-debug）で署名されていることを確かめる。
# 使い方: scripts/check_apk_signature.sh APK
#   ANDROID_HOME が必要。証明書の指紋（SHA-256）は秘密ではない。
set -euo pipefail

# 鍵を作り直してシークレットを入れ替えたら、ここも変える。
# 変えると、前の鍵の APK の上には入れられなくなる。
expected=989b245958933d1e22d94ce90bc3ae3252e8226f8e712d72a2409fec8796b686

apk=$1
: "${ANDROID_HOME:?ANDROID_HOME を設定する}"
apksigner=$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -n 1)
[[ -n "$apksigner" ]] || { echo "apksigner がない" >&2; exit 1; }

# 署名者の行の書き方は apksigner の版や署名の方式で変わるので、証明書の指紋の行をすべて拾う。
# 署名者が複数いる場合や鍵が違う場合は、期待する指紋 1 つと一致しない。
certs=$("$apksigner" verify --print-certs "$apk")
actual=$(sed -n 's/.*certificate SHA-256 digest: *//p' <<<"$certs" | sort -u)

if [[ "$actual" != "$expected" ]]; then
  echo "APK の署名が固定の鍵と違う（期待: $expected）。apksigner の出力:" >&2
  echo "$certs" >&2
  exit 1
fi
# 成功したときも出力を見せる。書式が変わったことに気づけるようにする。
echo "$certs"
echo "署名の証明書（SHA-256）: $actual"
