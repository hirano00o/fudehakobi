# ライセンスの文面の出どころ

アプリ内の「ライセンス」の画面の文面（`app/src/main/notices/licenses/`）は、下の原文を、同梱物ごとにまとめたもの。原文は改変していない。各ファイルの先頭の数行（用途、出どころ、このアプリでの変更）だけは、このリポジトリで書いた。

取得日: 2027-01-01（UTC）。左は原文の名前、右は出どころ。`mozc_credits_en.html` からは、Tamachi Phonetic Kanji Alphabet と郵便番号データの項だけを、タグを外して使った。

- `mozc_LICENSE.txt` — third_party/mozc/LICENSE （google/mozc 83e3c2bc7dd937cdfaeefc12dffce68a1e4a58bb）
- `mozc_dictionary_oss_README.txt` — third_party/mozc/src/data/dictionary_oss/README.txt （同上）
- `mozc_credits_en.html` — third_party/mozc/src/data/installer/credits_en.html （同上。Mozc 自身の表示用一覧。Abseil、IPAdic、Japanese Usage Dictionary、Okinawa dictionary、Protocol Buffers、Qt Base、Tamachi、WIL、zipcode の文面を含む）
- `abseil-cpp_LICENSE.txt` — https://raw.githubusercontent.com/abseil/abseil-cpp/20260107.1/LICENSE
- `protobuf_LICENSE.txt` — https://raw.githubusercontent.com/protocolbuffers/protobuf/v37.0/LICENSE （v28.3 の LICENSE と同一であることを diff で確認。protobuf-javalite 4.28.3 にも使える）
- `protobuf_third_party_utf8_range_LICENSE.txt` — https://raw.githubusercontent.com/protocolbuffers/protobuf/v37.0/third_party/utf8_range/LICENSE
- `japanese-usage-dictionary_LICENSE.txt` — https://raw.githubusercontent.com/hiroyuki-komatsu/japanese-usage-dictionary/2025-01-25/LICENSE
- `llama.cpp_LICENSE.txt` — third_party/llama.cpp/LICENSE （ggml-org/llama.cpp fb64e154a6a6a0615c3520a5c24559a80794fd2d）
- `llama.cpp_embedded_yarn_LICENSE.txt` — https://raw.githubusercontent.com/jquesnelle/yarn/master/LICENSE （master の時点。版は固定されていない）
- `llama.cpp_embedded_ggllm.cpp_LICENSE.txt` — https://raw.githubusercontent.com/cmp-nct/ggllm.cpp/master/LICENSE （master の時点。版は固定されていない）
- `nagamochi-v1-stage2-gguf_LICENSE.txt` — https://huggingface.co/Miwa-Keita/nagamochi-v1-stage2-gguf/raw/f8c94fb3efe4915b21dddf8bdeafd3a27682d8d4/LICENSE （前文、Apache-2.0 全文、CC BY-SA 4.0 全文）
- `mozcdic-ut-sudachidict_LICENSE.txt` — https://raw.githubusercontent.com/utuhiro78/mozcdic-ut-sudachidict/13129ddebe1cb8eabb63feccbe157adec4e1de01/LICENSE
- `mozcdic-ut-personal-names_LICENSE.txt` — https://raw.githubusercontent.com/utuhiro78/mozcdic-ut-personal-names/c2e80bb45d14fb546dc46c8b414662c1eeb73bf5/LICENSE
- `mozcdic-ut-place-names_LICENSE.txt` — https://raw.githubusercontent.com/utuhiro78/mozcdic-ut-place-names/e2383cdb232f5624db02be8f445f4f63f95ecc43/LICENSE
- `SudachiDict_LEGAL.txt` — https://raw.githubusercontent.com/WorksApplications/SudachiDict/develop/LEGAL （develop の時点。UT 辞書が使った版は不明）
- `Apache-2.0.txt` — https://raw.githubusercontent.com/WorksApplications/SudachiDict/develop/LICENSE-2.0.txt （Apache License 2.0 の全文。SudachiDict、Guava、Kotlin、kotlinx.coroutines、jspecify、error-prone などの LICENSE と同じ文面）
- `checker-qual_LICENSE.txt` — org.checkerframework:checker-qual:3.33.0 の jar の META-INF/LICENSE.txt
- `kotlin_NOTICE.txt` — https://raw.githubusercontent.com/JetBrains/kotlin/v2.1.20/license/NOTICE.txt
- `kotlin_third_party_threetenbp_license.txt` — https://raw.githubusercontent.com/JetBrains/kotlin/v2.1.20/license/third_party/threetenbp_license.txt
- `kotlin_third_party_boost_LICENSE.txt` — https://raw.githubusercontent.com/JetBrains/kotlin/v2.1.20/license/third_party/boost_LICENSE.txt
- `kotlinx.coroutines_NOTICE.txt` — https://raw.githubusercontent.com/Kotlin/kotlinx.coroutines/1.9.0/license/NOTICE.txt

読んだが、文面としては載せていないもの: モデルとトークナイザーのモデルカード、各 UT 辞書の README、`merge-ut-dictionaries` の README、Kotlin の第三者コードの一覧、AndroidX の aar に入っている LICENSE.txt（Apache License 2.0 の全文と同じ条文）。
