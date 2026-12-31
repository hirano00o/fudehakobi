#!/usr/bin/env bash
# USB で接続した端末で、AI 補正の速度を測る。ANDROID_NDK_HOME が必要。
# 使い方: scripts/bench_on_device.sh [モデル.gguf]
set -euo pipefail
cd "$(dirname "$0")/.."
MODEL=${1:-app/src/main/assets/nagamochi-v1-stage2-Q5_K_M.gguf}
: "${ANDROID_NDK_HOME:?ANDROID_NDK_HOME を設定する}"

cmake -S native/ai -B build/ai-android -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-30 -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release
cmake --build build/ai-android --target ai_bench

DIR=/data/local/tmp/fudehakobi
adb shell mkdir -p "$DIR"
adb push build/ai-android/ai_bench "$MODEL" "$DIR/"
for threads in 1 2 3 4 6; do
  echo "== threads=$threads"
  adb shell "cd $DIR && ./ai_bench $(basename "$MODEL") $threads 10 </dev/null 2>/dev/null" ||
    echo "（変換できなかった回がある）"
done
