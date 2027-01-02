#!/usr/bin/env bash
# scripts/publish_release.sh のテスト。gh と aapt2 を模擬のものに置き換えて、分岐を確かめる。
# 使い方: scripts/publish_release_test.sh
set -euo pipefail
cd "$(dirname "$0")/.."

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/sdk/build-tools/1.0.0" "$work/bin"
cat >"$work/sdk/build-tools/1.0.0/aapt2" <<'STUB'
#!/usr/bin/env bash
echo "package: name='x' versionCode='1' versionName='$FAKE_VERSION' platformBuildVersionName='15'"
STUB
# 模擬の gh。呼ばれ方を記録する。api は、リリースの一覧には FAKE_TAGS を、タグの一覧には FAKE_REFS を
# 1 行ずつ返し、FAKE_API_FAILS があれば失敗する。
cat >"$work/bin/gh" <<'STUB'
#!/usr/bin/env bash
echo "$*" >>"$GH_LOG"
if [[ "$1" == api ]]; then
  [[ -z "${FAKE_API_FAILS:-}" ]] || exit 1
  if [[ "$2" == */git/matching-refs/* ]]; then
    for ref in ${FAKE_REFS:-}; do echo "$ref"; done
  else
    for tag in $FAKE_TAGS; do echo "$tag"; done
  fi
elif [[ "$1 $2" == "release create" ]]; then
  # 渡されたファイルが、その時点であること。説明の中身を、確かめられるように写す。
  [[ -f "$4" ]] || exit 1
  while [[ $# -gt 0 ]]; do
    [[ "$1" != --notes-file ]] || cp "$2" "$NOTES_COPY"
    shift
  done
fi
STUB
chmod +x "$work/sdk/build-tools/1.0.0/aapt2" "$work/bin/gh"
echo "APK の代わり" >"$work/app.apk"
sha256=$(sha256sum "$work/app.apk" | cut -d' ' -f1)

# 引数: 説明、期待する終了コード、リリースを作るはずか（yes か no）、版、いまあるリリースのタグ、
#       [api を失敗させるか]、[リリースとは別に、いまあるタグの ref]
check() {
  local name=$1 want_status=$2 want_create=$3 status=0
  : >"$work/log"
  rm -f "$work/notes.md"
  GH_LOG=$work/log NOTES_COPY=$work/notes.md PATH=$work/bin:$PATH ANDROID_HOME=$work/sdk \
    GITHUB_REPOSITORY=owner/repo GITHUB_SHA=0123abcd FAKE_VERSION=$4 FAKE_TAGS=$5 FAKE_API_FAILS=${6:-} FAKE_REFS=${7:-} \
    scripts/publish_release.sh "$work/app.apk" >"$work/out" 2>&1 || status=$?
  [[ "$status" == "$want_status" ]] || { echo "NG: $name（終了コード $status）" >&2; cat "$work/out" >&2; exit 1; }
  local created=no
  ! grep -q '^release create ' "$work/log" || created=yes
  [[ "$created" == "$want_create" ]] || { echo "NG: $name（リリースを作ったか: $created）" >&2; exit 1; }
}

check "新しい版は、リリースを作る" 0 yes 1.0.0 "v0.9.0"
grep -Eq '^release create v1\.0\.0 [^ ]+/fudehakobi-1\.0\.0\.apk --repo owner/repo --target 0123abcd --title ふではこび 1\.0\.0 --notes-file [^ ]+$' "$work/log" ||
  { echo "NG: gh release create の呼び方が想定と違う" >&2; cat "$work/log" >&2; exit 1; }
grep -Fq "SHA-256: \`$sha256\`" "$work/notes.md" || { echo "NG: 説明に、ファイルの SHA-256 がない" >&2; exit 1; }
grep -Fq "blob/v1.0.0/README.md" "$work/notes.md" || { echo "NG: 説明の README へのリンクが、タグを指していない" >&2; exit 1; }

check "リリースがまだ 1 つもなくても、作る" 0 yes 1.0.0 ""
check "同じ版のリリースがあれば、作らない" 0 no 1.0.0 "v0.9.0 v1.0.0"
check "名前が似ているだけのタグは、同じ版と見ない" 0 yes 1.0.0 "v1.0.00 v11.0.0"
check "リリースのないタグが先にあれば、作らずに失敗する" 1 no 1.0.0 "v0.9.0" "" "refs/tags/v1.0.0"
check "名前が似ているだけのタグの ref は、妨げない" 0 yes 1.0.0 "v0.9.0" "" "refs/tags/v1.0.0-rc refs/tags/v1.0.01"
check "版の番号が数字と点だけでなければ、失敗する" 1 no "1.0.0-rc" "v0.9.0"
check "版の番号に記号が混ざれば、失敗する" 1 no '1.0.0;x' "v0.9.0"
check "リリースの一覧を取れなければ、作らずに失敗する" 1 no 1.0.0 "v0.9.0" yes
echo "publish_release_test: OK"
