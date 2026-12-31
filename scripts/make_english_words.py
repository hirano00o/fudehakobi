#!/usr/bin/env python3
"""辞書データにある英字だけの表記（GitHub など）を一覧にして、アプリの資産に置く。

ローマ字入力で英単語の綴りを打つと、かなにならない字が残る（github は「ぎてゅｂ」）。Mozc は読みで
辞書を引くので、こうした入力からは英字の表記を出せない。アプリが、打ったキーの並びで一覧を引く。

辞書に語を足した後（scripts/add_dictionary_words.py の後）に実行する。Mozc のファイルは変えない。

使い方: scripts/make_english_words.py
"""

import glob
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DICTIONARY = os.path.join(ROOT, "third_party", "mozc", "src", "data", "dictionary_oss", "dictionary0*.txt")
OUTPUT = os.path.join(ROOT, "app", "src", "main", "assets", "english_words.txt")
# 2 字以上の、ASCII の英字だけの表記。数字や記号、空白を含む表記は扱わない。
WORD = re.compile(r"[A-Za-z]{2,}")


def english_words(lines):
    """辞書データの行から、英字だけの表記を取り出す。小文字にして同じになる表記は 1 つにする。

    小文字だけの表記があればそれを、なければコストが小さい（出やすい）ものを残す。同じなら文字の順。
    打ったとおりの表記が辞書にあるなら、大文字に変えない（git を GIT にしない）。
    """
    best = {}
    for line in lines:
        columns = line.rstrip("\n").split("\t")
        if len(columns) != 5 or not WORD.fullmatch(columns[4]) or not columns[3].isascii() or not columns[3].isdigit():
            continue
        word = columns[4]
        rank = (word != word.lower(), int(columns[3]), word)
        if word.lower() not in best or rank < best[word.lower()]:
            best[word.lower()] = rank
    return sorted(rank[2] for rank in best.values())


def read_lines(paths):
    for path in paths:
        with open(path, encoding="utf-8") as f:
            yield from f


def main():
    paths = sorted(glob.glob(DICTIONARY))
    if not paths:
        sys.exit("先に scripts/fetch_deps.sh を実行する")
    words = english_words(read_lines(paths))
    if not words:
        sys.exit("英字の表記が 1 つもない")
    os.makedirs(os.path.dirname(OUTPUT), exist_ok=True)
    with open(OUTPUT, "w", encoding="utf-8") as f:
        f.writelines(f"{word}\n" for word in words)
    print(f"英字の表記を {len(words)} 個書いた")


if __name__ == "__main__":
    main()
