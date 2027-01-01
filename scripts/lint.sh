#!/usr/bin/env bash
# Kotlin、シェルスクリプト、ワークフローの lint、Actions をハッシュで指定していることの確認、辞書に語と顔文字を足すスクリプトのテストと、速度を測る例文の一致、ストアのアイコンがランチャーアイコンと合っていること、権限を宣言していないことの確認。
# ktlint、shellcheck、actionlint が必要。ktlint と actionlint の版は .github/workflows/ci.yml に合わせる。
# CI の shellcheck は、ランナーに入っている版を使う。
set -euo pipefail
cd "$(dirname "$0")/.."

ktlint 'core/**/*.kt' 'app/**/*.kt' '*.kts' '*/*.kts' '!**/build/**'
shellcheck scripts/*.sh
python3 scripts/add_dictionary_words_test.py
python3 scripts/add_emoticons_test.py
python3 scripts/make_english_words_test.py
# ストアに載せるアイコン（docs/store/icon-512.png）が、ランチャーアイコンの定義から作ったものと同じであること。
python3 scripts/make_store_icon.py --check
actionlint
# actionlint は、composite action（.github/actions）の中身を見ない。
# Actions をコミットのハッシュで指定していることは、ワークフローとあわせて、ここで確かめる。
# uses を含む行を広く拾い（引用符つきのキー、{ } の中、字下げの揺れも）、決まった書き方のものだけを通す。
if grep -rnE "(^|[^A-Za-z0-9_-])[\"']?uses[\"']?[[:space:]]*:" .github | grep -vE '^[^:]+:[0-9]+:[[:space:]]*#' |
  grep -vE '^[^:]+:[0-9]+: *(- )?uses: (\./[^ ]+|[^@ ]+@[0-9a-f]{40})( +#.*)?$'; then
  echo "Actions を、コミットのハッシュで指定していない（書き方は「uses: 名前@40 桁のハッシュ」か「uses: ./パス」）" >&2
  exit 1
fi

# 速度を測る例文が、ホスト用（bench.cc）とアプリ用（CorrectionBenchmark.kt）でそろっていること。
bench_cases() { grep -oE '"[^"]+", *"[^"]*"' "$1"; }
[[ -n "$(bench_cases native/ai/bench.cc || true)" ]] ||
  { echo "bench.cc から、速度を測る例文を拾えない" >&2; exit 1; }
diff <(bench_cases native/ai/bench.cc) <(bench_cases core/src/main/kotlin/dev/hirano00o/fudehakobi/core/CorrectionBenchmark.kt) ||
  { echo "速度を測る例文が、bench.cc と CorrectionBenchmark.kt で違う" >&2; exit 1; }

scripts/check_no_permissions.sh
