#!/usr/bin/env bash
# 本家 Mozc から libmozc.so と辞書データを作り、app に置く。bazelisk と Python 3.12 以上が必要。
# 引数は取らない。CI のキャッシュのキーをこのファイルのハッシュにしているので、出力を変える指定はここに書く。
# BAZEL_DISK_CACHE を設定すると、Bazel のディスクキャッシュをそこに置く（出力は変わらない）。
set -euo pipefail
[[ $# -eq 0 ]] || { echo "引数は取らない" >&2; exit 2; }
cd "$(dirname "$0")/.."
ROOT=$PWD
command -v bazelisk >/dev/null || { echo "bazelisk がない" >&2; exit 1; }
[[ -d third_party/mozc/src ]] || { echo "先に scripts/fetch_deps.sh を実行する" >&2; exit 1; }
cd third_party/mozc/src

case "$(uname -s)" in
  Darwin) HOST=oss_macos ;;
  Linux) HOST=oss_linux ;;
  *) echo "未対応の OS" >&2; exit 1 ;;
esac

# Mozc が指定する版の Android NDK（約 1 GB）もここで取得される。
python3 build_tools/update_deps.py --noqt
# 追加の語（固有名詞、新語、人名、地名）を、作る前に辞書データへ足す。Mozc のコードは変えない。
python3 "$ROOT/scripts/add_dictionary_words.py"
# 自作の顔文字の一覧を、作る前に Mozc の顔文字データへ足す。Mozc のコードは変えない。
python3 "$ROOT/scripts/add_emoticons.py"
# 辞書にある英字の表記（GitHub など）を一覧にして、アプリに置く。足した語も含めるので、足した後に作る。
python3 "$ROOT/scripts/make_english_words.py"

# アプリは arm64-v8a だけを対象にするので、ほかの ABI（package に含まれる）は作らない。
common=(--config release_build)
[[ -z "${BAZEL_DISK_CACHE:-}" ]] || common+=(--disk_cache="$BAZEL_DISK_CACHE")
android=(//android/jni:mozc.arm64 --config oss_android "${common[@]}")
bazelisk build "${android[@]}"
lib=$(bazelisk cquery "${android[@]}" --output=files)
[[ -f "$lib" ]] || { echo "libmozc.so の場所を特定できない: $lib" >&2; exit 1; }
# 辞書はホスト側の道具で作るため、Android 向けとは別に実行する。
bazelisk build //data_manager/oss:mozc.data --config "$HOST" "${common[@]}"

mkdir -p "$ROOT/app/src/main/jniLibs/arm64-v8a" "$ROOT/app/src/main/assets"
install -m 644 "$lib" "$ROOT/app/src/main/jniLibs/arm64-v8a/libmozc.so"
install -m 644 bazel-bin/data_manager/oss/mozc.data "$ROOT/app/src/main/assets/mozc.data"
echo "完了"
