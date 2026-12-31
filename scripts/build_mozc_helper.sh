#!/usr/bin/env bash
# 固定した版の Mozc から、テスト用の mozc_emacs_helper と mozc_server（Linux 用）を作り、build/mozc-host に置く。
# MozcIntegrationTest を、アプリに入れるのと同じ版の Mozc で動かすために使う。bazelisk と Python 3.12 以上が必要。
# 引数は取らない。CI のキャッシュのキーをこのファイルのハッシュにしているので、出力を変える指定はここに書く。
# BAZEL_DISK_CACHE を設定すると、Bazel のディスクキャッシュをそこに置く（出力は変わらない）。
set -euo pipefail
[[ $# -eq 0 ]] || { echo "引数は取らない" >&2; exit 2; }
cd "$(dirname "$0")/.."
ROOT=$PWD
[[ "$(uname -s)" == Linux ]] || { echo "Linux でだけ使える" >&2; exit 1; }
command -v bazelisk >/dev/null || { echo "bazelisk がない" >&2; exit 1; }
[[ -d third_party/mozc/src ]] || { echo "先に scripts/fetch_deps.sh を実行する" >&2; exit 1; }
cd third_party/mozc/src

python3 build_tools/update_deps.py --noqt
# アプリの辞書と同じ語で確かめられるように、追加の語を辞書データへ足す（mozc_server は辞書を内蔵する）。
python3 "$ROOT/scripts/add_dictionary_words.py"
# アプリの辞書と同じ顔文字で確かめられるように、自作の顔文字を足す（mozc_server は辞書を内蔵する）。
python3 "$ROOT/scripts/add_emoticons.py"

targets=(//unix/emacs:mozc_emacs_helper //server:mozc_server)
flags=(--config oss_linux --config release_build)
[[ -z "${BAZEL_DISK_CACHE:-}" ]] || flags+=(--disk_cache="$BAZEL_DISK_CACHE")
bazelisk build "${targets[@]}" "${flags[@]}"

mkdir -p "$ROOT/build/mozc-host"
for target in "${targets[@]}"; do
  file=$(bazelisk cquery "$target" "${flags[@]}" --output=files)
  [[ -f "$file" ]] || { echo "$target の場所を特定できない: $file" >&2; exit 1; }
  install -m 755 "$file" "$ROOT/build/mozc-host/"
done
echo "完了"
