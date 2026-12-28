#!/usr/bin/env bash
# 本家 Mozc から libmozc.so と辞書データを作り、app に置く。bazelisk と Python 3.12 以上が必要。
set -euo pipefail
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

bazelisk build package --config oss_android --config release_build
# 辞書はホスト側の道具で作るため、Android 向けとは別に実行する。
bazelisk build //data_manager/oss:mozc.data --config "$HOST" --config release_build

mkdir -p "$ROOT/app/src/main/jniLibs/arm64-v8a" "$ROOT/app/src/main/assets"
unzip -o -j bazel-bin/android/jni/native_libs.zip '*arm64-v8a/libmozc.so' -d "$ROOT/app/src/main/jniLibs/arm64-v8a"
install -m 644 bazel-bin/data_manager/oss/mozc.data "$ROOT/app/src/main/assets/mozc.data"
echo "完了"
