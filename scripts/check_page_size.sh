#!/usr/bin/env bash
# APK や AAB の中のネイティブのライブラリが、16 KB のページサイズの端末で読み込める形であることを確かめる。
#   - ELF の LOAD セグメントの並び（Align）が 16 KB（0x4000）以上
#   - APK では、圧縮せずに入れたライブラリが、zip の中で 16 KB の境界に置かれている（ANDROID_HOME が必要）。
#     AAB から端末向けの APK を作るのは Google Play なので、AAB では ELF だけを見る
# 使い方: scripts/check_page_size.sh APK か AAB...
set -euo pipefail
[[ $# -ge 1 ]] || { echo "使い方: $0 APK か AAB..." >&2; exit 2; }
readelf=$(command -v llvm-readelf || command -v readelf) || { echo "readelf がない" >&2; exit 1; }

dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
n=0
for archive; do
  n=$((n + 1))
  # AAB では、ライブラリは base/lib/ にある。
  mapfile -t libs < <(unzip -Z1 "$archive" | grep -E '^(base/)?lib/[^/]+/[^/]+\.so$' || true)
  [[ ${#libs[@]} -gt 0 ]] || { echo "$archive にネイティブのライブラリがない" >&2; exit 1; }
  unzip -q "$archive" "${libs[@]}" -d "$dir/$n"
  for lib in "${libs[@]}"; do
    mapfile -t aligns < <("$readelf" -lW "$dir/$n/$lib" | awk '$1 == "LOAD" { print $NF }')
    [[ ${#aligns[@]} -gt 0 ]] || { echo "$archive の $lib の LOAD セグメントを読めない" >&2; exit 1; }
    echo "$archive の $lib: LOAD の Align ${aligns[*]}"
    for align in "${aligns[@]}"; do
      if ! [[ "$align" =~ ^0x[0-9a-f]+$ ]] || ((align < 0x4000)); then
        echo "$archive の $lib の LOAD セグメントの並びが 16 KB より小さい: $align" >&2
        exit 1
      fi
    done
  done
  if [[ "$archive" == *.apk ]]; then
    : "${ANDROID_HOME:?ANDROID_HOME を設定する}"
    zipalign=$(find "$ANDROID_HOME/build-tools" -name zipalign | sort -V | tail -n 1)
    [[ -n "$zipalign" ]] || { echo "zipalign がない" >&2; exit 1; }
    # -P 16 は、圧縮していない .so が 16 KB の境界にあることを確かめる。ほかのファイルは 4 バイトの境界。
    "$zipalign" -c -P 16 4 "$archive" || { echo "$archive の中のライブラリが、16 KB の境界に置かれていない" >&2; exit 1; }
    echo "$archive: zip の中の置き方も 16 KB の境界"
  fi
done
