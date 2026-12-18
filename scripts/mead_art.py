"""Draws the Mineheim Mead textures as 16x16 pixel art, placed pixel by pixel from the maps below.
Writes the fermenter, the three mead bases and the three meads into mead/src/main/resources."""

from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "mead/src/main/resources/assets/mineheim_mead/textures"

WOOD = {
    "d": (58, 36, 18),  # edge
    "W": (110, 69, 33),  # plank seam
    "w": (138, 90, 43),  # plank
    "l": (168, 114, 58),  # plank light
    "h": (91, 91, 102),  # hoop
    "H": (60, 60, 70),  # hoop shadow
    "g": (125, 125, 137),  # hoop light
    "k": (30, 18, 10),  # dark inside
    "K": (48, 30, 16),  # inside, lighter
}

SIDE = """
dddddddddddddddd
dlwwWlwwWlwwWlwd
dlwwWlwwWlwwWlwd
dggggggggggggggd
dhhhhhhhhhhhhhhd
dHHHHHHHHHHHHHHd
dlwwWlwwWlwwWlwd
dlwwWlwwWlwwWlwd
dlwwWlwwWlwwWlwd
dlwwWlwwWlwwWlwd
dlwwWlwwWlwwWlwd
dggggggggggggggd
dhhhhhhhhhhhhhhd
dHHHHHHHHHHHHHHd
dlwwWlwwWlwwWlwd
dddddddddddddddd
""".split()

BOTTOM = """
dddddddddddddddd
dWwwwwwwwwwwwwWd
dwlwwwwwwwwwwlwd
dwwwwwwwwwwwwwwd
dwwwWWWWWWWWwwwd
dwwwWwwwwwwWwwwd
dwwwWwwddwwWwwwd
dwwwWwwddwwWwwwd
dwwwWwwwwwwWwwwd
dwwwWWWWWWWWwwwd
dwwwwwwwwwwwwwwd
dwwwwwwwwwwwwwwd
dwlwwwwwwwwwwlwd
dWwwwwwwwwwwwwWd
dddddddddddddddd
dddddddddddddddd
""".split()

# Top: a rim of boards round a round opening; 'o' marks the opening, filled per state.
TOP = """
dddddddddddddddd
dwwwwwwwwwwwwwwd
dwwwwooooooowwwd
dwwwooooooooowwd
dwwooooooooooowd
dwwooooooooooowd
dwwooooooooooowd
dwwooooooooooowd
dwwooooooooooowd
dwwooooooooooowd
dwwooooooooooowd
dwwwooooooooowwd
dwwwwooooooowwwd
dwwwwwwwwwwwwwwd
dlwwwwwwwwwwwlwd
dddddddddddddddd
""".split()

# Pixels inside the opening, by (x, y), that carry a highlight in the full states.
BUBBLES = {(5, 4), (9, 3), (11, 6), (4, 8), (8, 7), (7, 10), (10, 10), (6, 5)}
SHINE = {(5, 4), (6, 4), (5, 5), (10, 9), (9, 10)}
SPECKS = {(4, 6), (8, 8), (11, 5), (7, 11), (10, 4)}

KINDS = {
    "healing": {"L": (184, 50, 60), "l": (224, 112, 122), "D": (132, 32, 42)},
    "swiftness": {"L": (232, 182, 48), "l": (244, 216, 112), "D": (168, 122, 20)},
    "warding": {"L": (58, 134, 168), "l": (124, 192, 220), "D": (36, 92, 120)},
}

BOTTLE = {
    "o": (58, 64, 72),
    "g": (174, 185, 192),
    "c": (178, 132, 78),
    "C": (128, 90, 48),
    "G": (242, 232, 200),  # glyph
}

# The mead bottle. 'L' is liquid, 'l' its light, 'D' its shadow; the kind's glyph is set over it.
MEAD = """
................
......cccc......
......cCCc......
......ogGo......
......ogLo......
.....ogLLLo.....
....ogLLLLLLo...
...oglLLLLLLDo..
...ogLLLLLLLDo..
...ogLLLLLLLDo..
...ogLLLLLLLDo..
...ogLLLLLLLDo..
...oglLLLLLLDo..
...oDDDDDDDDDo..
....oooooooooo..
................
""".split()

# The stoneware jug a base is sold in. 'X' is the wax seal of the kind.
JUG = {
    "o": (59, 49, 40),
    "s": (141, 123, 102),
    "S": (168, 149, 124),
    "d": (94, 79, 63),
    "c": (178, 132, 78),
    "C": (128, 90, 48),
}

BASE = """
................
......cccc......
......cCCc......
......oSSo......
.....oXXXXo.....
......oSso......
....oSSSSsso....
...oSSSSsssdo...
...oSSSSsssdo...
...oSSSSsssdo...
...oSSSSsssdo...
...oSSSSsssdo...
...ossssssddo...
....oddddddo....
.....oooooo.....
................
""".split()

GLYPHS = {
    "healing": [(7, 8), (8, 8), (6, 9), (7, 9), (8, 9), (9, 9), (7, 10), (8, 10)],
    "swiftness": [(7, 8), (8, 8), (6, 9), (7, 9), (8, 9), (9, 9), (6, 10), (9, 10)],
    "warding": [(6, 8), (7, 8), (8, 8), (9, 8), (6, 9), (7, 9), (8, 9), (9, 9), (7, 10), (8, 10)],
}

WAX = {"healing": (160, 36, 44), "swiftness": (214, 150, 24), "warding": (40, 100, 150)}


def paint(rows, palette, glyph=(), glyph_colour=None):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in palette:
                img.putpixel((x, y), palette[ch] + (255,))
    for x, y in glyph:
        img.putpixel((x, y), glyph_colour + (255,))
    return img


def top(state):
    liquid = {
        "empty": ((30, 18, 10), (48, 30, 16), (30, 18, 10)),
        "fermenting": ((150, 112, 36), (190, 150, 56), (112, 80, 22)),
    }
    if state in KINDS:
        k = KINDS[state]
        base, light, dark = k["L"], k["l"], k["D"]
    else:
        base, light, dark = liquid[state]
    img = paint(TOP, WOOD)
    for y, row in enumerate(TOP):
        for x, ch in enumerate(row):
            if ch == "o":
                img.putpixel((x, y), base + (255,))
    if state == "empty":
        for x, y in SPECKS:
            img.putpixel((x, y), light + (255,))
        return img
    for x, y in SPECKS:
        img.putpixel((x, y), dark + (255,))
    for x, y in BUBBLES if state == "fermenting" else SHINE:
        img.putpixel((x, y), light + (255,))
    return img


def main():
    for sub in ("block", "item"):
        (ASSETS / sub).mkdir(parents=True, exist_ok=True)
    paint(SIDE, WOOD).save(ASSETS / "block/mead_fermenter_side.png")
    paint(BOTTOM, WOOD).save(ASSETS / "block/mead_fermenter_bottom.png")
    for state in ("empty", "fermenting", *KINDS):
        top(state).save(ASSETS / f"block/mead_fermenter_top_{state}.png")
    for kind, k in KINDS.items():
        palette = {**BOTTLE, **k}
        img = paint([r.replace("*", "L") for r in MEAD], {**BOTTLE, **k})
        for x, y in GLYPHS[kind]:
            img.putpixel((x, y), BOTTLE["G"] + (255,))
        img.save(ASSETS / f"item/{kind}_mead.png")
        paint(BASE, {**JUG, "X": WAX[kind]}, GLYPHS[kind], WAX[kind]).save(
            ASSETS / f"item/{kind}_mead_base.png"
        )


if __name__ == "__main__":
    main()
