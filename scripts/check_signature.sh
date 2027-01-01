#!/usr/bin/env bash
# APK か AAB が、固定の鍵（シークレットに置いたキーストアの別名 fudehakobi）で署名されていることを確かめる。
# 使い方: scripts/check_signature.sh APK か AAB
#   APK では ANDROID_HOME が、AAB では JDK（jarsigner、keytool）が必要。証明書の指紋（SHA-256）は秘密ではない。
#   AAB の署名は、Google Play へ上げるときのもの（アップロードの鍵）。端末に届く APK には、Google が別の鍵で署名する。
set -euo pipefail
[[ $# -eq 1 ]] || { echo "使い方: $0 APK か AAB" >&2; exit 2; }

# 鍵を作り直してシークレットを入れ替えたら、ここも変える。
# 変えると、前の鍵の APK の上には入れられなくなる。
expected=b5f2ff76e10e2237e6f3a0a05a506269943d2cd82f76befa2eaff783701fa38b

file=$1
if [[ "$file" == *.aab ]]; then
  # AAB は jar と同じ方式で署名する。署名が中身と合っていて、署名のないファイルが混ざっていないこと。
  certs=$(jarsigner -verify "$file")
  if ! grep -q '^jar verified\.' <<<"$certs" || grep -qi 'unsigned entries' <<<"$certs"; then
    echo "AAB の署名を確かめられない。jarsigner の出力:" >&2
    echo "$certs" >&2
    exit 1
  fi
  certs=$(keytool -printcert -jarfile "$file")
  actual=$(sed -n 's/^[[:space:]]*SHA256: *//p' <<<"$certs" | tr -d ':' | tr 'A-F' 'a-f' | sort -u)
else
  : "${ANDROID_HOME:?ANDROID_HOME を設定する}"
  apksigner=$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -n 1)
  [[ -n "$apksigner" ]] || { echo "apksigner がない" >&2; exit 1; }
  # 署名者の行の書き方は apksigner の版や署名の方式で変わるので、証明書の指紋の行をすべて拾う。
  certs=$("$apksigner" verify --print-certs "$file")
  actual=$(sed -n 's/.*certificate SHA-256 digest: *//p' <<<"$certs" | sort -u)
fi

# 署名者が複数いる場合や鍵が違う場合は、期待する指紋 1 つと一致しない。
if [[ "$actual" != "$expected" ]]; then
  echo "$file の署名が固定の鍵と違う（期待: $expected）。署名を調べた出力:" >&2
  echo "$certs" >&2
  exit 1
fi
# 成功したときも出力を見せる。書式が変わったことに気づけるようにする。
echo "$certs"
echo "署名の証明書（SHA-256）: $actual"
