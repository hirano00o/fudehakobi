#!/usr/bin/env bash
# Mozc・llama.cpp・nagamochi を、固定した版で取得する。何度実行してもよい。
set -euo pipefail
cd "$(dirname "$0")/.."

MOZC_COMMIT=83e3c2bc7dd937cdfaeefc12dffce68a1e4a58bb
LLAMA_COMMIT=fb64e154a6a6a0615c3520a5c24559a80794fd2d
MODEL_REVISION=f8c94fb3efe4915b21dddf8bdeafd3a27682d8d4
MODEL_SHA256=bac5d6a0e9dd3a110c51b242eb9239f278e1bf8a5747a8611de8b0af9743c05c
MODEL_URL="https://huggingface.co/Miwa-Keita/nagamochi-v1-stage2-gguf/resolve/${MODEL_REVISION}/model-Q5_K_M.gguf"
MODEL=app/src/main/assets/nagamochi-v1-stage2-Q5_K_M.gguf

fetch_git() { # url commit dir
  if [[ "$(git -C "$3" rev-parse HEAD 2>/dev/null || true)" == "$2" && -d "$3/.git" ]]; then return; fi
  echo "==> $3 ($2)"
  mkdir -p "$3"
  [[ -d "$3/.git" ]] || git -C "$3" init -q
  git -C "$3" fetch -q --depth 1 "$1" "$2"
  git -C "$3" checkout -q --detach FETCH_HEAD
}

sha256() { if command -v sha256sum >/dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -d' ' -f1; }

fetch_git https://github.com/google/mozc.git "$MOZC_COMMIT" third_party/mozc
fetch_git https://github.com/ggml-org/llama.cpp.git "$LLAMA_COMMIT" third_party/llama.cpp

# Java のコード生成に使う定義だけを写す。
mkdir -p app/src/main/proto/protocol
for f in commands config candidate_window engine_builder user_dictionary_storage; do
  cp "third_party/mozc/src/protocol/$f.proto" app/src/main/proto/protocol/
done

if [[ "${SKIP_MODEL:-}" != 1 ]]; then
  if [[ ! -f "$MODEL" || "$(sha256 "$MODEL")" != "$MODEL_SHA256" ]]; then
    echo "==> $MODEL"
    mkdir -p "$(dirname "$MODEL")"
    curl -fL --retry 3 -o "$MODEL.tmp" "$MODEL_URL"
    if [[ "$(sha256 "$MODEL.tmp")" != "$MODEL_SHA256" ]]; then
      rm -f "$MODEL.tmp"
      echo "モデルのハッシュが一致しない" >&2
      exit 1
    fi
    mv "$MODEL.tmp" "$MODEL"
  fi
fi
echo "完了"
