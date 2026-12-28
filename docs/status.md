# 確認状況（2026-12-29）

## 確認済み（Linux 上）

- `core` の単体テストと、実際の Mozc 2.28 をつないだ状態遷移のテスト
- `native/ai` の変換、取り消し、時間切れ。モデルは **zenz-v3.2-small（Q5_K_M）**
- 「変換制御 + Mozc 2.28 + 上記モデル」の通し動作。例: 「この記事は来月の雑誌」の後の「にのります」が、Mozc の「に乗ります」から「に載ります」に変わる
- `app` の Kotlin コードの型検査（Android 15 / API 35 の定義に対して）

## 未確認

- **nagamochi での動作**。取得元に接続できない環境で開発したため。Zenz（GPT-2 系）と構造が違う（RWKV-7）
- **Pixel 9 系での推論速度**
- Gradle と AGP によるビルド、`libmozc.so` のビルド、macOS での各スクリプト
- 固定した版の Mozc での動作（テストに使ったのは 2.28）
- 実機での動作全般

## 次の作業

1. `scripts/fetch_deps.sh` を実行し、nagamochi で `corrector_test` を動かす（手順は CLAUDE.md）
2. `scripts/bench_on_device.sh` で速度を測り、結果をこのファイルに書く。スレッド数と時間切れ（`LocalCorrector.kt`、いまは仮に 4 と 250 ms）を決める
   - 判断の目安: 読み 10 文字前後の p50 が 250 ms を超えるなら、小さいモデルを検討する
3. `scripts/build_mozc.sh` と `./gradlew :app:assembleDebug` を通す
4. 実機で確認する
   - Ctrl+Space がシステムに横取りされないか。横取りされるなら、代わりのキーを利用者に確認してから `KeyMapper.isToggle` を変える
   - 物理キーボードの接続中に、画面下の候補欄が出るか
   - Chrome、Gmail、Slack、Termux で、入力・確定・カーソル移動・画面回転
   - 速く打ったときに文字が抜けたり、二重に確定されたりしないか
5. 数日使い、公開するか決める

## 公開するときに必要なこと

- 学習内容の消去を設定画面に加える（Mozc 側は `MozcEngine.clearHistory`、採否は `FeedbackStore.clear`）
- `i8mm` 非対応の端末への対応（いまは起動時に落ちる）
- THIRD_PARTY.md の内容をアプリ内に表示する
- このリポジトリ自体のライセンスを決める
- フリック入力
- 名前の重複と商標の確認
