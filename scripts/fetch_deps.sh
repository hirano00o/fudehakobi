#!/usr/bin/env bash
# Mozc・llama.cpp・nagamochi・辞書に足す語を、固定した版で取得する。何度実行してもよい。
set -euo pipefail
cd "$(dirname "$0")/.."

MOZC_COMMIT=83e3c2bc7dd937cdfaeefc12dffce68a1e4a58bb
LLAMA_COMMIT=fb64e154a6a6a0615c3520a5c24559a80794fd2d
MODEL_REVISION=f8c94fb3efe4915b21dddf8bdeafd3a27682d8d4
MODEL_SHA256=bac5d6a0e9dd3a110c51b242eb9239f278e1bf8a5747a8611de8b0af9743c05c
MODEL_URL="https://huggingface.co/Miwa-Keita/nagamochi-v1-stage2-gguf/resolve/${MODEL_REVISION}/model-Q5_K_M.gguf"
MODEL=app/src/main/assets/nagamochi-v1-stage2-Q5_K_M.gguf
# 辞書に足す語（Mozc UT 辞書）。「名前 コミット SHA-256」。scripts/add_dictionary_words.py が使う。
UT_DICTIONARIES=(
  "sudachidict 13129ddebe1cb8eabb63feccbe157adec4e1de01 1b9555338cc36606a5f497a2f57a0f9b948fa02d8c13d18ee9cfb5c99fb9d86e"
  "personal-names c2e80bb45d14fb546dc46c8b414662c1eeb73bf5 fde7081b6ba021d6b3dffcd3f81f82a9cc6811fe62fa18738e9de02f21ee69cc"
  "place-names e2383cdb232f5624db02be8f445f4f63f95ecc43 229e21c29c9ce5ccffd61183f97700f2625ffc65685d1fc6cdc3bb86b313728e"
)

fetch_git() { # url commit dir
  if [[ "$(git -C "$3" rev-parse HEAD 2>/dev/null || true)" == "$2" && -d "$3/.git" ]]; then return; fi
  echo "==> $3 ($2)"
  mkdir -p "$3"
  [[ -d "$3/.git" ]] || git -C "$3" init -q
  git -C "$3" fetch -q --depth 1 "$1" "$2"
  git -C "$3" checkout -q --detach FETCH_HEAD
}

sha256() { if command -v sha256sum >/dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -d' ' -f1; }

fetch_file() { # url sha256 file
  if [[ -f "$3" && "$(sha256 "$3")" == "$2" ]]; then return; fi
  echo "==> $3"
  mkdir -p "$(dirname "$3")"
  curl -fL --retry 3 -o "$3.tmp" "$1"
  if [[ "$(sha256 "$3.tmp")" != "$2" ]]; then
    rm -f "$3.tmp"
    echo "ハッシュが一致しない: $3" >&2
    exit 1
  fi
  mv "$3.tmp" "$3"
}

fetch_git https://github.com/google/mozc.git "$MOZC_COMMIT" third_party/mozc
fetch_git https://github.com/ggml-org/llama.cpp.git "$LLAMA_COMMIT" third_party/llama.cpp

# Java のコード生成に使う定義だけを写す。
mkdir -p app/src/main/proto/protocol
for f in commands config candidate_window engine_builder user_dictionary_storage; do
  cp "third_party/mozc/src/protocol/$f.proto" app/src/main/proto/protocol/
done

# 辞書に足す語は Mozc のビルドでだけ使う。
if [[ "${SKIP_DICTIONARY:-}" != 1 ]]; then
  for entry in "${UT_DICTIONARIES[@]}"; do
    read -r name commit hash <<<"$entry"
    file=mozcdic-ut-$name.txt.bz2
    fetch_file "https://raw.githubusercontent.com/utuhiro78/mozcdic-ut-$name/$commit/$file" "$hash" "third_party/ut/$file"
  done
fi

[[ "${SKIP_MODEL:-}" == 1 ]] || fetch_file "$MODEL_URL" "$MODEL_SHA256" "$MODEL"
echo "完了"
