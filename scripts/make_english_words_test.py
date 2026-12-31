#!/usr/bin/env python3
"""scripts/make_english_words.py のテスト。使い方: python3 scripts/make_english_words_test.py"""

import unittest

from make_english_words import english_words


def line(word, cost=5000, reading="よみ"):
    return f"{reading}\t1851\t1851\t{cost}\t{word}\n"


class MakeEnglishWordsTest(unittest.TestCase):
    def test_英字だけの表記を文字の順に並べる(self):
        self.assertEqual(["GitHub", "vim"], english_words([line("vim"), line("東京"), line("GitHub")]))

    def test_英字以外を含む表記と1字の表記を除く(self):
        for word in ["A", "MP3", "Wi-Fi", "New York", "ＡＢＣ", "café", "生成AI", ""]:
            self.assertEqual([], english_words([line(word)]), word)

    def test_小文字にして同じ表記は小文字だけのものを残す(self):
        self.assertEqual(["git"], english_words([line("GIT", 100), line("git", 9000)]))
        self.assertEqual(["git"], english_words([line("git", 9000), line("Git", 100)]))

    def test_小文字だけの表記がなければコストが小さいものを残す(self):
        self.assertEqual(["GitHub"], english_words([line("GITHUB", 9000), line("GitHub", 100), line("Github", 5000)]))
        # コストも同じなら、文字の順で決まる（入力の順で変わらない）。
        self.assertEqual(["IOS"], english_words([line("iOS"), line("IOS")]))
        self.assertEqual(["IOS"], english_words([line("IOS"), line("iOS")]))

    def test_同じ表記が何度出ても1つにする(self):
        self.assertEqual(["PC"], english_words([line("PC", 9000, "ぴーしー"), line("PC", 100, "ぱそこん")]))

    def test_形式の違う行を読み飛ばす(self):
        for bad in ["vim\n", "よみ\t1851\t1851\tvim\n", line("vim", "x"), line("vim", "１"), line("vim")[:-1] + "\tx\n"]:
            self.assertEqual([], english_words([bad]), bad)


if __name__ == "__main__":
    unittest.main()
