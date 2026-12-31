#!/usr/bin/env python3
"""追加の語（固有名詞、新語、人名、地名）を、ビルドの前に Mozc の辞書データへ足す。

Mozc のコードとビルドの定義は変えない。取得済みの辞書データ（dictionary00.txt）を元に戻してから、
末尾に行を足す。何度実行しても同じ結果になる。追加の語は scripts/fetch_deps.sh が third_party/ut に置く。

使い方: scripts/add_dictionary_words.py
"""

import bz2
import glob
import os
import re
import subprocess
import sys
import unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MOZC = os.path.join(ROOT, "third_party", "mozc")
DICTIONARY_DIR = os.path.join("src", "data", "dictionary_oss")
TARGET = os.path.join(DICTIONARY_DIR, "dictionary00.txt")
SOURCES = ["sudachidict", "personal-names", "place-names"]

# 追加の語が、もとからある語を押しのけないように、優先度を下げる（コストを上げる）。
# 配られている値（8000〜9000 台）のまま足すと、「早まるな」が人名になる例があった（docs/status.md）。
COST_BASE = 9000
COST_DIVISOR = 20
# Mozc の辞書が持てるコストの上限。
COST_MAX = 32767
# 表記が 1 文字の語と長すぎる語は足さない（候補が増えすぎる。追加の語の配布元の統合と同じ基準）。
MIN_LENGTH = 2
MAX_LENGTH = 25
# 読みに使える字。ひらがなと長音だけにする（取得したデータを、そのまま辞書の行にしない）。
READING = re.compile(r"[\u3041-\u3096\u30fc]+")


def noun_id(id_def_lines):
    """id.def から、「名詞,一般」の ID を返す。追加の語は、すべてこの品詞にする。"""
    for line in id_def_lines:
        number, _, name = line.rstrip("\n").partition(" ")
        if name == "名詞,一般,*,*,*,*,*":
            return number
    raise ValueError("id.def に「名詞,一般」がない")


def normalize(word):
    return unicodedata.normalize("NFKC", word).replace("~", "〜")


def valid_word(word):
    """表記に、制御の字や、ふつうの空白以外の空白の類がないこと。空白は語の途中にだけ許す。"""
    if word != word.strip(" "):
        return False
    return all(c == " " or unicodedata.category(c)[0] not in "CZ" for c in word)


def added_cost(cost):
    return min(COST_BASE + cost // COST_DIVISOR, COST_MAX)


def added_lines(base_lines, source_lines, pos_id):
    """もとの辞書（base_lines）にない語を、足す行にして返す。読みと表記の順に並べる。

    同じ読みと表記の語は、コストがいちばん小さいものを残す。形式の合わない行と、
    読みや表記に使えない字のある行は捨てる。
    """
    base = set()
    for line in base_lines:
        columns = line.rstrip("\n").split("\t")
        if len(columns) == 5:
            base.add((columns[0], normalize(columns[4])))
    costs = {}
    for line in source_lines:
        columns = line.rstrip("\n").split("\t")
        if len(columns) != 5 or not READING.fullmatch(columns[0]):
            continue
        if not (columns[3].isascii() and columns[3].isdigit()):
            continue
        word = normalize(columns[4])
        if not MIN_LENGTH <= len(word) <= MAX_LENGTH or not valid_word(word):
            continue
        key = (columns[0], word)
        if key in base:
            continue
        cost = int(columns[3])
        if key not in costs or cost < costs[key]:
            costs[key] = cost
    return [
        f"{reading}\t{pos_id}\t{pos_id}\t{added_cost(cost)}\t{word}\n"
        for (reading, word), cost in sorted(costs.items())
    ]


def read_lines(path):
    opener = bz2.open if path.endswith(".bz2") else open
    with opener(path, "rt", encoding="utf-8") as f:
        return f.readlines()


def main():
    if not os.path.isdir(os.path.join(MOZC, "src")):
        sys.exit("先に scripts/fetch_deps.sh を実行する")
    # 前に足した分を捨てて、取得したときの内容に戻す。
    subprocess.run(["git", "-C", MOZC, "checkout", "-q", "--", TARGET], check=True)
    directory = os.path.join(MOZC, DICTIONARY_DIR)
    base = []
    for path in sorted(glob.glob(os.path.join(directory, "dictionary0*.txt"))):
        base += read_lines(path)
    sources = []
    for name in SOURCES:
        sources += read_lines(os.path.join(ROOT, "third_party", "ut", f"mozcdic-ut-{name}.txt.bz2"))
    lines = added_lines(base, sources, noun_id(read_lines(os.path.join(directory, "id.def"))))
    if not lines:
        sys.exit("足す語が 1 つもない")
    with open(os.path.join(MOZC, TARGET), "a", encoding="utf-8") as f:
        f.writelines(lines)
    print(f"辞書に {len(lines)} 語を足した")


if __name__ == "__main__":
    main()
