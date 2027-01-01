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

## 上の表のものに含まれているもの

原文を読んで分かったもの。アプリ内の「ライセンス」の画面（`app/src/main/notices/licenses/`）に、著作権の表示と文面を載せている。成果物の中身では確かめていない（ビルドの定義とソースから読んだ）。

| 名前 | どこに含まれるか | ライセンス |
| --- | --- | --- |
| IPAdic、ICOT Free Software、沖縄辞書 | Mozc の辞書データ | IPAdic と ICOT は個別の条件（著作権の表示と、無保証の節を含む段落を付けること）。沖縄辞書は Public Domain |
| Japanese Usage Dictionary | Mozc の辞書データ | BSD 2-Clause |
| 郵便番号データ（日本郵便） | Mozc の辞書データ | 日本郵便は著作権を主張しないとしている |
| Tamachi Phonetic Kanji Alphabet | Mozc が同梱物として挙げている。このビルドに入るかは分からなかった | MIT |
| Abseil | Mozc | Apache License 2.0 |
| utf8_range | Protocol Buffers | MIT |
| YaRN、ggllm.cpp 由来のコード | llama.cpp のソース | MIT |
| UniDic、NEologd | SudachiDict（SudachiDict の LEGAL が挙げている）。足した語がどの語彙ファイルから作られたかは確かめていない | UniDic は BSD 3-Clause。NEologd は Apache License 2.0 |
| Kotlin の標準ライブラリ、kotlinx.coroutines、Guava ほか | Kotlin で書いたコードと AndroidX が使う | Apache License 2.0（Checker Framework Qualifiers は MIT） |

NDK の C++ 標準ライブラリ（libc++）は、Apache License 2.0 に LLVM の例外が付く。例外は、コンパイルの結果として成果物に埋め込まれる部分について、表示の条件（第 4 条 (a)(b)(d)）を外している。アプリ内には載せていない。別のファイル（`libc++_shared.so`）として APK に入っていないことは、`.github/workflows/apk.yml` が確かめる。

Mozc が同梱物の一覧に挙げている Qt Base と Windows Implementation Library は、Android 向けのビルドでは使わないと読めるので、載せていない。

遅延付きライブ変換、AI 補正、採否の学習という機能の構成は [Mozkey](https://github.com/koyasi777/mozkey) を参考にした。コードは含まない。
