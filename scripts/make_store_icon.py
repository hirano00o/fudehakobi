#!/usr/bin/env python3
"""ストアに載せるアイコン（512×512 の PNG、RGBA 各 8 ビット）を、ランチャーアイコンの定義から作る。

    python3 scripts/make_store_icon.py            # docs/store/icon-512.png を作る
    python3 scripts/make_store_icon.py --check    # いまある PNG が、定義から作ったものと同じかを確かめる

読むもの: app/src/main/res/mipmap-anydpi/ic_launcher.xml が指す前景（vector）と背景の色。
絵柄をここに写さず、定義を読んで描くので、ランチャーアイコンを変えたら、作り直せば同じ絵柄になる。

adaptive icon は 108dp 四方で、ランチャーが見せるのは中央の 72dp 四方（それを丸や角丸に切り抜く）。
ここでは、その中央の 72dp 四方を、切り抜かずに正方形のまま 512 px に描く。角は丸めず、透明な所も作らない。

標準ライブラリだけで動く。描けるのは、このアイコンが使っている範囲だけ:
単色の背景、fillColor（#RRGGBB か #AARRGGBB）だけの path、pathData の M L H V C Z A（小文字も）。
ほかの指定（線、グラデーション、group の変形、fillType など）があれば、描かずに失敗する。
"""

import argparse
import math
import pathlib
import re
import struct
import sys
import xml.etree.ElementTree as ET
import zlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
ICON = RES / "mipmap-anydpi/ic_launcher.xml"
OUTPUT = ROOT / "docs/store/icon-512.png"

ANDROID = "{http://schemas.android.com/apk/res/android}"
SIZE = 512
ICON_DP = 108.0  # adaptive icon の全体
VISIBLE_DP = 72.0  # ランチャーが見せる中央の範囲
SUBROWS = 8  # 1 px を縦に分ける数。横は、線が通る位置から面積を計算する
CURVE_STEPS = 48  # 曲線 1 本を折れ線にするときの分割の数
PATH_ATTRIBUTES = {ANDROID + "fillColor", ANDROID + "pathData"}
VECTOR_ATTRIBUTES = {ANDROID + n for n in ("width", "height", "viewportWidth", "viewportHeight")}


class Unsupported(Exception):
    """この道具では正しく描けない定義。"""


def parse_color(text):
    """#RRGGBB か #AARRGGBB を (r, g, b, a) にする。"""
    m = re.fullmatch(r"#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})", text.strip())
    if not m:
        raise Unsupported(f"色の書き方に対応していない: {text}")
    h = m.group(1)
    if len(h) == 6:
        h = "FF" + h
    a, r, g, b = (int(h[i:i + 2], 16) for i in (0, 2, 4, 6))
    return r, g, b, a


def resource_file(reference, kind):
    """@drawable/名前 を、ファイルのパスにする。"""
    prefix = f"@{kind}/"
    if not reference.startswith(prefix):
        raise Unsupported(f"{kind} の参照ではない: {reference}")
    return RES / kind / (reference[len(prefix):] + ".xml")


def background_color(reference):
    """@color/名前 を、res/values/ の定義から引く。"""
    if not reference.startswith("@color/"):
        raise Unsupported(f"背景が単色ではない: {reference}")
    name = reference[len("@color/"):]
    for path in sorted((RES / "values").glob("*.xml")):
        for node in ET.parse(path).getroot().iter("color"):
            if node.get("name") == name:
                return parse_color(node.text or "")
    raise Unsupported(f"色の定義がない: {reference}")


def arc_points(x0, y0, rx, ry, rotation, large, sweep, x1, y1):
    """楕円の弧（SVG の A と同じ決まり）を、折れ線の点の並びにする。始点は含めない。"""
    if rx == 0 or ry == 0 or (x0 == x1 and y0 == y1):
        return [(x1, y1)]
    rx, ry = abs(rx), abs(ry)
    phi = math.radians(rotation)
    cos_phi, sin_phi = math.cos(phi), math.sin(phi)
    dx, dy = (x0 - x1) / 2, (y0 - y1) / 2
    xp, yp = cos_phi * dx + sin_phi * dy, -sin_phi * dx + cos_phi * dy
    scale = xp * xp / (rx * rx) + yp * yp / (ry * ry)
    if scale > 1:
        rx, ry = rx * math.sqrt(scale), ry * math.sqrt(scale)
    numerator = rx * rx * ry * ry - rx * rx * yp * yp - ry * ry * xp * xp
    denominator = rx * rx * yp * yp + ry * ry * xp * xp
    k = math.sqrt(max(0.0, numerator / denominator))
    if large == sweep:
        k = -k
    cxp, cyp = k * rx * yp / ry, -k * ry * xp / rx
    cx = cos_phi * cxp - sin_phi * cyp + (x0 + x1) / 2
    cy = sin_phi * cxp + cos_phi * cyp + (y0 + y1) / 2
    start = math.atan2((yp - cyp) / ry, (xp - cxp) / rx)
    end = math.atan2((-yp - cyp) / ry, (-xp - cxp) / rx)
    delta = end - start
    if sweep and delta < 0:
        delta += 2 * math.pi
    elif not sweep and delta > 0:
        delta -= 2 * math.pi
    points = []
    for i in range(1, CURVE_STEPS + 1):
        t = start + delta * i / CURVE_STEPS
        ex, ey = rx * math.cos(t), ry * math.sin(t)
        points.append((cos_phi * ex - sin_phi * ey + cx, sin_phi * ex + cos_phi * ey + cy))
    points[-1] = (x1, y1)
    return points


ARGUMENT_COUNT = {"M": 2, "L": 2, "H": 1, "V": 1, "C": 6, "A": 7, "Z": 0}


def flatten(path_data):
    """pathData を、閉じた折れ線（点の並び）の一覧にする。塗りに使うので、開いた線も閉じたものとして扱う。"""
    tokens = re.findall(r"[A-Za-z]|[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?", path_data)
    leftover = re.sub(r"[A-Za-z]|[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?|[\s,]", "", path_data)
    if leftover:
        raise Unsupported(f"pathData を読めない: {leftover!r}")
    polygons, current = [], []
    x = y = start_x = start_y = 0.0
    i, command = 0, None
    while i < len(tokens):
        if tokens[i].isalpha():
            command = tokens[i]
            i += 1
        elif command is None or command in "Zz":
            raise Unsupported("pathData が命令で始まっていない")
        upper = command.upper()
        if upper not in ARGUMENT_COUNT:
            raise Unsupported(f"pathData の命令 {command} に対応していない")
        count = ARGUMENT_COUNT[upper]
        if i + count > len(tokens) or any(t.isalpha() for t in tokens[i:i + count]):
            raise Unsupported(f"pathData の命令 {command} の数値が足りない")
        a = [float(t) for t in tokens[i:i + count]]
        i += count
        relative = command.islower()
        ox, oy = (x, y) if relative else (0.0, 0.0)
        if upper == "M":
            if current:
                polygons.append(current)
            x, y = a[0] + ox, a[1] + oy
            start_x, start_y = x, y
            current = [(x, y)]
            command = "l" if relative else "L"  # M に続く数値は、L として読む決まり
        elif upper == "L":
            x, y = a[0] + ox, a[1] + oy
            current.append((x, y))
        elif upper == "H":
            x = a[0] + ox
            current.append((x, y))
        elif upper == "V":
            y = a[0] + oy
            current.append((x, y))
        elif upper == "C":
            p = [(x, y)] + [(a[j] + ox, a[j + 1] + oy) for j in (0, 2, 4)]
            for step in range(1, CURVE_STEPS + 1):
                t = step / CURVE_STEPS
                u = 1 - t
                w = (u * u * u, 3 * u * u * t, 3 * u * t * t, t * t * t)
                current.append((sum(w[j] * p[j][0] for j in range(4)), sum(w[j] * p[j][1] for j in range(4))))
            x, y = p[3]
        elif upper == "A":
            if a[3] not in (0, 1) or a[4] not in (0, 1):
                raise Unsupported("pathData の A の旗が 0 か 1 ではない")
            end = (a[5] + ox, a[6] + oy)
            current.extend(arc_points(x, y, a[0], a[1], a[2], bool(a[3]), bool(a[4]), *end))
            x, y = end
        else:  # Z
            x, y = start_x, start_y
            if current:
                polygons.append(current)
            current = [(x, y)]
    if len(current) > 1:
        polygons.append(current)
    return [p for p in polygons if len(p) > 2]


def coverage(polygons, to_pixel):
    """折れ線で囲まれた所（巻き数が 0 でない所。Android の既定）が、各 px を覆う割合（0〜1）。"""
    edges = []
    for polygon in polygons:
        points = [to_pixel(px, py) for px, py in polygon]
        for (x0, y0), (x1, y1) in zip(points, points[1:] + points[:1]):
            if y0 != y1:
                edges.append((x0, y0, x1, y1))
    cover = [[0.0] * SIZE for _ in range(SIZE)]
    weight = 1.0 / SUBROWS
    for row in range(SIZE * SUBROWS):
        sample_y = (row + 0.5) / SUBROWS
        crossings = []
        for x0, y0, x1, y1 in edges:
            if (y0 <= sample_y < y1) or (y1 <= sample_y < y0):
                crossings.append((x0 + (sample_y - y0) * (x1 - x0) / (y1 - y0), 1 if y1 > y0 else -1))
        crossings.sort()
        line = cover[row // SUBROWS]
        winding = 0
        for (left, direction), (right, _) in zip(crossings, crossings[1:]):
            winding += direction
            if winding == 0:
                continue
            left, right = max(0.0, left), min(float(SIZE), right)
            for px in range(int(left), min(SIZE, int(math.ceil(right)))):
                line[px] += weight * max(0.0, min(right, px + 1) - max(left, px))
    return cover


def render():
    """定義を読み、SIZE×SIZE の RGBA の並び（bytes）を返す。"""
    icon = ET.parse(ICON).getroot()
    if icon.tag != "adaptive-icon":
        raise Unsupported("ランチャーアイコンが adaptive-icon ではない")
    background = icon.find("background")
    foreground = icon.find("foreground")
    if background is None or foreground is None:
        raise Unsupported("adaptive-icon に background か foreground がない")
    red, green, blue, alpha = background_color(background.get(ANDROID + "drawable", ""))
    if alpha != 255:
        raise Unsupported("背景の色が透けている")
    vector = ET.parse(resource_file(foreground.get(ANDROID + "drawable", ""), "drawable")).getroot()
    if vector.tag != "vector" or set(vector.attrib) - VECTOR_ATTRIBUTES:
        raise Unsupported("前景が、対応している形の vector ではない")
    width = float(vector.get(ANDROID + "viewportWidth", "0"))
    height = float(vector.get(ANDROID + "viewportHeight", "0"))
    if width <= 0 or width != height:
        raise Unsupported("前景の viewport が正方形ではない")
    # viewport の全体が 108dp。中央の 72dp が、画像の全体になるように写す。
    scale = SIZE / (width * VISIBLE_DP / ICON_DP)
    offset = width * (ICON_DP - VISIBLE_DP) / ICON_DP / 2

    def to_pixel(px, py):
        return (px - offset) * scale, (py - offset) * scale

    pixels = [[[float(red), float(green), float(blue)] for _ in range(SIZE)] for _ in range(SIZE)]
    for node in vector:
        if node.tag != "path" or set(node.attrib) != PATH_ATTRIBUTES:
            raise Unsupported(f"前景に、対応していない要素か属性がある: {node.tag} {sorted(node.attrib)}")
        color = parse_color(node.get(ANDROID + "fillColor"))
        cover = coverage(flatten(node.get(ANDROID + "pathData")), to_pixel)
        for y in range(SIZE):
            for x in range(SIZE):
                amount = min(1.0, cover[y][x]) * color[3] / 255
                if amount > 0:
                    pixel = pixels[y][x]
                    for channel in range(3):
                        pixel[channel] += (color[channel] - pixel[channel]) * amount
    data = bytearray()
    for line in pixels:
        for pixel in line:
            data += bytes(min(255, max(0, int(value + 0.5))) for value in pixel) + b"\xff"
    return bytes(data)


def chunk(kind, body):
    return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))


def encode_png(rgba):
    """RGBA 各 8 ビット（色の種類 6）の PNG にする。各行のフィルターは 0（なし）。"""
    rows = b"".join(b"\x00" + rgba[y * SIZE * 4:(y + 1) * SIZE * 4] for y in range(SIZE))
    header = struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b"")


def decode_png(data):
    """encode_png が作った形の PNG から、RGBA の並びを取り出す。ほかの形なら None。"""
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    position, header, body = 8, None, b""
    while position + 8 <= len(data):
        length, kind = struct.unpack(">I4s", data[position:position + 8])
        content = data[position + 8:position + 8 + length]
        if kind == b"IHDR":
            header = content
        elif kind == b"IDAT":
            body += content
        position += 12 + length
    if header != struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0):
        return None
    try:
        rows = zlib.decompress(body)
    except zlib.error:
        return None
    stride = SIZE * 4 + 1
    if len(rows) != stride * SIZE or any(rows[y * stride] != 0 for y in range(SIZE)):
        return None
    return b"".join(rows[y * stride + 1:(y + 1) * stride] for y in range(SIZE))


def main():
    parser = argparse.ArgumentParser(description="ストアに載せるアイコンを、ランチャーアイコンの定義から作る。")
    parser.add_argument("--check", action="store_true", help="作らずに、いまある PNG が定義と合っているかを確かめる")
    parser.add_argument("--output", type=pathlib.Path, default=OUTPUT)
    args = parser.parse_args()
    try:
        rgba = render()
    except (Unsupported, OSError, ET.ParseError, ValueError) as error:
        print(f"アイコンを描けない: {error}", file=sys.stderr)
        return 1
    if not args.check:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_bytes(encode_png(rgba))
        print(f"{args.output} を作った（{SIZE}×{SIZE}、RGBA 各 8 ビット）")
        return 0
    try:
        existing = decode_png(args.output.read_bytes())
    except OSError as error:
        print(f"{args.output} を読めない: {error}", file=sys.stderr)
        return 1
    # 三角関数の端数が環境で違っても通るように、各色 1 段階までの差は同じとみなす。
    if existing is None or any(abs(a - b) > 1 for a, b in zip(existing, rgba)):
        print(
            f"{args.output} が、ランチャーアイコンの定義から作ったものと違う。"
            "scripts/make_store_icon.py で作り直す",
            file=sys.stderr,
        )
        return 1
    print("ストアのアイコンは、ランチャーアイコンの定義と合っている")
    return 0


if __name__ == "__main__":
    sys.exit(main())
