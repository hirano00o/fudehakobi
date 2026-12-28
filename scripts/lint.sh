#!/usr/bin/env bash
# Kotlin、シェルスクリプト、ワークフローの lint と、権限を宣言していないことの確認。
# ktlint、shellcheck、actionlint が必要。ktlint と actionlint の版は .github/workflows/ci.yml に合わせる。
# CI の shellcheck は、ランナーに入っている版を使う。
set -euo pipefail
cd "$(dirname "$0")/.."

ktlint 'core/**/*.kt' 'app/**/*.kt' '*.kts' '*/*.kts' '!**/build/**'
shellcheck scripts/*.sh
actionlint
scripts/check_no_permissions.sh
