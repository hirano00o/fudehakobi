# ふではこび（fudehakobi）

Android 向けの日本語 IME。打つ手が止まって一息つくと変換し、ローカル AI が文脈を見て直す。物理キーボードでの入力を優先する。

- **遅延付きライブ変換**: 打鍵が止まると自動で変換し、続きを打つとかなに戻って入力を続けられる
- **Mozc + AI 補正**: 本家 Mozc の変換結果を、nagamochi が左側の文脈を見て補正する
- **採否の学習**: 二度採用した補正は推論を待たずに出し、二度却下した補正は出さない
- **通信権限なし**: 権限を 1 つも宣言しない。変換も補正も端末内で行う

## 状態

Pixel 9 系の端末と US 配列の物理キーボードで、動作を確かめながら開発している。ほかの端末では確かめていない。確認できていることとできていないことは [docs/status.md](docs/status.md) にまとめている。

## ビルド

必要なもの: JDK 17、Android SDK（platform 35、NDK、CMake 3.22.1）、bazelisk、Python 3.12 以上

```bash
scripts/fetch_deps.sh   # Mozc、llama.cpp、nagamochi を取得
scripts/build_mozc.sh   # libmozc.so と辞書を作る
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

端末で「ふではこび」を開き、IME を有効にして切り替える。

## 操作（US 配列、ローマ字入力）

| キー | 動作 |
| --- | --- |
| Ctrl+Space | 日本語／英数の切り替え（設定画面で、ほかのキーに登録し直せる） |
| Enter | 表示どおりに確定（変換を待たずに押した場合も変換して確定） |
| Space | AI 補正の表示中は Mozc の結果に戻す。それ以外は次の候補 |
| Esc | かなに戻す。もう一度押すと取り消す |
| ← → / Shift+← → | 文節の移動 / 文節の長さの変更 |
| F6〜F10 | ひらがな・カタカナ・半角・全角英数・半角英数 |

## 構成

```
core/       変換の状態機械と採否の学習（純粋な Kotlin）
native/ai/  llama.cpp による推論（C++）と JNI
app/        InputMethodService、Mozc への接続、設定画面
scripts/    依存物の取得、Mozc のビルド、端末での速度計測
```

設計の理由は [docs/design.md](docs/design.md)、第三者のソフトウェアとモデルは [THIRD_PARTY.md](THIRD_PARTY.md) を参照。

## ライセンス

このリポジトリのコードと文書は [Apache License 2.0](LICENSE) で提供する。Copyright 2026 hirano00o

Gradle Wrapper（`gradlew`、`gradlew.bat`、`gradle/wrapper/`）は Gradle のもので、著作権者は別（ライセンスは同じ Apache License 2.0）。

APK に同梱する第三者のソフトウェアとモデルには、それぞれのライセンスが適用される（[THIRD_PARTY.md](THIRD_PARTY.md)）。
