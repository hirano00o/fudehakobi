#!/usr/bin/env bash
# 署名した APK を、GitHub の Releases に出す。CI（.github/workflows/apk.yml の release）が使う。
# 使い方: scripts/publish_release.sh 署名した APK
#   ANDROID_HOME（aapt2）、gh、GH_TOKEN（contents: write）、GITHUB_REPOSITORY、GITHUB_SHA が必要。
#   タグは v に APK の versionName を付けたもの。同じタグのリリースがあれば、何もせずに成功で終わる。
set -euo pipefail
[[ $# -eq 1 ]] || { echo "使い方: $0 署名した APK" >&2; exit 2; }
: "${ANDROID_HOME:?ANDROID_HOME を設定する}" "${GITHUB_REPOSITORY:?}" "${GITHUB_SHA:?}"

apk=$1
aapt2=$(find "$ANDROID_HOME/build-tools" -name aapt2 | sort -V | tail -n 1)
[[ -n "$aapt2" ]] || { echo "aapt2 がない" >&2; exit 1; }

# 版の番号は、配るファイルそのものから読む。タグの名前に使うので、数字と点だけの形に限る。
badging=$("$aapt2" dump badging "$apk")
version=$(sed -n "s/^package:.* versionName='\([^']*\)'.*/\1/p" <<<"$badging")
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "versionName の形が想定と違う: $version" >&2; exit 1; }
tag=v$version

# あるかどうかを、一覧から調べる（ない場合に失敗する呼び出しと、通信の失敗を取り違えないため）。
tags=$(gh api "repos/$GITHUB_REPOSITORY/releases?per_page=100" --jq '.[].tag_name')
if grep -Fxq "$tag" <<<"$tags"; then
  echo "$tag のリリースは、もうある。何もしない。"
  exit 0
fi

# リリースのないタグだけが先にあると、--target が効かず、別のコミットを指すタグでリリースができる。
refs=$(gh api "repos/$GITHUB_REPOSITORY/git/matching-refs/tags/$tag" --jq '.[].ref')
if grep -Fxq "refs/tags/$tag" <<<"$refs"; then
  echo "$tag のタグが、リリースなしで先にある。タグを消すか、版の番号を上げる。" >&2
  exit 1
fi

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
asset=$work/fudehakobi-$version.apk
cp "$apk" "$asset"
sha256=$(sha256sum "$asset" | cut -d' ' -f1)

cat >"$work/notes.md" <<NOTES
ふではこび $version

## 入れ方

1. 下の \`fudehakobi-$version.apk\` を、Android の端末に落として開く。
2. 「提供元不明のアプリ」の確認が出たら、許可して入れる。
3. 「ふではこび」を開き、画面の案内に沿って、キーボードを有効にして切り替える。

条件と、できること・できないことは、[README](https://github.com/$GITHUB_REPOSITORY/blob/$tag/README.md) にある。

## ファイルの確認

- SHA-256: \`$sha256\`
- 署名の証明書の指紋は、\`scripts/check_signature.sh\` にある値と同じ。
NOTES

gh release create "$tag" "$asset" --repo "$GITHUB_REPOSITORY" --target "$GITHUB_SHA" \
  --title "ふではこび $version" --notes-file "$work/notes.md"
echo "$tag のリリースを作った。"
