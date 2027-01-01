#!/usr/bin/env bash
# AAB（Google Play へ出す形）の中身を、APK 用の検査（check_release_apk.sh、check_no_permissions.sh）で
# 調べられるように、base モジュールのマニフェスト、リソースの表、コード、ネイティブのライブラリを、
# APK と同じ並びの zip に詰め直す。AAB のマニフェストは protobuf 形式で、aapt2 は AAB をそのままでは読めないが、
# APK と同じ並びにすれば、protobuf 形式の APK として読める。bundletool は使わない。
# 詰め直したものは検査用で、端末には入れられない。assets は入れない（大きいので。一覧は AAB から直接見られる）。
# 使い方: scripts/aab_base_as_apk.sh AAB 出力先
set -euo pipefail
[[ $# -eq 2 ]] || { echo "使い方: $0 AAB 出力先" >&2; exit 2; }
aab=$(realpath "$1")
out=$(realpath -m "$2")

# モジュールは base だけ。ほかのモジュール（後から配る機能）があると、この検査の外にコードや権限が入る。
# 署名（META-INF）もない。署名を足すときは、ここを変える。
files=$(unzip -Z1 "$aab")
extra=$(grep -Ev '^(base/|BUNDLE-METADATA/|BundleConfig\.pb$)' <<<"$files" || true)
[[ -z "$extra" ]] || { echo "AAB に、想定していないものがある: $extra" >&2; exit 1; }

dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
unzip -q "$aab" base/manifest/AndroidManifest.xml base/resources.pb 'base/dex/*' 'base/lib/*' -d "$dir"
cd "$dir/base"
mv manifest/AndroidManifest.xml dex/* .
rmdir manifest dex
rm -f "$out"
zip -q -r -0 "$out" .
