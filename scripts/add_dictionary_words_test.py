#!/usr/bin/env python3
"""scripts/add_dictionary_words.py のテスト。使い方: python3 scripts/add_dictionary_words_test.py"""

import unittest

from add_dictionary_words import added_cost, added_lines, noun_id

BASE = ["かーてん\t1851\t1851\t6115\tカーテン\n", "あい\t1851\t1851\t5000\t愛\n"]


class AddDictionaryWordsTest(unittest.TestCase):
    def test_名詞一般のIDをid_defから読む(self):
        lines = ["1850 名詞,ナイ形容詞語幹,*,*,*,*,*\n", "1851 名詞,一般,*,*,*,*,*\n", "1852 名詞,一般,*,*,*,*,あ\n"]
        self.assertEqual("1851", noun_id(lines))
        with self.assertRaises(ValueError):
            noun_id(["1 動詞,自立,*,*,*,*,*\n"])

    def test_もとの辞書にない語を名詞としてコストを上げて足す(self):
        lines = added_lines(BASE, ["せいせいえーあい\t0000\t0000\t8999\t生成AI\n"], "1851")
        self.assertEqual(["せいせいえーあい\t1851\t1851\t9449\t生成AI\n"], lines)

    def test_もとの辞書にある読みと表記の組は足さない(self):
        source = ["かーてん\t0000\t0000\t8000\tカーテン\n", "かーてん\t0000\t0000\t8000\tｶｰﾃﾝ\n", "あい\t0000\t0000\t8000\t藍井\n"]
        self.assertEqual(["あい\t1851\t1851\t9400\t藍井\n"], added_lines(BASE, source, "1851"))

    def test_同じ語はコストの小さいほうを残し読みと表記の順に並べる(self):
        source = ["かき\t0\t0\t9000\t柿田\n", "かき\t0\t0\t8000\t柿田\n", "あお\t0\t0\t8000\t青井\n"]
        self.assertEqual(
            ["あお\t1851\t1851\t9400\t青井\n", "かき\t1851\t1851\t9400\t柿田\n"],
            added_lines(BASE, source, "1851"),
        )

    def test_表記が1文字の語と26文字以上の語は足さない(self):
        source = ["あ\t0\t0\t8000\t亜\n", "あ\t0\t0\t8000\t" + "亜" * 26 + "\n", "あ\t0\t0\t8000\t" + "亜" * 25 + "\n"]
        self.assertEqual(["あ\t1851\t1851\t9400\t" + "亜" * 25 + "\n"], added_lines(BASE, source, "1851"))

    def test_形式の合わない行は捨てる(self):
        source = ["あ\t0\t0\t8000\n", "\t0\t0\t8000\t亜井\n", "あ\t0\t0\tx\t亜井\n", "あ\t0\t0\t-1\t亜井\n", "あ\t0\t0\t8000\t亜井\t余分\n"]
        self.assertEqual([], added_lines(BASE, source, "1851"))

    def test_コストは上限を超えない(self):
        self.assertEqual(9000, added_cost(0))
        self.assertEqual(32767, added_cost(10**9))


if __name__ == "__main__":
    unittest.main()
