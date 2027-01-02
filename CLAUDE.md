# ふではこび（fudehakobi）

Android 向けの日本語 IME。最初に `docs/status.md`（何が未確認か、次に何をするか）と `docs/design.md`（なぜこの構成か）を読むこと。

## 守ること

- `AndroidManifest.xml` に `uses-permission` を足さない。特に `INTERNET`。localhost の通信にも必要になるので、推論はプロセス内で行う。依存物が足した権限を取り除く指定（`tools:node="remove"`）だけは書いてよい。APK に権限が 1 つも載らないことを CI が確かめる
- 入力内容（読み、変換結果、左文脈）をログに出さない
- Mozc は改造しない。必要に見えたら、先に理由と代替案を示して確認を取る
- Mozkey と zinna-IME のコードを写さない
- `core` に Android の API を持ち込まない。変換の振る舞いを変えるときは、先に `core` のテストを書く
- 確認していないことを「動く」と書かない。確認したら `docs/status.md` を更新する
- 不明点は推測で埋めず、質問する

## コマンド

```bash
scripts/fetch_deps.sh                      # 依存物の取得（SKIP_MODEL=1 でモデルを、SKIP_DICTIONARY=1 で辞書に足す語を省く）
scripts/build_mozc.sh                      # libmozc.so と mozc.data（辞書に語を足す scripts/add_dictionary_words.py と、自作の顔文字 data/emoticons.tsv を足す scripts/add_emoticons.py、英字の表記の一覧を作る scripts/make_english_words.py を中で呼ぶ）
./gradlew :core:test                       # 状態機械のテスト
./gradlew :app:assembleDebug
scripts/lint.sh                            # ktlint、shellcheck、actionlint、権限なしの確認（CI と同じ）
ANDROID_NDK_HOME=... scripts/bench_on_device.sh   # 端末での推論速度（PC につないで測る。debug の版の設定画面の「AI 補正の速度を測る」でも測れる）

# 推論部分のテスト（ホスト上）
cmake -S native/ai -B build/ai -G Ninja && cmake --build build/ai
./build/ai/corrector_test app/src/main/assets/nagamochi-v1-stage2-Q5_K_M.gguf
./build/ai/ai_bench app/src/main/assets/nagamochi-v1-stage2-Q5_K_M.gguf 1 10 </dev/null
```

`MozcIntegrationTest` は `mozc_emacs_helper` がある環境（Linux）でだけ動く。macOS では飛ばされる。Mozc は root では動かないので、一般ユーザーで実行する。CI では `FUDEHAKOBI_REQUIRE_MOZC=1` を付け、飛ばされたら失敗にしている。CI は、Ubuntu が配る版（`core` ジョブ）と、アプリに入れるのと同じ固定した版（`mozc` ジョブ。`scripts/build_mozc_helper.sh` で作る）の両方で動かす。

`NagamochiIntegrationTest` は、それに加えて `corrector_cli` とモデルが要る（`FUDEHAKOBI_CORRECTOR_CLI`、`FUDEHAKOBI_MODEL`）。CI の `native` ジョブが動かす。

CI（`.github/workflows/ci.yml`）は lint、`core` のテスト、nagamochi での `corrector_test`、`:app:assembleDebug`、`:app:assembleRelease`（署名なし。コードの縮小が通ること）、`app` のテスト（`:app:testDebugUnitTest`）、Android lint を行う。Actions は版のタグではなくコミットのハッシュで指定する。

`libmozc.so` とモデルを入れた release の APK は `.github/workflows/apk.yml` が作る（手動で実行するか、`scripts/build_mozc.sh` か `scripts/fetch_deps.sh` などを変えたとき）。Mozc のビルドは長いので、成果物をキャッシュしている。署名は、ビルドとは別のジョブ（`sign`）が、Environment のシークレットに置いた固定の鍵（別名 `fudehakobi`）で行う。main では Environment `release`（main だけが使える）、手動の実行では `release-manual`（利用者の承認が要る）を使う。PR では署名しない。ビルドの手順に鍵を渡さない。リポジトリのシークレットに鍵を置かない（どのブランチのワークフローからも読めてしまう）。配るのは release だけ（debug はデバッグ可能の印が付き、PC からアプリの領域を読み出せる）。同じジョブが、Google Play へ出す形の AAB（`:app:bundleRelease`）も作って検査する。AAB にも、`sign` が同じ鍵で署名する（Play へ上げるときの鍵として使う。端末に届く APK には Google が別の鍵で署名する）。署名した成果物は、署名から 15 分で、ジョブ `expire` が消す（公開のリポジトリの成果物は、だれでも落とせるため。消した後は、実行を最初からやり直す）。`main` での実行では、署名の後に、ジョブ `release` が APK を GitHub の Releases に出す（`scripts/publish_release.sh`）。タグは `v` に `versionName` を付けたもので、同じ版のリリースがあれば何もしない。次の版を出すには、`app/build.gradle.kts` の `versionName` と `versionCode` を上げる。残っている成果物を全部消すには、`.github/workflows/purge-artifacts.yml` を手動で実行する。期待する指紋は `scripts/check_signature.sh` にある。キーストアをリポジトリに入れない。

依存物を足す、外す、版を変えるときは、アプリ内のライセンスの表示（`app/src/main/notices/licenses/`。一覧は `index.tsv`）と `THIRD_PARTY.md` を合わせる。文面は、配布元の原文をそのまま載せる。

`corrector_test` の期待値「精度が高い」は zenz-v3.2-small の出力。nagamochi で違う結果になったら、モデルの読み込みやプロンプトの誤りなのか、モデルの差なのかを切り分けてから直す。

## 対象

- 端末: Pixel 9 系（arm64-v8a のみ）
- 日本語／英数の切り替え: 初めの設定は Ctrl+Space（利用者の指定。初めの設定を変えるときは確認を取る）。設定画面で、ほかのキーに登録し直せる
- 入力: US 配列の物理キーボード、ローマ字入力。フリック入力は公開のあとに作る（利用者の決定）
