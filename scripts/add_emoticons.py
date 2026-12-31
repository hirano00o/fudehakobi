#!/usr/bin/env python3
"""自作の顔文字の一覧（data/emoticons.tsv）を、ビルドの前に Mozc の顔文字データへ足す。

Mozc のコードとビルドの定義は変えない。取得済みの顔文字データ（emoticon.tsv）を元に戻してから、
末尾に行を足す。何度実行しても同じ結果になる。足した顔文字は、書いた読みのほか、「かおもじ」でも候補に出る。

使い方: scripts/add_emoticons.py
"""

import os
import re
import subprocess
import sys
import unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MOZC = os.path.join(ROOT, "third_party", "mozc")
TARGET = os.path.join("src", "data", "emoticon", "emoticon.tsv")
SOURCE = os.path.join(ROOT, "data", "emoticons.tsv")
# 読みに使える字。ひらがなと長音だけ。
READING = re.compile(r"[\u3041-\u3096\u30fc]+")


def valid_emoticon(emoticon):
    """制御の字や、ふつうの空白以外の空白の類がないこと。空白は途中にだけ許す。"""
    if not emoticon or emoticon != emoticon.strip(" "):
        return False
    return all(c == " " or unicodedata.category(c)[0] not in "CZ" for c in emoticon)


def added_lines(base_lines, source_lines):
    """一覧（source_lines）を、Mozc の顔文字データに足す行にして返す。誤りがあれば ValueError。

    一覧は手で書くので、黙って捨てずに、形式の誤りと重複を知らせる。
    """
    seen = {line.split("\t")[0] for line in base_lines}
    lines = []
    for number, line in enumerate(source_lines, 1):
        line = line.rstrip("\n")
        if not line or line.startswith("# "):
            continue
        columns = line.split("\t")
        if len(columns) != 2:
            raise ValueError(f"{number} 行目: 列が 2 つではない")
        emoticon, readings = columns[0], columns[1].split(" ")
        if not valid_emoticon(emoticon):
            raise ValueError(f"{number} 行目: 顔文字に使えない字がある")
        if not all(READING.fullmatch(reading) for reading in readings):
            raise ValueError(f"{number} 行目: 読みは、ひらがなと長音を、空白 1 つで区切って書く")
        if emoticon in seen:
            raise ValueError(f"{number} 行目: すでにある顔文字")
        seen.add(emoticon)
        lines.append(f"{emoticon}\t{' '.join(readings)}\n")
    return lines


def read_lines(path):
    with open(path, encoding="utf-8") as f:
        return f.readlines()


def main():
    if not os.path.isdir(os.path.join(MOZC, "src")):
        sys.exit("先に scripts/fetch_deps.sh を実行する")
    # 前に足した分を捨てて、取得したときの内容に戻す。
    subprocess.run(["git", "-C", MOZC, "checkout", "-q", "--", TARGET], check=True)
    lines = added_lines(read_lines(os.path.join(MOZC, TARGET)), read_lines(SOURCE))
    if not lines:
        sys.exit("足す顔文字が 1 つもない")
    with open(os.path.join(MOZC, TARGET), "a", encoding="utf-8") as f:
        f.writelines(lines)
    print(f"顔文字を {len(lines)} 個足した")


if __name__ == "__main__":
    main()
