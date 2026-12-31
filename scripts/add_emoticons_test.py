#!/usr/bin/env python3
"""scripts/add_emoticons.py のテスト。使い方: python3 scripts/add_emoticons_test.py"""

import unittest

from add_emoticons import SOURCE, added_lines, read_lines

BASE = ["\tkeys (space separated)\tcategories (space separated)\n", "(^^)\tにこにこ にこ\tSMILE\n"]


class AddEmoticonsTest(unittest.TestCase):
    def assert_rejected(self, line):
        with self.assertRaises(ValueError):
            added_lines(BASE, [line])

    def test_顔文字と読みを足す行にする(self):
        source = ["# 説明\n", "\n", "(｀・ω・´)\tしゃきーん きりっ\n", "orz\tがっくり\n"]
        self.assertEqual(["(｀・ω・´)\tしゃきーん きりっ\n", "orz\tがっくり\n"], added_lines(BASE, source))

    def test_途中に空白やシャープのある顔文字を足せる(self):
        self.assertEqual(["( ˘ω˘ )\tねる\n", "#(^^)\tにこ\n"], added_lines(BASE, ["( ˘ω˘ )\tねる\n", "#(^^)\tにこ\n"]))

    def test_すでにある顔文字と一覧の中の重複を断る(self):
        self.assert_rejected("(^^)\tにこ\n")
        with self.assertRaises(ValueError):
            added_lines(BASE, ["orz\tがっくり\n", "orz\tおるつ\n"])

    def test_列の数が違う行を断る(self):
        self.assert_rejected("orz\n")
        self.assert_rejected("orz\tがっくり\tSMILE\n")

    def test_読みに使えない字や余分な空白を断る(self):
        for readings in ["ガックリ", "gakkuri", "がっくり  おるつ", " がっくり", "がっくり ", "", "顔"]:
            self.assert_rejected(f"orz\t{readings}\n")

    def test_顔文字に使えない字を断る(self):
        for emoticon in ["", " orz", "orz ", "o\u3000rz", "o\u200brz", "o\x0brz", "o\u2028rz"]:
            self.assert_rejected(f"{emoticon}\tがっくり\n")

    def test_リポジトリの一覧は形式が正しく重複がない(self):
        lines = added_lines(BASE[:1], read_lines(SOURCE))
        self.assertEqual(56, len(lines))


if __name__ == "__main__":
    unittest.main()
