# 第三者のソフトウェアとモデル

このリポジトリ自体のライセンスは Apache License 2.0（[LICENSE](LICENSE)）。以下は、それとは別の条件が適用されるもの。

Gradle Wrapper（`gradlew`、`gradlew.bat`、`gradle/wrapper/`。Apache License 2.0）だけは、このリポジトリに含めている。ほかは含めず、`scripts/` か Gradle で取得する。APK には同梱される。配布の前に、各ライセンスの原文を確認すること。

| 名前 | 用途 | ライセンス |
| --- | --- | --- |
| [Mozc](https://github.com/google/mozc) | かな漢字変換 | BSD 3-Clause。辞書データには個別の条件がある（`src/data/dictionary_oss/README.txt`） |
| [llama.cpp / ggml](https://github.com/ggml-org/llama.cpp) | 推論 | MIT |
| [nagamochi v1 Stage 2](https://huggingface.co/Miwa-Keita/nagamochi-v1-stage2-gguf) | AI 補正のモデル | 重みは Apache License 2.0。同梱のトークナイザーは CC BY-SA 4.0（京都大学の日本語文字レベル GPT-2 Small 由来） |
| [Mozc UT SudachiDict Dictionary](https://github.com/utuhiro78/mozcdic-ut-sudachidict) | 辞書に足す語（固有名詞、新語） | Apache License 2.0（[SudachiDict](https://github.com/WorksApplications/SudachiDict) 由来。SudachiDict の LEGAL に、もとにした辞書の表示がある） |
| [Mozc UT Personal Name Dictionary](https://github.com/utuhiro78/mozcdic-ut-personal-names) | 辞書に足す語（人名） | Apache License 2.0 |
| [Mozc UT Place Name Dictionary](https://github.com/utuhiro78/mozcdic-ut-place-names) | 辞書に足す語（地名） | 日本郵便の郵便番号データ由来。配布元の表示は Public Domain（日本郵便は、郵便番号データに限って著作権を主張しないとしている） |
| [Protocol Buffers](https://github.com/protocolbuffers/protobuf) | Mozc との受け渡し | BSD 3-Clause |
| [AndroidX Emoji2 Emoji Picker](https://developer.android.com/jetpack/androidx/releases/emoji2) とその依存物 | 絵文字の一覧 | Apache License 2.0 |

遅延付きライブ変換、AI 補正、採否の学習という機能の構成は [Mozkey](https://github.com/koyasi777/mozkey) を参考にした。コードは含まない。
