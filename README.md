# ふではこび（fudehakobi）

![ふではこび — 物理キーボードのための日本語入力](docs/feature-graphic.png)

[![CI](https://github.com/hirano00o/fudehakobi/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/hirano00o/fudehakobi/actions/workflows/ci.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-blue.svg)](LICENSE)

Android 向けの日本語 IME。キーボードを打つ手が止まって一息つくと変換し、ローカル AI が文脈を見て直す。物理キーボードでの入力を優先する。

- **遅延付きライブ変換**: 打鍵が止まると自動で変換し、続きを打つとかなに戻って入力を続けられる
- **Mozc + AI 補正**: 本家 Mozc の変換結果を、nagamochi が左側の文脈を見て補正する。AI 補正が動くのは、下の条件を満たす CPU だけ
- **採否の学習**: 二度採用した補正は推論を待たずに出し、二度却下した補正は出さない
- **句読点での確定**: 「、」「。」を打つと、そこまでを確定する（設定でオフにできる）
- **英字の表記**: 入力の最初に英語の固有名詞や略語の綴りを打って手を止めると、辞書にある英字の表記を出す。一般の英単語は出ない
- **辞書**: 固有名詞、新語、人名、地名を約 119 万語足している。読みと語を登録でき、登録した語はファイルへ書き出し、ファイルから取り込める
- **絵文字の一覧**: 設定画面で登録したキーで、絵文字の一覧を出して選べる
- **切り替えのキーの登録**: 日本語／英数の切り替えは Ctrl+Space。設定画面で、ほかのキーに登録し直せる
- **通信権限なし**: 権限を 1 つも宣言しない。変換も補正も端末内で行う。パスワードの欄では学習しない。入力した文字が伏せ字になる欄では、変換もしない

できないこと:

- 画面上のキーボード（フリック入力、QWERTY など）は、まだない（今後対応する予定）。物理キーボードをつないでいないと、文字を入力できない
- ローマ字入力だけ。かな入力と、日本語配列のキーボードには対応していない
- アプリによっては、Enter などの一部のキーが期待どおりに働かないことがある
- 絵文字の一覧に、検索の欄はない。肌の色を選ぶ小窓は出ない
- AI 補正は、文が長いと時間内に終わらず、出ないことがある

細かい制限と、確かめた範囲は [docs/status.md](docs/status.md) にある。

## 入れ方

[Releases](https://github.com/hirano00o/fudehakobi/releases/latest) から、`fudehakobi-（版の番号）.apk` を Android の端末に落として開く。「提供元不明のアプリ」の確認が出たら、許可して入れる。入れたら「ふではこび」を開き、画面の案内に沿って、キーボードを有効にして切り替える。

- 更新するときは、新しい版の APK を同じように入れる。設定、登録した語、学習内容は残るはずだが、実機では確かめていない。自動では更新されない
- 落としたファイルは、リリースの説明にある SHA-256 と比べて確かめられる
- 入力した内容を、外へ送らない。詳しくは[プライバシーポリシー](docs/privacy-policy.md)

## 動作の条件

- 入れられるのは、Android 11 以降の、64 ビットの ARM の端末（arm64-v8a）。US 配列の物理キーボードが要る。動作を確かめたのは、下の「状態」の端末だけ
- AI 補正は、ARMv8.2 以降で、dotprod と i8mm の命令に、端末のすべての CPU コアが対応しているときだけ動く。条件を満たさない端末では、AI 補正だけを止めて、かな漢字変換だけで動くように作っている（設定画面の「AI 補正」に、使えない旨を出す）。ただし、条件を満たさない端末での動作は、手元に端末がなく、確かめていない

## 状態

Pixel 9 系の端末と US 配列の物理キーボードで、動作を確かめながら開発している。ほかの端末では確かめていない。確認できていることとできていないことは [docs/status.md](docs/status.md) にまとめている。

## ビルド

必要なもの: JDK 17、Android SDK（platform 35、NDK、CMake 3.22.1）、bazelisk、Python 3.12 以上

```bash
scripts/fetch_deps.sh   # Mozc、llama.cpp、nagamochi、辞書に足す語を取得
scripts/build_mozc.sh   # 辞書に語と顔文字を足し、英字の表記の一覧を作ってから、libmozc.so と mozc.data を作る
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

端末で「ふではこび」を開き、IME を有効にして切り替える。

これは、手元で debug の版を作って入れる手順。配る版は、CI（`.github/workflows/apk.yml`）が作って署名し、Releases に出す release で、debug は配らない（debug はデバッグ可能の印が付き、PC からアプリの領域を読み出せる）。

## 操作（US 配列、ローマ字入力）

| キー | 動作 | 実機での確認（記録の有無） |
| --- | --- | --- |
| Ctrl+Space | 日本語／英数の切り替え（設定画面で、ほかのキーに登録し直せる） | 済み |
| Enter | 表示どおりに確定（変換を待たずに押した場合も変換して確定） | 表示どおりの確定は済み |
| Space | AI 補正の表示中は Mozc の結果に戻す。それ以外は次の候補 | 済み |
| 「、」「。」 | そこまでを確定する（設定でオフにできる）。数字の直後の「.」「,」では確定しない | 済み |
| 「！」「？」 | そこまでを確定する（設定でオフにできる） | 済み |
| 設定画面で登録したキー | 絵文字の一覧を出す。もう一度押すか、✕ で閉じる | 済み |
| Esc | かなに戻す。もう一度押すと取り消す | 済み |
| ← → / Shift+← → | 文節の移動 / 文節の長さの変更 | 済み |
| F6〜F10 | ひらがな・カタカナ・半角・全角英数・半角英数 | 未確認（確かめた端末のキーボードに、ファンクションキーがない） |

「実機での確認（記録の有無）」は、[docs/status.md](docs/status.md) に記録があるかどうか。「済み」に挙げていない動きは、コードにある作りで、実機では項目ごとに確かめていない。文節の操作と F6〜F10 は、キーをそのまま Mozc に渡していて、このリポジトリのテストにも入っていない。

## 構成

```
core/       変換の状態機械と採否の学習（純粋な Kotlin）
native/ai/  llama.cpp による推論（C++）と JNI
app/        InputMethodService、Mozc への接続、設定画面
scripts/    依存物の取得、Mozc のビルド、lint と APK の検査、リリースの作成、端末での速度計測
data/       辞書に足す自作の顔文字の一覧
docs/       確認状況、設計、プライバシーポリシー
```

設計の理由は [docs/design.md](docs/design.md)、第三者のソフトウェアとモデルは [THIRD_PARTY.md](THIRD_PARTY.md) を参照。

## ライセンス

このリポジトリのコードと文書は [Apache License 2.0](LICENSE) で提供する。Copyright 2026 hirano00o

Gradle Wrapper（`gradlew`、`gradlew.bat`、`gradle/wrapper/`）は Gradle のもので、著作権者は別（ライセンスは同じ Apache License 2.0）。

APK に同梱する第三者のソフトウェアとモデルには、それぞれのライセンスが適用される（[THIRD_PARTY.md](THIRD_PARTY.md)）。
