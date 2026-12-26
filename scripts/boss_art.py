#!/usr/bin/env python3
"""Draws every texture of the bosses in Mineheim Wilds, their helpers, spells and spoils.

The boxes and their places on each sheet are read from the Java models, so a model is changed there
and painted here. Colours follow vanilla blocks and mobs. Needs numpy and Pillow. Run it from
anywhere:

    python3 scripts/boss_art.py
"""

import json
import re
import zlib
from pathlib import Path

import numpy as np
from PIL import Image

WILDS = Path(__file__).resolve().parent.parent / "wilds/src/main"
MODELS = WILDS / "java/dev/cjber/mineheimwilds/client/boss"
ASSETS = WILDS / "resources/assets/mineheim_wilds"

SIDES = ("right", "front", "left", "back")


def ramp(*colours):
    """A palette from dark to light."""
    return [tuple(int(c[i : i + 2], 16) for i in (0, 2, 4)) for c in colours]


ELK = ramp("2a1c13", "3a281b", "4a3423", "5b412c", "6d5038")
RUFF = ramp("5c5348", "786d5f", "948877", "b0a491", "cbc0ab")
BONE = ramp("8a7a5c", "a8976f", "c4b48a", "dacda6", "ece3c6")
HOOF = ramp("17120f", "221b16", "2e251e")
GOLD = ramp("7a4d12", "a8701c", "d49a2c", "f0c04a", "fbe58a")
MOSS = ramp("333f1a", "43521f", "566827", "6b7f31", "82963e")
BARK = ramp("1c140d", "2a1e13", "38291a", "473523", "57432d")
ROOT = ramp("33271a", "463624", "5a4730", "6f593d", "866e4d")
LEAF = ramp("1c2a12", "27391a", "324a20", "3f5c28", "507133")
TOAD = ramp("262b17", "343c1f", "444e28", "566233", "6a7740")
BELLY = ramp("5e5c3a", "76734a", "8e8a5b", "a6a16e", "bbb684")
IRON = ramp("2c2b2d", "424144", "5c5b5f", "7a797d", "9b9a9d")
RUST = ramp("33241d", "4c3327", "6a4430", "87583b", "a5714b")
SNOW = ramp("8b98a8", "a9b6c4", "c6d1dc", "dfe7ee", "f4f8fb")
WOLF = ramp("4a5564", "5f6c7d", "778698", "92a1b2", "adbac8")
ICE = ramp("4f86c6", "6fa6de", "93c3ee", "bbdef8", "e6f6ff")
CHAR = ramp("141214", "1f1c1e", "2b2729", "393436", "4a4446")
FIRE = ramp("8a1f08", "c43a0a", "ee6a14", "fb9d2c", "ffd45e", "fff3b8")
SLUDGE = ramp("2f3a14", "435319", "5b7020", "78902c", "9ab23f")
MOUTH = ramp("1a0d0c", "2c1414", "431d1b")

SPARK = (176, 232, 255)
AMBER = (255, 170, 48)
BOG_LIGHT = (222, 240, 96)
FROST = (150, 220, 255)


def smooth(rng, w, h, sx, sy):
    """Noise in soft patches of about sx by sy pixels, from 0 to 1, which wraps from side to side."""
    gw, gh = max(1, round(w / sx)), max(2, round(h / sy) + 1)
    grid = rng.random((gh, gw))
    x, y = (np.arange(w) + 0.5) / w * gw, np.arange(h) / max(1, h) * (gh - 1)
    x0, y0 = np.floor(x).astype(int), np.floor(y).astype(int)
    fx, fy = x - x0, (y - y0)[:, None]
    x1, y1 = (x0 + 1) % gw, np.minimum(y0 + 1, gh - 1)
    x0 %= gw
    top = grid[y0][:, x0] * (1 - fx) + grid[y0][:, x1] * fx
    low = grid[y1][:, x0] * (1 - fx) + grid[y1][:, x1] * fx
    return top * (1 - fy) + low * fy


def tones(rng, w, h, style):
    """How light each pixel of a surface is, from 0 to 1."""
    grain = rng.random((h, w))
    if style == "fur":
        return 0.2 + 0.35 * smooth(rng, w, h, 1.2, 3) + 0.3 * smooth(rng, w, h, 4, 5) + 0.15 * grain
    if style == "mane":
        return 0.05 + 0.65 * smooth(rng, w, h, 1.3, 6) + 0.2 * smooth(rng, w, h, 3, 4) + 0.1 * grain
    if style == "bark":
        ridge = smooth(rng, w, h, 1.6, 9)
        return 0.05 + 0.75 * ridge + 0.15 * smooth(rng, w, h, 5, 4) + 0.1 * grain
    if style == "stone":
        return 0.1 + 0.5 * smooth(rng, w, h, 3, 3) + 0.3 * grain
    if style == "skin":
        return 0.15 + 0.6 * smooth(rng, w, h, 3, 3) + 0.15 * grain
    if style == "bone":
        return 0.35 + 0.35 * smooth(rng, w, h, 2, 4) + 0.15 * grain
    if style == "metal":
        return 0.4 + 0.2 * smooth(rng, w, h, 4, 3) + 0.12 * grain
    if style == "ice":
        slope = np.add.outer(np.arange(h), np.arange(w)) % 7 / 7
        return 0.35 + 0.45 * slope + 0.15 * grain
    if style == "leaf":
        return 0.1 + 0.4 * smooth(rng, w, h, 3, 3) + 0.5 * grain
    raise ValueError(style)


class Sheet:
    """One entity texture, with a second one for what glows in the dark."""

    def __init__(self, name, java=None):
        self.name = name
        source = (MODELS / ((java or name.title()) + "Model.java")).read_text()
        self.size = tuple(
            int(n) for n in re.search(r"LayerDefinition\.create\(\s*\w+,\s*(\d+),\s*(\d+)", source).groups()
        )
        self.boxes = {}
        chunks = re.split(r"addOrReplaceChild\(", source)[1:]
        for chunk in chunks:
            part = re.match(r'\s*"(\w+)"', chunk).group(1)
            found = re.findall(r"\.texOffs\(([^)]*)\)\s*\.addBox\(([^)]*)\)", chunk)
            for i, (offset, box) in enumerate(found):
                u, v = (int(n) for n in offset.split(","))
                w, h, d = (int(float(n.strip().rstrip("F"))) for n in box.split(",")[3:])
                self.boxes[part, i] = (u, v, w, h, d)
        self.pixels = np.zeros((self.size[1], self.size[0], 4), np.uint8)
        self.light = np.zeros_like(self.pixels)

    def rng(self, *key):
        return np.random.default_rng(zlib.crc32(repr((self.name, *key)).encode()))

    def faces(self, part, i=0):
        """Where each face of a box lies on the sheet: x, y, width, height."""
        u, v, w, h, d = self.boxes[part, i]
        return {
            "top": (u + d, v, w, d),
            "bottom": (u + d + w, v, w, d),
            "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h),
            "back": (u + 2 * d + w, v + d, w, h),
        }

    def put(self, x, y, colour, glow=None):
        self.pixels[y, x] = (*colour, 255)
        if glow:
            self.light[y, x] = (*(glow if isinstance(glow, tuple) else colour), 255)

    def cover(self, part, palette, style, i=0, fade=0.25, lift=0.0):
        """Paints a whole box in one material, lit a little from above as vanilla mobs are."""
        faces = self.faces(part, i)
        _, _, w, h, d = self.boxes[part, i]
        rng = self.rng(part, i)
        around = tones(rng, 2 * (w + d), h, style) if h and w + d else None
        if around is not None:
            around = around + lift + fade * (0.4 - np.linspace(0, 1, h)[:, None])
        at = 0
        for side in SIDES:
            x, y, fw, fh = faces[side]
            if fw and fh:
                self.tint(x, y, around[:, at : at + fw], palette)
            at += fw
        for side, shift in (("top", 0.12), ("bottom", -0.25)):
            x, y, fw, fh = faces[side]
            if fw and fh:
                self.tint(x, y, tones(rng, fw, fh, style) + lift + shift, palette)

    def tint(self, x, y, light, palette):
        h, w = light.shape
        index = np.clip((light * len(palette)).astype(int), 0, len(palette) - 1)
        self.pixels[y : y + h, x : x + w, :3] = np.array(palette)[index]
        self.pixels[y : y + h, x : x + w, 3] = 255

    def fringe(self, part, i=0, depth=3, top=False, sides=SIDES):
        """Cuts the lower edge of a box into strands."""
        rng = self.rng(part, i, "fringe")
        for side in sides:
            x, y, w, h = self.faces(part, i)[side]
            cut = 0
            for col in range(w):
                if col % 2 == 0 or rng.random() < 0.3:
                    cut = int(rng.integers(0, depth + 1))
                if cut:
                    rows = slice(y, y + cut) if top else slice(y + h - cut, y + h)
                    self.pixels[rows, x + col] = 0
                    self.light[rows, x + col] = 0

    def clear(self, part, side, i=0):
        x, y, w, h = self.faces(part, i)[side]
        self.pixels[y : y + h, x : x + w] = 0
        self.light[y : y + h, x : x + w] = 0

    def holes(self, part, i=0, share=0.2):
        """Lets light through leaves."""
        rng = self.rng(part, i, "holes")
        for x, y, w, h in self.faces(part, i).values():
            mask = rng.random((h, w)) < share
            self.pixels[y : y + h, x : x + w][mask] = 0

    def draw(self, part, side, rows, key, i=0, at=(0, 0)):
        """Draws a picture made of letters on a face. A letter stands for a colour, or a colour and
        its glow. A dot leaves the pixel alone."""
        x, y, w, h = self.faces(part, i)[side]
        for r, row in enumerate(rows):
            for c, letter in enumerate(row):
                px, py = at[0] + c, at[1] + r
                if letter in ". " or not (0 <= px < w and 0 <= py < h):
                    continue
                colour = key[letter]
                glows = len(colour) == 2
                self.put(x + px, y + py, colour[0] if glows else colour, colour[1] if glows else None)

    def draw_sides(self, part, rows, key, i=0, at=(0, 0)):
        """Draws the same picture on both sides, facing forwards on each. It is written for the
        right side, where forwards is to the right."""
        self.draw(part, "right", rows, key, i, at)
        d = self.faces(part, i)["left"][2]
        width = max(len(row) for row in rows)
        turned = [row.ljust(width, ".")[::-1] for row in rows]
        self.draw(part, "left", turned, key, i, (d - at[0] - width, at[1]))

    def cracks(self, part, count, length, i=0, sides=SIDES, colours=None):
        """Lets the fire inside shine through."""
        core, rim = colours or (FIRE[4], FIRE[2])
        rng = self.rng(part, i, "cracks")
        faces = self.faces(part, i)
        for _ in range(count):
            x, y, w, h = faces[sides[int(rng.integers(len(sides)))]]
            if w < 3 or h < 3:
                continue
            cx, cy = int(rng.integers(1, w - 1)), int(rng.integers(0, h))
            step = 1 if cy < h / 2 else -1
            for n in range(length):
                self.put(x + cx, y + cy, core if n % 4 else rim, True)
                if rng.random() < 0.55:
                    cy += step
                else:
                    cx += int(rng.choice((-1, 1)))
                if not (0 <= cx < w and 0 <= cy < h):
                    break

    def band(self, part, row, height, palette, i=0):
        """A metal band around a box: light above, dark below."""
        rng = self.rng(part, i, "band")
        for side in SIDES:
            x, y, w, _ = self.faces(part, i)[side]
            for r in range(height):
                tone = len(palette) - 2 - round(r / max(1, height - 1) * 2)
                for c in range(w):
                    self.put(x + c, y + row + r, palette[max(0, tone - int(rng.random() < 0.2))])

    def plate(self, part, palette, i=0):
        """Forged metal with a light upper edge, a dark lower one and rivets in the corners."""
        self.cover(part, palette, "metal", i, fade=0.2)
        for side in (*SIDES, "top"):
            x, y, w, h = self.faces(part, i)[side]
            if w < 3 or h < 3:
                continue
            for c in range(w):
                self.put(x + c, y, palette[4])
                self.put(x + c, y + h - 1, palette[0])
            if w > 5 and h > 4:
                for c in (1, w - 2):
                    self.put(x + c, y + 2, palette[4])
                    self.put(x + c, y + 3, palette[0])

    def save(self, glow=True):
        folder = ASSETS / "textures/entity/boss"
        folder.mkdir(parents=True, exist_ok=True)
        Image.fromarray(self.pixels).save(folder / (self.name + ".png"), optimize=True)
        if glow and self.light.any():
            Image.fromarray(self.light).save(folder / (self.name + "_glow.png"), optimize=True)


def skovhorn():
    s = Sheet("skovhorn")
    s.cover("body", ELK, "fur", fade=0.45)
    s.cover("body", MOSS, "leaf", 1)
    s.fringe("body", 1, 1)
    s.cover("mane", RUFF, "mane", fade=0.5)
    s.fringe("mane", depth=4)
    s.cover("neck", RUFF, "mane", fade=0.2, lift=-0.1)
    s.cover("tail", RUFF, "fur", lift=0.15)
    s.fringe("tail", depth=2)
    s.cover("head", ELK, "fur", lift=0.1)
    s.cover("head", ELK, "fur", 1, lift=0.25)
    s.band("head", 1, 2, GOLD)
    s.draw("head", "top", ["GggggggG"] * 1, {"G": GOLD[3], "g": GOLD[2]}, at=(0, 7))
    eye = {"o": (SPARK, SPARK), "w": ((235, 250, 255), (235, 250, 255)), "k": ELK[0]}
    s.draw_sides("head", ["kkkk", "kwok", ".kk."], eye, at=(5, 3))
    s.draw("head", "front", ["kk....kk", "ok....ko"], eye, at=(0, 2))
    s.draw("head", "front", ["gwwg"], {"g": GOLD[4], "w": (SPARK, SPARK)}, at=(2, 1))
    s.draw("head", "front", ["k....k", "kk..kk", "......", ".kkkk."], {"k": HOOF[0]}, 1, (0, 1))
    s.draw_sides("head", ["......k", ".......", "kkkkkk."], {"k": ELK[0]}, 1, (0, 1))
    s.cover("beard", RUFF, "mane", lift=0.1)
    s.fringe("beard", depth=3)
    s.cover("right_ear", ELK, "fur", lift=0.1)
    s.draw("right_ear", "front", [".rrrr"], {"r": RUFF[1]}, at=(0, 1))
    for part in ("antler", "beam", "brow_tine", "low_tine", "high_tine", "inner_tine"):
        s.cover("right_" + part, BONE, "bone", fade=-0.35)
    rune = {"o": (SPARK, SPARK)}
    for part, rows in (
        ("right_antler", ["o", ".", "o", "o", ".", "o", ".", "o"]),
        ("right_beam", ["o", "o", ".", "o", ".", "o", "o", ".", "o", ".", "o"]),
    ):
        for side in SIDES:
            s.draw(part, side, rows, rune, at=(1, 3))
    s.cover("right_front_leg", ELK, "fur", fade=0.4)
    s.cover("right_hind_leg", ELK, "fur", fade=0.4)
    for leg in ("front", "hind"):
        s.cover("right_%s_shin" % leg, ELK, "fur", fade=0.3, lift=-0.12)
        s.cover("right_%s_shin" % leg, HOOF, "stone", 1, lift=0.15)
    s.save()


def rotvid():
    s = Sheet("rotvid")
    s.cover("body", BARK, "bark")
    s.cover("chest", BARK, "bark", fade=0.1, lift=0.05)
    s.cover("brow", BARK, "bark", lift=0.2)
    s.cover("brow", BARK, "bark", 1, lift=0.25)
    s.fringe("brow", 0, 1)
    hollow = {
        "k": (12, 8, 5),
        "b": BARK[0],
        "o": (AMBER, AMBER),
        "w": ((255, 226, 140), (255, 226, 140)),
    }
    s.draw(
        "chest",
        "front",
        [
            ".bbbbbb......bbbbbb.",
            ".bkkkkkb....bkkkkkb.",
            ".bkowokb....bkowokb.",
            ".bkkookb....bkookkb.",
            "..bkkkb......bkkkb..",
            "...bbb........bbb...",
        ],
        hollow,
        at=(0, 7),
    )
    s.draw("chest", "front", ["kkkkkkkkkk", "kkokkkkokk", ".kkkkkkkk."], hollow, at=(5, 16))
    sap = (AMBER, (214, 112, 24))
    s.cracks("body", 5, 9, colours=sap)
    s.cracks("chest", 4, 8, sides=("right", "left", "back"), colours=sap)
    s.cover("beard", MOSS, "mane", fade=0.35, lift=-0.05)
    s.fringe("beard", depth=8)
    for i in range(2):
        s.cover("crown", LEAF, "leaf", i, fade=0.35)
        s.holes("crown", i, 0.16)
        s.fringe("crown", i, 3)
    s.cover("right_bough", BARK, "bark", lift=0.1)
    s.cover("right_twig", BARK, "bark", lift=0.1)
    s.cover("right_arm", BARK, "bark", lift=0.08)
    s.cover("right_forearm", BARK, "bark", fade=0.15, lift=0.12)
    x, y, w, h = s.faces("right_arm")["top"]
    s.tint(x, y, tones(s.rng("moss"), w, h, "leaf"), MOSS)
    x, y, w, h = s.faces("chest")["top"]
    s.tint(x, y, tones(s.rng("moss"), w, h, "leaf"), MOSS)
    moss = {"m": MOSS[2], "M": MOSS[3], "d": MOSS[1]}
    s.draw_sides("right_arm", ["MmMMmMm", "mMdmMmd", "d.m.d.m", "..d...m"], moss)
    s.draw("right_arm", "front", ["MmMmMm", "mdMm.m", ".m..d."], moss)
    s.draw("right_arm", "back", ["mMmMmM", "m.mMdm", "..d.m."], moss)
    s.draw_sides("chest", ["mMmMMmMmMmmMMmMm", "Mdm.mMd.mmd.Mmdm", "m...d...m...d..m"], moss)
    s.draw("chest", "back", ["mMmMMmMmMmmMMmMmMmMm", "Mdm.mMd.mmd.MmdmdM.m", "m...d...m...d..m..m."], moss)
    s.draw("chest", "front", ["mMmMMmMmMmmMMmMmMmMm", "Mdm.mMd.mmd.MmdmdM.m"], moss)
    for i in range(3):
        s.cover("right_fingers", ROOT, "bark", i)
        s.cover("right_roots", ROOT, "bark", i, lift=0.05)
    s.cover("right_leg", BARK, "bark", fade=-0.25)
    s.save()


def warts(s, part, i, count, sides=SIDES):
    rng = s.rng(part, i, "warts")
    faces = s.faces(part, i)
    for _ in range(count):
        x, y, w, h = faces[sides[int(rng.integers(len(sides)))]]
        if w < 5 or h < 5:
            continue
        cx, cy = x + int(rng.integers(1, w - 2)), y + int(rng.integers(1, h - 2))
        s.put(cx, cy, TOAD[4])
        s.put(cx + 1, cy, TOAD[3])
        s.put(cx, cy + 1, TOAD[1])
        s.put(cx + 1, cy + 1, TOAD[0])


def mosekong():
    s = Sheet("mosekong")
    s.cover("body", TOAD, "skin", fade=0.3)
    s.cover("body", MOSS, "leaf", 1, fade=0.3)
    s.fringe("body", 1, 3)
    x, y, w, h = s.faces("body")["front"]
    belly = tones(s.rng("belly"), w - 6, h - 5, "skin") + 0.1
    s.tint(x + 3, y + 5, belly, BELLY)
    for r in range(9, h, 4):
        for c in range(4, w - 4):
            s.put(x + c, y + r, BELLY[1])
    for c in range(4):
        # The pale skin has round corners.
        for r in range(4 - c):
            s.put(x + 3 + c, y + 5 + r, TOAD[2])
            s.put(x + w - 4 - c, y + 5 + r, TOAD[2])
    s.cover("head", TOAD, "skin", fade=0.2, lift=0.08)
    dark = {"k": MOUTH[0], "d": TOAD[0], "r": MOUTH[2]}
    s.draw("head", "front", ["d.d", "..."], dark, at=(3, 8))
    s.draw("head", "front", ["d.d", "..."], dark, at=(18, 8))
    s.draw("head", "front", ["k" * 24, "k" * 24], dark, at=(0, 11))
    s.draw_sides("head", ["......." + "k" * 10] * 2, dark, at=(0, 11))
    s.cover("jaw", BELLY, "skin", fade=0.4, lift=-0.05)
    s.draw("jaw", "front", ["k" * 26], dark)
    s.draw_sides("jaw", ["........" + "k" * 10], dark)
    s.draw("jaw", "top", ["r" * 26] * 18, dark)
    for part, count in (("body", 16), ("head", 14)):
        warts(s, part, 0, count, ("right", "left", "back"))
    warts(s, "head", 0, 7, ("top",))
    s.cover("eye", ramp("6a7a1c", "8a9c26", "b0c136", "d2de56", "ecf48c"), "skin", lift=0.1)
    glow = {
        "k": (14, 14, 6),
        "g": ((150, 176, 44), (92, 110, 26)),
        "y": (BOG_LIGHT, (190, 208, 70)),
        "w": ((250, 255, 200), (250, 255, 200)),
    }
    s.draw(
        "eye",
        "front",
        ["gggggggg", "gyyyyyyg", "gywyyyyg", "gykkkkyg", "gykkkkyg", "gyyyyyyg", "ggyyyygg", "gggggggg"],
        glow,
    )
    s.cover("lid", TOAD, "skin", lift=-0.12)
    s.cover("right_tusk", BONE, "bone", fade=-0.3)
    s.cover("weed", MOSS, "mane", fade=0.4, lift=-0.1)
    s.fringe("weed", depth=7, sides=("front", "back"))
    s.cover("iron_crown", RUST, "metal", fade=0.2)
    s.clear("iron_crown", "top")
    s.clear("iron_crown", "bottom")
    for side in SIDES:
        x, y, w, h = s.faces("iron_crown")[side]
        for c in range(w):
            # Points with gaps between them, over a solid band.
            cut = 0 if c % 4 in (1, 2) else 4
            s.pixels[y : y + cut, x + c] = 0
            s.put(x + c, y + cut, RUST[4])
            s.put(x + c, y + h - 1, RUST[0])
            s.put(x + c, y + 5, RUST[1])
        for c in range(1, w - 1, 4):
            s.put(x + c, y + 7, BOG_LIGHT, (120, 136, 40))
    s.cover("right_arm", TOAD, "skin", fade=0.3)
    s.cover("right_fist", TOAD, "skin", fade=0.35, lift=0.05)
    warts(s, "right_arm", 0, 6)
    warts(s, "right_fist", 0, 8)
    s.band("right_fist", 1, 3, RUST)
    s.draw("right_fist", "front", ["d..d..d..d.."] * 4, dark, at=(1, 13))
    s.cover("right_leg", TOAD, "skin", fade=0.2)
    s.cover("right_leg", TOAD, "skin", 1, lift=0.08)
    s.draw("right_leg", "front", ["b.d.bb.d.bb", "bbd.bbd.bbb"], {"b": BELLY[2], "d": TOAD[0]}, 1, (0, 2))
    s.save()


def isgrim():
    s = Sheet("isgrim")
    s.cover("body", WOLF, "fur", fade=0.1, lift=0.1)
    x, y, w, h = s.faces("body")["bottom"]
    s.tint(x, y, tones(s.rng("belly"), w, h, "fur"), SNOW)
    s.cover("mane", SNOW, "mane", fade=0.3, lift=0.05)
    s.fringe("mane", depth=4)
    for i in range(1, 6):
        s.cover("spike_%d" % i, ICE, "ice", fade=0.7, lift=0.05)
        for side in ("front", "back", "right", "left"):
            x, y, _, _ = s.faces("spike_%d" % i)[side]
            # A blunt point, two steps wide.
            s.pixels[y : y + 3, x] = 0
            s.pixels[y : y + 2, x + 2] = 0
        s.clear("spike_%d" % i, "top")
    s.plate("collar", IRON)
    s.draw("collar", "front", ["o"], {"o": (FROST, FROST)}, at=(2, 11))
    s.draw("collar", "front", ["o"], {"o": (FROST, FROST)}, at=(11, 11))
    link = {"l": IRON[4], "d": IRON[1]}
    for side in ("front", "back"):
        s.draw("chain", side, ["ldl", "l.l", "ldl", ".l.", ".d.", "ldl", "l.l", "ldl", ".l.", ".d.", ".l."], link)
    s.cover("head", SNOW, "fur", fade=0.2, lift=0.02)
    s.cover("head", SNOW, "fur", 1, lift=0.1)
    x, y, w, h = s.faces("head")["top"]
    s.tint(x, y, tones(s.rng("crown"), w, h, "fur"), WOLF)
    face = {
        "d": WOLF[1],
        "m": WOLF[2],
        "k": (22, 26, 34),
        "o": (FROST, FROST),
        "w": ((235, 250, 255), (235, 250, 255)),
        "s": (150, 84, 84),
    }
    s.draw(
        "head",
        "front",
        [
            "mmmmdddmmmmm",
            "mdmmdddmmdmm",
            "dddm.dd.mddd",
            "kkkd.dd.dkkk",
            "kwokd..dkowk",
            ".koo.s..ook.",
            "..kk.s..kk..",
            ".....s......",
        ],
        face,
    )
    s.draw_sides("head", ["mmmdmmdmm", "mdmmdmm.m", "m..m..m.."], face)
    s.draw("head", "front", [".kkkk.", ".kkkk.", "..kk..", "wkwwkw"], {"k": (22, 26, 34), "w": BONE[4]}, 1)
    s.draw_sides("head", ["k.w.w.w."], {"k": MOUTH[1], "w": BONE[4]}, 1, (0, 3))
    s.cover("jaw", SNOW, "fur", lift=-0.1)
    s.cover("jaw", BONE, "bone", 1, lift=0.2)
    s.draw_sides("jaw", ["w.ww."], {"w": BONE[4]}, 1)
    for side in SIDES:
        x, y, w, h = s.faces("jaw", 1)[side]
        s.pixels[y, x : x + w : 2] = 0
    s.draw("jaw", "top", ["rrrrrr"] * 9, {"r": MOUTH[2]})
    s.cover("right_ear", WOLF, "fur", lift=0.05)
    s.draw("right_ear", "front", ["....", ".rr.", ".rr.", ".rr.", ".rr."], {"r": MOUTH[2]})
    s.pixels[s.faces("right_ear")["front"][1], s.faces("right_ear")["front"][0]] = 0
    s.cover("right_cheek", SNOW, "mane", lift=0.05)
    s.fringe("right_cheek", depth=4)
    s.cover("tail", SNOW, "mane", fade=-0.4, lift=0.05)
    s.fringe("tail", depth=4)
    s.cover("right_front_leg", SNOW, "fur", fade=0.1)
    s.cover("right_hind_leg", WOLF, "fur", lift=0.15)
    for leg in ("front", "hind"):
        s.cover("right_%s_paw" % leg, SNOW, "fur", lift=0.05)
        s.cover("right_%s_paw" % leg, SNOW, "fur", 1, lift=0.12)
        s.draw("right_%s_paw" % leg, "front", ["......", "k.k.k.", "k.k.k."], {"k": (40, 46, 58)}, 1)
    s.save()


def flames(s, part, i=0, depth=6, top=True, sides=SIDES):
    """A box of living fire: white at its root, red at its tongues."""
    rng = s.rng(part, i, "flames")
    _, _, w, h, d = s.boxes[part, i]
    around = 2 * (w + d)
    wave = smooth(rng, around, h, 2.2, 5)
    heights = 1 - rng.random(around) * depth / max(h, 1)
    at = 0
    for side in SIDES:
        x, y, fw, fh = s.faces(part, i)[side]
        for c in range(fw):
            for r in range(fh):
                up = (fh - r) / fh if top else (r + 1) / fh
                if up > heights[at + c]:
                    continue
                heat = 1.05 - up * 0.85 + (wave[r, at + c] - 0.5) * 0.5
                colour = FIRE[int(np.clip(heat * len(FIRE), 0, len(FIRE) - 1))]
                s.put(x + c, y + r, colour, True)
        at += fw
    for side in ("top", "bottom"):
        x, y, fw, fh = s.faces(part, i)[side]
        s.clear(part, side, i)


def solbrand():
    s = Sheet("solbrand")
    s.cover("body", CHAR, "stone")
    s.cover("chest", CHAR, "stone", fade=0.15, lift=0.05)
    s.cracks("body", 5, 8)
    s.cracks("chest", 9, 12)
    hot = {
        "w": (FIRE[5], FIRE[5]),
        "y": (FIRE[4], FIRE[4]),
        "o": (FIRE[3], FIRE[3]),
        "r": (FIRE[2], FIRE[2]),
        "d": (FIRE[1], FIRE[0]),
    }
    s.draw(
        "chest",
        "front",
        [
            "d..................d",
            ".r.......d........r.",
            "..rd.....r......dr..",
            "....r...ror....r....",
            ".....rroyyyorrr.....",
            "......oyywyyo.......",
            "....rroywwwyorr.....",
            "...r..oyywyyo..r....",
            "..d....oyyyo....rd..",
            ".......dror.......d.",
            "........rd..........",
            "........d...........",
        ],
        hot,
        at=(2, 3),
    )
    s.plate("body", IRON, 1)
    s.draw("body", "front", [".gggg.", "ggyygg", "gywwyg", "ggyygg", ".gggg."], {"g": GOLD[2], **hot}, 1, (6, 0))
    for i in range(2):
        s.cover("skirt", RUST, "mane", i, fade=0.4, lift=-0.1)
        s.fringe("skirt", i, 3)
    s.cover("head", CHAR, "stone", fade=0.1, lift=0.08)
    s.band("head", 0, 3, IRON)
    s.draw(
        "head",
        "front",
        [
            ".kk.kiik.kk.",
            "kkkkkiikkkkk",
            "kywwkiikwwyk",
            "koyykiikyyok",
            ".kkkkiikkkk.",
            "....kiik....",
            "..d..kk..d..",
        ],
        {"k": CHAR[0], "i": IRON[3], **hot},
        at=(0, 3),
    )
    s.cracks("head", 4, 6, sides=("right", "left", "back"))
    flames(s, "beard", depth=9, top=False)
    flames(s, "hair", depth=6)
    s.plate("right_arm", IRON)
    x, y, w, h = s.faces("right_arm")["top"]
    s.tint(x, y, tones(s.rng("plate"), w, h, "metal") + 0.1, IRON)
    s.band("right_arm", 7, 2, GOLD)
    s.cover("right_arm", CHAR, "stone", 1)
    s.cracks("right_arm", 4, 6, 1)
    s.cover("right_forearm", CHAR, "stone", lift=0.05)
    s.cracks("right_forearm", 6, 9)
    s.band("right_forearm", 2, 4, IRON)
    s.cover("sword", RUST, "bark", 0, lift=-0.1)
    s.plate("sword", GOLD, 1)
    blade(s)
    s.cover("right_leg", CHAR, "stone")
    s.cracks("right_leg", 5, 7)
    s.plate("right_shin", IRON)
    for row in (9, 13):
        s.band("right_shin", row, 1, CHAR)
    s.save()


def blade(s):
    """Steel with a red hot edge, and runes along the middle."""
    faces = s.faces("sword", 2)
    rng = s.rng("blade")
    runes = ["o.o.oo.o..oo.o.", "ooo.o..oo.o.oo.", "o.o.oo..o.oo..o"]
    x, y, w, h = faces["right"]
    for c in range(w):
        for r in range(h):
            # The point is at the right end of this side.
            edge = min(r, h - 1 - r, w - 1 - c)
            jitter = rng.random() < 0.25
            if edge == 0:
                colour, glow = FIRE[5], True
            elif edge == 1:
                colour, glow = FIRE[4 - jitter], True
            elif edge == 2:
                colour, glow = FIRE[2 - jitter], True
            else:
                colour, glow = CHAR[2 + jitter], None
            s.put(x + c, y + r, colour, glow)
    for r, row in enumerate(runes[:3]):
        for c, letter in enumerate(row * 2):
            if letter == "o" and 4 + c < w - 8:
                s.put(x + 4 + c, y + 4 + r - (r > 1), FIRE[3], True)
    lx, ly, _, _ = faces["left"]
    s.pixels[ly : ly + h, lx : lx + w] = s.pixels[y : y + h, x : x + w][:, ::-1]
    s.light[ly : ly + h, lx : lx + w] = s.light[y : y + h, x : x + w][:, ::-1]
    edges = [faces[side] for side in ("top", "bottom", "front", "back")]
    for fx, fy, fw, fh in edges + list(s.faces("sword", 3).values()):
        for r in range(fh):
            for c in range(fw):
                s.put(fx + c, fy + r, FIRE[5 if rng.random() < 0.7 else 4], True)


def sapling():
    s = Sheet("sapling")
    s.cover("body", BARK, "bark", lift=0.15)
    eyes = {"o": (AMBER, AMBER), "k": (12, 8, 5)}
    s.draw("body", "front", ["kkkkkk", "okkkok", "kkkkkk", "......", ".kkkk."], eyes, at=(0, 2))
    s.cover("leaves", LEAF, "leaf", fade=0.3, lift=0.1)
    s.holes("leaves", share=0.18)
    s.fringe("leaves", depth=3)
    s.cover("right_arm", ROOT, "bark")
    s.cover("right_leg", ROOT, "bark")
    s.save()


def root():
    s = Sheet("root")
    s.cover("spike", BARK, "bark", lift=0.1, fade=0.4)
    s.cover("middle", ROOT, "bark", fade=0.2)
    s.cover("tip", ROOT, "bark", fade=0.5, lift=0.1)
    s.cover("right_thorn", ROOT, "bark", lift=0.1)
    s.save()


def lump(name, palette, style, core=None):
    s = Sheet(name, "Lump")
    for part in ("core", "chip"):
        s.cover(part, palette, style)
    if core:
        s.cracks("core", 14, 9, colours=core)
        s.cracks("chip", 3, 5, colours=core)
    # A lump is drawn at full brightness as it is.
    s.save(glow=False)


# The marks on the ground. A block is 16 pixels, and each is as wide as its circle.


def ground(name, radius, paint):
    size = int(np.ceil(radius)) * 32
    image = np.zeros((size, size, 4), np.uint8)
    rng = np.random.default_rng(zlib.crc32(name.encode()))
    wave = smooth(rng, size, size, 5, 5)
    for y in range(size):
        for x in range(size):
            px, py = (x // 2 + 0.5) * 2 - size / 2, (y // 2 + 0.5) * 2 - size / 2
            r = np.hypot(px, py) / (radius * 16)
            colour = paint(r, np.arctan2(py, px), wave[y // 2 * 2, x // 2 * 2], rng)
            if colour is not None:
                image[y, x] = colour
    save_spell(name, image)


def save_spell(name, image):
    folder = ASSETS / "textures/entity/spell"
    folder.mkdir(parents=True, exist_ok=True)
    Image.fromarray(image).save(folder / (name + ".png"), optimize=True)


def spells():
    def mark(colour):
        def paint(r, angle, wave, rng):
            if 0.86 < r <= 1:
                return (*colour, 255)
            if r <= 0.86 and wave > 0.62:
                return (*colour, 120)
            return None

        return paint

    ground("bolt_mark", 2, mark(SPARK))
    ground("root_mark", 1.2, mark((92, 70, 44)))
    ground("ember_mark", 1.6, mark(FIRE[2]))
    ground("flame_mark", 1.4, mark(FIRE[3]))
    ground("bog_mark", 3, mark(SLUDGE[3]))

    def scorch(r, angle, wave, rng):
        if r + (wave - 0.5) * 0.5 > 0.95:
            return None
        if wave > 0.62 - (1 - r) * 0.15:
            return (*FIRE[int(np.clip(1 + (1 - r) * 4 + (wave - 0.5) * 3, 1, 4))], 255)
        return (*CHAR[int(wave * 5) % 3], 230)

    ground("scorch", 1.6, scorch)

    def pool(r, angle, wave, rng):
        if r + (wave - 0.5) * 0.35 > 0.97:
            return None
        return (*SLUDGE[int(np.clip(wave * 6 - 0.5, 0, 4))], 215)

    ground("bog_pool", 3, pool)


# Items


def item(name, rows, key):
    image = np.zeros((16, 16, 4), np.uint8)
    for y, row in enumerate(rows):
        for x, letter in enumerate(row):
            if letter != ".":
                image[y, x] = (*key[letter], 255)
    folder = ASSETS / "textures/item"
    folder.mkdir(parents=True, exist_ok=True)
    Image.fromarray(image).save(folder / (name + ".png"), optimize=True)
    write_json("models/item/" + name, {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "mineheim_wilds:item/" + name},
    })
    write_json("items/" + name, {
        "model": {"type": "minecraft:model", "model": "mineheim_wilds:item/" + name}
    })


def write_json(path, data):
    path = ASSETS / (path + ".json")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent="\t") + "\n")


def keyed(**palettes):
    """Letters for palettes: a is the darkest tone of the first, and so on."""
    return {chr(ord(start) + i): colour for start, palette in palettes.items() for i, colour in enumerate(palette)}


def spoils():
    item(
        "hard_antler",
        [
            "................",
            ".........ba.....",
            ".ba......da..ba.",
            ".da......db..da.",
            ".db..ba..ec..db.",
            ".ec..da.bed..ec.",
            ".edb.db.eda.bed.",
            "..ed.ecbedb.eda.",
            "..bedeedsda.db..",
            "...bedsedabedb..",
            ".....beedeedb...",
            "......bedsdb....",
            ".......cedb.....",
            "......bcdca.....",
            "......cbdab.....",
            ".......aaa......",
        ],
        {**dict(zip("abcde", BONE)), "s": SPARK},
    )
    item(
        "heartroot",
        [
            "................",
            "...b.......cb...",
            "...cb.....cb....",
            "....cb.a.cb.....",
            "....bcbbbdb.....",
            "..bbcdccdccbb...",
            ".bcddeooedddca..",
            ".bdeoowwooedca..",
            ".bcdeowwoedcba..",
            "..bcdeooedcba...",
            "...bcdeedcba....",
            "....bcddcba.....",
            ".....bcdca......",
            "....cb.bcb......",
            "...cb...bcb.....",
            "...b......b.....",
        ],
        {**dict(zip("abcde", ROOT)), "o": AMBER, "w": (255, 232, 150)},
    )
    item(
        "bog_eye",
        [
            "................",
            "................",
            ".....abbbba.....",
            "...abcccccdba...",
            "..abghhhhhgcba..",
            "..bghiiiiihgcb..",
            ".abhijjjjiihgba.",
            ".bghijkkkkjihgb.",
            ".bghjkkkkkkjhgb.",
            ".bghijkkkkjihgb.",
            ".abhiijjjjiihba.",
            "..bghiiiiihgcb..",
            "..abghhhhhgcba..",
            "...abccccccba...",
            ".....abbbba.....",
            "................",
        ],
        {
            **dict(zip("abcd", TOAD)),
            **dict(zip("ghij", ramp("8a9c26", "b0c136", "d2de56", "f2f8a8"))),
            "k": (16, 16, 8),
        },
    )
    item(
        "frost_fang",
        [
            "................",
            "..aabb..........",
            ".abddcb.........",
            ".adeedcb........",
            ".bdeeedcb.......",
            "..bdeeedcb......",
            "..bcdeeedcb.....",
            "...bcdeeedcb....",
            "....bcdeeedb....",
            ".....bcdeedcb...",
            "......bcdeedb...",
            ".......bcdedb...",
            "........bcdeb...",
            ".........bcdb...",
            "..........bcb...",
            "...........bb...",
        ],
        dict(zip("abcde", ICE)),
    )
    item(
        "ember_heart",
        [
            "................",
            "...aab....baa...",
            "..abccb..bccba..",
            ".abcghcbbcgcdba.",
            ".bcghhgccghgcdb.",
            ".bcgijhgghihgcb.",
            ".bchijjhhijhgcb.",
            ".abghijkkjihgba.",
            "..bcghjkkjhgcb..",
            "..abcghjjhgcba..",
            "...abcghhgcba...",
            "....abcggcba....",
            ".....abccba.....",
            "......abba......",
            ".......aa.......",
            "................",
        ],
        {**dict(zip("abcd", CHAR)), **dict(zip("ghijk", FIRE[1:]))},
    )


EGG = [
    "................",
    "......aaaa......",
    ".....abccca.....",
    "....abcddcba....",
    "....abcdddca....",
    "...abccddddca...",
    "...abcccdddca...",
    "..abbcccccdcba..",
    "..abbbccccccba..",
    "..abbbbcccccba..",
    "..abbbbbcccbba..",
    "..aabbbbbbbbaa..",
    "...abbbbbbbba...",
    "....aabbbbaa....",
    "......aaaa......",
    "................",
]


def egg(name, palette, marks, key):
    """An egg in the boss's colours, with the one thing that makes the boss known."""
    rows = [list(row) for row in EGG]
    for r, row in enumerate(marks):
        for c, letter in enumerate(row):
            if letter != ".":
                rows[r][c] = letter
    item(name + "_spawn_egg", ["".join(row) for row in rows], {**dict(zip("abcd", palette[:4])), **key})


def eggs():
    bone = {"X": BONE[3], "Y": BONE[1]}
    egg(
        "skovhorn",
        ELK,
        [
            "..X..........X..",
            "..X.X......X.X..",
            "..XXY......YXX..",
            "...XX......XX...",
            "....XX....XX....",
            "",
            ".....SS..SS.....",
            "",
            "",
            "....gggggggg....",
            "....rrrrrrrr....",
            ".....rrrrrr.....",
            "......rrrr......",
        ],
        {**bone, "S": SPARK, "g": RUFF[4], "r": RUFF[2]},
    )
    egg(
        "rotvid",
        BARK,
        [
            "....m.mLL.m.....",
            "....LmLLmLLm....",
            "....mLLmLLmL....",
            "...LLmLmLmLLL...",
            "....m.L..L.m....",
            "",
            "....kkk..kkk....",
            "....kOk..kOk....",
            "",
            "......kkkk......",
            ".....MMMMMM.....",
            ".....MMMMMM.....",
            "......M.MM......",
        ],
        {"m": LEAF[2], "L": LEAF[4], "k": (12, 8, 5), "O": AMBER, "M": MOSS[3]},
    )
    egg(
        "mosekong",
        TOAD[1:],
        [
            ".....R..R..R....",
            ".....RR.RR.R....",
            ".....RRRRRRR....",
            "",
            "......yyyy......",
            ".....yywyyy.....",
            ".....ykkkky.....",
            "......yyyy......",
            "",
            "...kkkkkkkkkk...",
            "....W......W....",
            "....BBBBBBBB....",
            ".....BBBBBB.....",
        ],
        {"R": RUST[3], "y": BOG_LIGHT, "w": (250, 255, 200), "k": (18, 18, 8), "W": BONE[4], "B": BELLY[2]},
    )
    egg(
        "isgrim",
        SNOW,
        [
            "...G........G...",
            "...GG......GG...",
            "...GGG....GGG...",
            "....GGGGGGGG....",
            "",
            "....kk....kk....",
            "....kFF..FFk....",
            "",
            "......kkkk......",
            ".......kk.......",
            "",
            "..iIiIiIiIiIiI..",
        ],
        {"G": WOLF[2], "k": (40, 46, 58), "F": (92, 176, 240), "i": IRON[1], "I": IRON[3]},
    )
    egg(
        "solbrand",
        CHAR,
        [
            "......o..o......",
            ".....oyooyo.....",
            "....oyyyyyyo....",
            "....iiiiiiii....",
            "....iIIIIIIi....",
            "",
            "....wy....yw....",
            "",
            "...ooyyooyyoo...",
            "...royyyyyyor...",
            "...rooyyyyoor...",
            "....roooooor....",
            ".....r.oo.r.....",
        ],
        {"o": FIRE[2], "y": FIRE[4], "r": FIRE[1], "i": IRON[1], "I": IRON[3], "w": FIRE[5]},
    )


def main():
    skovhorn()
    rotvid()
    mosekong()
    isgrim()
    solbrand()
    sapling()
    root()
    lump("ember", CHAR, "stone", (FIRE[4], FIRE[2]))
    lump("bog", SLUDGE, "skin")
    spells()
    spoils()
    eggs()


if __name__ == "__main__":
    main()
