#!/usr/bin/env bash
# release の APK が、配れる形になっていることを確かめる。AAB は、scripts/aab_base_as_apk.sh で詰め直したものを渡す。
#   - デバッグ可能でない。デバッグ可能な APK は、PC につなぐとアプリの領域（学習内容、登録した語）を読み出せる
#   - コードの縮小（R8）の後も、ネイティブのライブラリと protobuf が名前で探すものが残っている
#     （app/proguard-rules.pro の指定が効いている）。足りないと、実機で動かして初めて失敗する
# 使い方: scripts/check_release_apk.sh APK
#   ANDROID_HOME と third_party/mozc（scripts/fetch_deps.sh）が必要。
set -euo pipefail

apk=$(realpath "$1")
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?ANDROID_HOME を設定する}"
aapt2=$(find "$ANDROID_HOME/build-tools" -name aapt2 | sort -V | tail -n 1)
dexdump=$(find "$ANDROID_HOME/build-tools" -name dexdump | sort -V | tail -n 1)
[[ -n "$aapt2" && -n "$dexdump" ]] || { echo "aapt2 か dexdump がない" >&2; exit 1; }

# 書式が変わって見落とすことがないように、マニフェストの属性そのものを見る。
# debuggable（0x0101000f）は、release では書かれない。
# protobuf 形式（AAB を詰め直したもの）では、値の後に元の文字列（Raw）が付く。
manifest=$("$aapt2" dump xmltree --file AndroidManifest.xml "$apk")
grep -q 'E: application' <<<"$manifest" || { echo "マニフェストを読めない" >&2; exit 1; }
if grep 'debuggable(0x0101000f)' <<<"$manifest" | grep -vE '=false( \(Raw: "false"\))?$'; then
  echo "APK がデバッグ可能" >&2
  exit 1
fi
echo "デバッグ可能でない"

# ネイティブの側が名前で探すメソッドを、ネイティブのソースから拾う。「クラス メソッド」の形にする。
# libmozc.so は、initialize を関数名で探し、残りを表（RegisterNatives）でまとめて登録する。
mapfile -t mozc_methods < <(sed -n 's/^ *{"\([A-Za-z]*\)", "(.*/\1/p' third_party/mozc/src/android/jni/mozcjni.cc)
# libfudehakobi_ai.so は、パッケージ名とクラス名を含む関数名で探す。
mapfile -t ai_methods < <(grep -o 'Java_dev_hirano00o_fudehakobi_ai_NativeCorrector_[A-Za-z]*' native/ai/jni.cc | sed 's/.*_//')
[[ ${#mozc_methods[@]} -gt 0 && ${#ai_methods[@]} -gt 0 ]] || { echo "ネイティブのソースからメソッド名を拾えない" >&2; exit 1; }
wanted=$(
  printf 'Lcom/google/android/apps/inputmethod/libs/mozc/session/MozcJni; %s\n' initialize "${mozc_methods[@]}"
  printf 'Ldev/hirano00o/fudehakobi/ai/NativeCorrector; %s\n' "${ai_methods[@]}"
)

dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
unzip -q "$apk" 'classes*.dex' -d "$dir"
dump=$("$dexdump" "$dir"/classes*.dex)
natives=$(awk -F"'" '
  /Class descriptor/ { class = $2 }
  /^ +name +:/ { name = $2 }
  /^ +access +:.*NATIVE/ { print class, name }' <<<"$dump")
missing=$(grep -Fxv -f <(printf '%s\n' "$natives") <<<"$wanted" || true)
if [[ -n "$missing" ]]; then
  echo "縮小で、ネイティブの側が探すメソッドが消えたか、名前が変わった:" >&2
  echo "$missing" >&2
  exit 1
fi

# protobuf の lite 版は、フィールドを名前で探す。Mozc とやり取りする命令の、入力と出力のフィールドで確かめる。
command=$(awk -F"'" -v class='Lorg/mozc/android/inputmethod/japanese/protobuf/ProtoCommands$Command;' '
  /Class descriptor/ { inside = ($2 == class) }
  inside && /^ +name +:/ { print $2 }' <<<"$dump")
for field in input_ output_; do
  grep -Fxq "$field" <<<"$command" || { echo "縮小で、protobuf の Command の $field が消えたか、名前が変わった" >&2; exit 1; }
done
echo "縮小の後も、ネイティブの側が探すメソッド $(wc -l <<<"$wanted") 個と、protobuf のフィールドが残っている"
