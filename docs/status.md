# 確認状況（2026-12-29）

## 確認済み（Linux 上）

CI（GitHub Actions、x86_64、2 CPU）が PR ごとに確かめるもの。

- `core` の単体テストと、実際の Mozc 2.28 をつないだ状態遷移のテスト
- `native/ai` の変換、取り消し、時間切れ（`corrector_test`）。モデルは **nagamochi v1 Stage 2（Q5_K_M、RWKV-7）**、スレッド数は CPU 数と同じ 2。期待値「精度が高い」は zenz-v3.2-small と同じだった
  - 変換例: 「駅前からバス」の後の「ニノリマス」は「に乗ります」、「この記事は来月の雑誌」の後では「に載ります」
  - 参考: この CI の環境で、読み 10 文字前後の p50 は 60〜130 ms（実行ごとに揺れる）。端末の速度の目安にはならない
- 変換制御・Mozc 2.28・nagamochi をつないだ通しの動作（`NagamochiIntegrationTest`）。「この記事は来月の雑誌」の後の「にのります」が、Mozc の「に乗ります」から「に載ります」に変わり、Enter でそれが確定する。「駅前からバス」の後では補正が出ない
  - モデルはテスト用のコマンド（`corrector_cli`）経由で、2 スレッド、時間切れ 30 秒で呼ぶ。アプリの経路（`LocalCorrector`、JNI、`HitoikiImeService`）は通らない
- Gradle 8.11.1 と AGP 8.7.3 による `:app:assembleDebug` と `:app:lintDebug`。`libmozc.so`、`mozc.data`、モデルは入れていない
- できた debug の APK が権限を 1 つも要求しないこと

`.github/workflows/apk.yml` が確かめるもの（手動で実行するか、`scripts/build_mozc.sh` や `scripts/fetch_deps.sh` など、このワークフローの `paths` にあるファイルを変えたとき）。

- `scripts/build_mozc.sh` による、固定した版の Mozc の `libmozc.so`（arm64-v8a）と `mozc.data` のビルド
- それらとモデルを入れた debug の APK のビルド。APK に `libmozc.so`、`libhitoiki_ai.so`、`mozc.data`、モデルが入っていて、権限を要求しないこと。APK は約 115 MB（成果物の zip は約 94 MB）
  - キャッシュがないとき、全体で約 25 分かかった。キャッシュがあるときは約 4 分半

手元で一度確かめたもの。

- `native/ai` の変換、取り消し、時間切れ。モデルは zenz-v3.2-small（Q5_K_M）
- 「変換制御 + Mozc 2.28 + 上記モデル」の通し動作。例: 「この記事は来月の雑誌」の後の「にのります」が、Mozc の「に乗ります」から「に載ります」に変わる
- `app` の Kotlin コードの型検査（Android 15 / API 35 の定義に対して）

## 未確認

- **アプリの中での AI 補正**（`LocalCorrector`、JNI、時間切れ 250 ms）。変換制御・Mozc・nagamochi の組み合わせは、ホスト上のテストで確かめただけ
- **Pixel 9 系での推論速度**
- **4 スレッドでの動作**（`LocalCorrector.kt` の仮の値）。CI の環境（2 CPU）では、4 スレッドで全部の変換が時間切れになり、3 スレッドでは計測が 60 秒以内に終わらなかった。1 と 2 では起きない。スレッド数が CPU 数を超えたためと見ているが、ほかの原因は除外できていない
- macOS での各スクリプト
- 固定した版の Mozc での動作。ビルドはできたが、動かしてはいない（テストに使ったのは 2.28）
- 実機での動作全般

## 次の作業

1. `scripts/bench_on_device.sh` で速度を測り、結果をこのファイルに書く。スレッド数と時間切れ（`LocalCorrector.kt`、いまは仮に 4 と 250 ms）を決める
   - 判断の目安: 読み 10 文字前後の p50 が 250 ms を超えるなら、小さいモデルを検討する
   - スレッド数が多すぎると、遅くなるのではなく時間切れになる（上の「未確認」）。使える CPU 数を超えない値にする
2. 実機で確認する。APK は、GitHub の Actions で「APK」を手動実行すると、成果物 `hitoiki-debug-apk` として 7 日間残る
   - CI の APK は、シークレット（`DEBUG_KEYSTORE_BASE64`、`DEBUG_KEYSTORE_PASSWORD`）に置いた鍵で毎回署名する。同じ鍵なので前の APK の上に入れられるはずだが、端末では未確認。これより前に作った APK が入っている場合は、鍵が違うので先にアンインストールする（学習内容は消える）
   - Ctrl+Space がシステムに横取りされないか。横取りされるなら、代わりのキーを利用者に確認してから `KeyMapper.isToggle` を変える
   - 物理キーボードの接続中に、画面下の候補欄が出るか
   - Chrome、Gmail、Slack、Termux で、入力・確定・カーソル移動・画面回転
   - 速く打ったときに文字が抜けたり、二重に確定されたりしないか
3. 数日使い、公開するか決める

## 公開するときに必要なこと

- 学習内容の消去を設定画面に加える（Mozc 側は `MozcEngine.clearHistory`、採否は `FeedbackStore.clear`）
- `i8mm` 非対応の端末への対応（いまは起動時に落ちる）
- THIRD_PARTY.md の内容をアプリ内に表示する
- このリポジトリ自体のライセンスを決める
- フリック入力
- 名前の重複と商標の確認
