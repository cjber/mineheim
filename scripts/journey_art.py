#!/usr/bin/env python3
"""Draws the altars' blocks, the trophies, the pickaxes and the carved rune of Mineheim Wilds.

Writes the textures, models and blockstates into wilds/src/main/resources/assets/mineheim_wilds.
Every pixel is 1/16 of a block, with palettes close to the vanilla blocks and mobs beside them.

    uv run --with pillow python scripts/journey_art.py
"""

import json
import random
from pathlib import Path

from PIL import Image

ASSETS = (
    Path(__file__).resolve().parent.parent
    / "wilds/src/main/resources/assets/mineheim_wilds"
)
ID = "mineheim_wilds"
CLEAR = (0, 0, 0, 0)
SIDES = ("north", "south", "east", "west")


def rgb(code):
    return tuple(int(code[i : i + 2], 16) for i in (0, 2, 4)) + (255,)


def palette(codes):
    return [rgb(code) for code in codes.split()]


def dump(path, data):
    target = ASSETS / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(data, separators=(",", ":")) + "\n")


def save(image, path):
    target = ASSETS / "textures" / f"{path}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)


# Altar stone. Each tier: its rock from dark to light, what grows on it, and the light in its runes.
STONES = {
    "meadows": (palette("565656 6b6b6b 7a7a7a 8a8a8a"), palette("4d5e2a 647a36"), "ffd35c"),
    "black_forest": (palette("2b2b30 3b3b41 48484f 58585f"), palette("3a2812 4a3418"), "ff9238"),
    "swamp": (palette("4f4034 655243 78624f 8b745d"), palette("44562c 58702f"), "9df25c"),
    "mountains": (palette("8b9094 a5abae bcc2c4 d6dbdc"), palette("e8f1f5 ffffff"), "74e4ff"),
    "plains": (palette("1b171d 28232b 342e38 433c48"), palette("5a2413 7d3115"), "ff6426"),
}

# Two runes for each tier, five pixels wide.
RUNES = {
    "meadows": ("#...# #...# ##.## #.#.# #...# #...# #...#", "..#.. .###. #.#.# ..#.. ..#.. ..#.. ..#.."),
    "black_forest": ("#.... ##... #.#.. ##... #.#.. #..#. #...#", "..#.. ..##. ..#.# #.#.. .##.. ..#.. ..#.."),
    "swamp": ("..#.. .#.#. #...# .#.#. ..#.. .#.#. #...#", "#...# .#.#. ..#.. .#.#. #...# .#.#. ..#.."),
    "mountains": ("..#.. #.#.# .###. ..#.. .###. #.#.# ..#..", "#.... ##... #.#.. #..#. #.#.. ##... #...."),
    "plains": ("...#. ..#.. .#... #.... .#... ..#.. ...#.", "#...# ##..# #.#.# #..## #...# #...# #...#"),
}


def rock(tier, rng):
    """A dressed stone: soft blotches, a light top edge and a dark bottom one."""
    shades, growth, _ = STONES[tier]
    image = Image.new("RGBA", (16, 16))
    coarse = [[rng.choice((1, 1, 2, 2, 3)) for _ in range(5)] for _ in range(5)]
    for y in range(16):
        for x in range(16):
            shade = coarse[y // 4][(x + (y // 4) * 2) % 16 // 4]
            if rng.random() < 0.18:
                shade += rng.choice((-1, 1))
            if y == 0 or x == 0:
                shade += 1
            if y == 15 or x == 15:
                shade = 0
            image.putpixel((x, y), shades[max(0, min(3, shade))])
    for corner in ((0, 0), (15, 15), (0, 15)):
        for _ in range(26):
            x = min(15, int(abs(rng.gauss(0, 3))))
            y = min(15, int(abs(rng.gauss(0, 2.2))))
            at = (abs(corner[0] - x), abs(corner[1] - y))
            image.putpixel(at, rng.choice(growth))
    return image


def glyph(rows, light, x0, y0):
    image = Image.new("RGBA", (16, 16), CLEAR)
    bright = rgb(light)
    dim = tuple(int(c * 0.78) for c in bright[:3]) + (255,)
    for y, row in enumerate(rows.split()):
        for x, mark in enumerate(row):
            if mark == "#":
                image.putpixel((x0 + x, y0 + y), dim if (x + y) % 3 == 0 else bright)
    return image


def carve(image, light, shades):
    """Darkens the stone around the lit pixels, so the rune sits in a groove."""
    for y in range(16):
        for x in range(16):
            if light.getpixel((x, y))[3]:
                image.putpixel((x, y), shades[0])
                if y > 0 and not light.getpixel((x, y - 1))[3]:
                    image.putpixel((x, y - 1), shades[0])


def bowl(light):
    """The ring on top of the offering stone, with four notches."""
    image = Image.new("RGBA", (16, 16), CLEAR)
    bright = rgb(light)
    for y in range(16):
        for x in range(16):
            distance = max(abs(x - 7.5), abs(y - 7.5)) + 0.5 * min(abs(x - 7.5), abs(y - 7.5))
            if 5.4 <= distance < 6.6 or distance < 1.2:
                image.putpixel((x, y), bright)
    return image


def cube(start, end, texture, faces, emission=0, uvs=None):
    element = {
        "from": start,
        "to": end,
        "faces": {
            face: {"texture": texture, **({"uv": uvs} if uvs else {})} for face in faces
        },
    }
    if emission:
        element["light_emission"] = emission
        element["shade"] = False
    return element


def altar_blocks():
    out = 0.02
    dump(
        "models/block/runestone.json",
        {
            "parent": "minecraft:block/block",
            "textures": {"particle": "#rock"},
            "elements": [
                cube([0, 0, 0], [16, 16, 16], "#rock", SIDES + ("up", "down")),
                cube([-out, 0, -out], [16 + out, 16, 16 + out], "#rune", SIDES, 15, [0, 0, 16, 16]),
            ],
        },
    )
    dump(
        "models/block/offering_stone.json",
        {
            "parent": "minecraft:block/block",
            "textures": {"particle": "#rock"},
            "elements": [
                cube([0, 0, 0], [16, 4, 16], "#rock", SIDES + ("up", "down")),
                cube([2, 4, 2], [14, 11, 14], "#rock", SIDES),
                cube([0, 11, 0], [16, 16, 16], "#rock", SIDES + ("down",)),
                cube([0, 11, 0], [16, 16, 16], "#top", ("up",)),
                cube([2 - out, 4, 2 - out], [14 + out, 11, 14 + out], "#rune", SIDES, 15, [2, 4, 14, 11]),
                cube([0, 11, 0], [16, 16 + out, 16], "#bowl", ("up",), 15),
            ],
        },
    )
    runestone, offering = {}, {}
    for tier, (shades, _, light) in STONES.items():
        rng = random.Random(tier)
        models = []
        for letter, rows in zip("ab", RUNES[tier]):
            lit = glyph(rows, light, 5, 4)
            stone = rock(tier, rng)
            carve(stone, lit, shades)
            name = f"runestone_{tier}_{letter}"
            save(stone, f"block/{name}")
            save(lit, f"block/{name}_glow")
            textures = {"rock": f"{ID}:block/{name}", "rune": f"{ID}:block/{name}_glow"}
            dump(f"models/block/{name}.json", {"parent": f"{ID}:block/runestone", "textures": textures})
            models.append({"model": f"{ID}:block/{name}"})
        runestone[f"tier={tier}"] = models

        name = f"offering_stone_{tier}"
        top, ring = rock(tier, rng), bowl(light)
        carve(top, ring, shades)
        save(rock(tier, rng), f"block/{name}")
        save(top, f"block/{name}_top")
        save(ring, f"block/{name}_bowl")
        textures = {
            "rock": f"{ID}:block/{name}",
            "top": f"{ID}:block/{name}_top",
            "bowl": f"{ID}:block/{name}_bowl",
            "rune": f"{ID}:block/runestone_{tier}_a_glow",
        }
        dump(f"models/block/{name}.json", {"parent": f"{ID}:block/offering_stone", "textures": textures})
        offering[f"tier={tier}"] = {"model": f"{ID}:block/{name}"}
    dump("blockstates/runestone.json", {"variants": runestone})
    dump("blockstates/offering_stone.json", {"variants": offering})


class Head:
    """A trophy built from boxes. Each face of a box gets its own patch of one 64 pixel texture."""

    def __init__(self, name):
        self.name = name
        self.rng = random.Random(name)
        self.image = Image.new("RGBA", (64, 64), CLEAR)
        self.elements = []
        self.x = self.y = self.row = 0

    def patch(self, w, h):
        if self.x + w > 64:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        spot = (self.x, self.y)
        self.x += w
        self.row = max(self.row, h)
        if self.y + self.row > 64:
            raise ValueError(f"{self.name} needs a bigger texture")
        return spot

    def box(self, x1, y1, z1, x2, y2, z2, shades, art=None, key=None, glow=False, skip=("south",)):
        """art maps a face to rows of pixels: a letter from key paints over the skin."""
        sizes = {
            "north": (x2 - x1, y2 - y1),
            "south": (x2 - x1, y2 - y1),
            "east": (z2 - z1, y2 - y1),
            "west": (z2 - z1, y2 - y1),
            "up": (x2 - x1, z2 - z1),
            "down": (x2 - x1, z2 - z1),
        }
        faces = {}
        for face, (w, h) in sizes.items():
            if face in skip:
                continue
            left, top = self.patch(w, h)
            self.skin(left, top, w, h, shades, face)
            for y, row in enumerate((art or {}).get(face, ())):
                for x, mark in enumerate(row):
                    if mark in (key or {}):
                        self.image.putpixel((left + x, top + y), rgb(key[mark]))
            uv = [left / 4, top / 4, (left + w) / 4, (top + h) / 4]
            faces[face] = {"uv": uv, "texture": "#0"}
        element = {"from": [x1, y1, z1], "to": [x2, y2, z2], "faces": faces}
        if glow:
            element["light_emission"] = 15
            element["shade"] = False
        self.elements.append(element)

    def mirrored(self, x1, y1, z1, x2, y2, z2, shades, **more):
        self.box(x1, y1, z1, x2, y2, z2, shades, **more)
        self.box(16 - x2, y1, z1, 16 - x1, y2, z2, shades, **more)

    def skin(self, left, top, w, h, shades, face):
        middle = (len(shades) - 1) / 2
        for y in range(h):
            for x in range(w):
                shade = middle + self.rng.choice((-0.6, -0.3, 0, 0, 0.3, 0.6))
                if face in SIDES and h > 2:
                    shade += 0.9 * (0.5 - y / (h - 1))
                shade = max(0, min(len(shades) - 1, round(shade)))
                self.image.putpixel((left + x, top + y), shades[shade])

    def plaque(self):
        rim, wood = "3b2916", palette("5c4124 6b4c2b 765632")
        rows = ["r" * 12] + ["r" + "." * 10 + "r"] * 10 + ["r" * 12]
        self.box(2, 2, 15, 14, 14, 16, wood, {"north": rows}, {"r": rim})

    def save(self):
        save(self.image, f"block/{self.name}")
        dump(
            f"models/block/{self.name}.json",
            {
                "textures": {"0": f"{ID}:block/{self.name}", "particle": f"{ID}:block/{self.name}"},
                "elements": self.elements,
                "display": {
                    "gui": {"rotation": [20, 150, 0], "translation": [0, -1, 0], "scale": [0.6, 0.6, 0.6]},
                    "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
                    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, -4], "scale": [0.8, 0.8, 0.8]},
                    "head": {"rotation": [0, 0, 0], "translation": [0, 6, 0], "scale": [1, 1, 1]},
                    "thirdperson_righthand": {
                        "rotation": [70, 170, 0],
                        "translation": [0, 2.5, 0],
                        "scale": [0.4, 0.4, 0.4],
                    },
                    "firstperson_righthand": {
                        "rotation": [0, 150, 0],
                        "translation": [1, 3, 0],
                        "scale": [0.25, 0.25, 0.25],
                    },
                },
            },
        )
        turns = {"north": 0, "east": 90, "south": 180, "west": 270}
        model = f"{ID}:block/{self.name}"
        dump(
            f"blockstates/{self.name}.json",
            {
                "variants": {
                    f"facing={facing}": {"model": model, **({"y": turn} if turn else {})}
                    for facing, turn in turns.items()
                }
            },
        )
        dump(
            f"items/{self.name}.json",
            {"model": {"type": "minecraft:model", "model": model}},
        )


BONE = palette("b9ad8b cfc5a3 e0d8bb ece6d0")


def skovhorn():
    fur, pale = palette("4a2f1a 5b3b22 6b482b 7a5534"), palette("8f7352 a48a66 b59c78")
    head = Head("skovhorn_trophy")
    head.plaque()
    head.box(4, 3, 10, 12, 11, 15, palette("7b6245 8f7352 a08460 ad9370"))
    face = ["......", "......", "e....e", "d....d", "......", "......", "......"]
    side = ["......", "......", "d.....", "......", "......", "......", "......"]
    key = {"e": "ffc23d", "d": "24150b", "n": "1c1310"}
    head.box(5, 5, 5, 11, 12, 11, fur, {"north": face, "east": side, "west": [r[::-1] for r in side]}, key)
    head.box(6, 5, 1, 10, 9, 5, pale, {"north": [".nn.", ".nn.", "....", "...."]}, key)
    head.mirrored(11, 10, 8, 14, 12, 9, fur, skip=())
    for box in (
        (9, 12, 7, 11, 15, 9),
        (11, 14, 7, 17, 16, 9),
        (12, 16, 7, 14, 19, 9),
        (16, 16, 7, 18, 23, 9),
        (18, 19, 7, 21, 21, 9),
        (20, 21, 7, 22, 24, 9),
    ):
        head.mirrored(*box, BONE, skip=())
    head.save()


def rotvid():
    bark, root = palette("2a1c0e 382613 46301a 543b21"), palette("4a3a22 5d4a2c 6e5836")
    leaf = palette("2f4a1c 3c5c24 4a6e2c")
    head = Head("rotvid_trophy")
    face = [
        "..........",
        "...d..d...",
        ".oo....oo.",
        ".oo....oo.",
        "d.d....d.d",
        "..........",
        "..dddddd..",
        ".dddddddd.",
        ".d.dd.d.d.",
        "..d....d..",
        "....d.....",
        "..........",
    ]
    key = {"o": "120b06", "d": "160e07"}
    head.box(3, 1, 9, 13, 13, 16, bark, {"north": face}, key)
    head.mirrored(10, 9, 8, 12, 11, 9, palette("ff8a24 ffa63d ffc25e"), glow=True)
    head.box(2, 11, 7, 14, 14, 16, root)
    head.box(7, 6, 6, 9, 11, 9, root)
    head.mirrored(12, 3, 8, 15, 8, 12, root)
    head.mirrored(13, 14, 10, 15, 20, 12, bark, skip=())
    head.mirrored(15, 17, 10, 18, 19, 12, bark, skip=())
    head.box(4, 14, 9, 12, 16, 15, leaf)
    head.box(3, -3, 10, 5, 1, 12, root, skip=())
    head.box(7, -5, 9, 9, 1, 11, root, skip=())
    head.box(11, -2, 11, 13, 1, 13, root, skip=())
    head.save()


def mosekong():
    skin, belly = palette("36481f 445a27 526b2f 617d39"), palette("8c8a4e 9f9c5c b0ad6c")
    gold = palette("a8731a d59a26 f0bf3c ffdf6b")
    head = Head("mosekong_trophy")
    wart = {"w": "7d9648", "d": "18200e", "n": "26331a"}
    head.box(2, 1, 6, 14, 4, 16, belly)
    brow = [
        "..............",
        "..w........w..",
        "......nn......",
        ".w..........w.",
        "....w.........",
        "..........w...",
        "dddddddddddddd",
    ]
    head.box(1, 4, 5, 15, 11, 16, skin, {"north": brow}, wart)
    eye = {"y": "ffcf3f", "Y": "ffe88a", "k": "120d06"}
    head.mirrored(11, 10, 4, 15, 14, 9, skin, art={"north": ["....", ".yY.", ".kk.", ".yy."]}, key=eye)
    head.box(5, 11, 7, 11, 13, 13, gold, {"north": ["......", "..rr.."]}, {"r": "3fae5a"}, skip=())
    for x, z in ((5, 7), (7, 7), (10, 7), (5, 12), (10, 12)):
        wide = 2 if x == 7 else 1
        tall = 16 if x == 7 else 15
        head.box(x, 13, z, x + wide, tall, z + 1, gold, skip=())
    head.save()


def isgrim():
    fur, mane = palette("c3ccd2 d6dde1 e6ebed f5f8f8"), palette("8d99a3 a0abb4 b4bec5 c6ced3")
    head = Head("isgrim_trophy")
    head.plaque()
    head.box(3, 2, 11, 13, 13, 15, mane)
    face = ["........", "..g..g..", "..g..g..", ".dd..dd.", "........", "........", "........", "........"]
    head.box(4, 4, 6, 12, 12, 11, fur, {"north": face}, {"g": "a9b5bd", "d": "39444c"})
    head.mirrored(9, 8, 5.98, 11, 9, 6, palette("4fd2ff 74e4ff a6f2ff"), glow=True, skip=("south", "up", "down", "east", "west"))
    key = {"n": "15181b", "m": "39444c"}
    muzzle = ["nn..", "nn..", "mmmm"]
    head.box(6, 5, 1, 10, 8, 6, fur, {"north": [".nn.", ".nn.", "mmmm"], "east": ["....."] * 2 + ["mmmm."], "west": ["....."] * 2 + [".mmmm"]}, key)
    head.box(6, 3, 2, 10, 5, 6, mane)
    head.mirrored(9, 3, 1, 10, 5, 2, palette("fffbe8 fffdf4"), skip=())
    ear = {"p": "6f7b84"}
    head.mirrored(10, 12, 8, 13, 16, 10, fur, art={"north": ["...", ".p.", ".p.", ".p."]}, key=ear, skip=())
    head.save()


def solbrand():
    char, steel = palette("1d1518 2a1f22 382a2c"), palette("2f2c33 3f3b44 504b56 67616d")
    fire = palette("c43a0c ee6414 ff9226 ffc14a")
    head = Head("solbrand_trophy")
    head.box(4, 2, 8, 12, 9, 16, char, {"north": ["........"] * 3 + ["..c.....", ".c....c.", ".....c.."]}, {"c": "e8541a"})
    head.mirrored(9, 6, 7.98, 11, 8, 8, palette("ffb52e ffd65c fff09a"), glow=True, skip=("south", "up", "down", "east", "west"))
    rivets = [".........."] * 3 + ["b.b.b.b.bb", "bbbbbbbbbb"]
    head.box(3, 9, 7, 13, 14, 16, steel, {"north": rivets}, {"b": "8a5a22"})
    head.box(4, 14, 8, 12, 15, 15, steel)
    head.box(7, 5, 6, 9, 13, 8, steel)
    head.box(4, -2, 7, 12, 2, 13, fire, glow=True)
    head.box(6, -4, 8, 10, -2, 12, fire, glow=True)
    head.mirrored(13, 10, 9, 17, 13, 12, BONE, skip=())
    head.mirrored(16, 13, 9, 19, 18, 12, BONE, skip=())
    head.mirrored(17, 18, 10, 19, 22, 12, palette("7a4a22 5b3315 3d210e"), skip=())
    head.save()


PICKAXE = """
................
......oooo......
.....oabbbo.....
.....obbccboo...
......ooobccbo..
.........hocbo..
........hHhobbo.
.......hHh..obo.
......hHh...oco.
.....hHh....oao.
....hHh......o..
...hHh..........
..hHh...........
..Hh............
................
................
"""

# Each pickaxe: outline, three head shades, two handle shades, then pixels of its own over them.
PICKAXES = {
    "antler": (
        "6b5f42 c2b48c dfd4b0 f4eed8 3f2a14 6d4b28",
        {"o": [(4, 1), (3, 0), (11, 2), (12, 1), (14, 4), (15, 11)], "b": [(4, 0), (12, 2), (13, 4), (14, 3), (14, 10), (14, 11)]},
        {},
    ),
    "rooted": (
        "5a2a17 b0573a d97a52 f3a57c 3a2812 6b4c2b",
        {},
        {"4a3418": [(9, 2), (9, 3), (12, 5), (11, 4), (8, 6), (6, 8)], "5f8a34": [(10, 1), (11, 2), (14, 7), (13, 4), (7, 6)], "7fae48": [(10, 2), (5, 9)]},
    ),
    "bog_iron": (
        "2a2f26 6a7363 8f9a86 bcc6ae 33291c 5a4a34",
        {},
        {"4d6b2a": [(6, 3), (13, 9), (8, 2)], "1a1408": [(11, 4)], "ffcf3f": [(10, 4), (12, 4), (11, 3), (11, 5)]},
    ),
    "frost": (
        "2d5f86 6fb7e0 a8def5 f2fdff 3a4650 6d7f8c",
        {"o": [(4, 3), (14, 10)], "c": [(4, 2), (13, 10), (13, 11)]},
        {"ffffff": [(7, 2), (13, 6)]},
    ),
}


def pickaxes():
    for name, (codes, shaped, extra) in PICKAXES.items():
        shades = dict(zip("oabchH", palette(codes)))
        image = Image.new("RGBA", (16, 16), CLEAR)
        for y, row in enumerate(PICKAXE.split()):
            for x, mark in enumerate(row):
                if mark != ".":
                    image.putpixel((x, y), shades[mark])
        for mark, spots in shaped.items():
            for spot in spots:
                image.putpixel(spot, shades[mark])
        for code, spots in extra.items():
            for spot in spots:
                image.putpixel(spot, rgb(code))
        flat_item(f"{name}_pickaxe", image, "handheld")


RUNE = """
................
................
.....oooooo.....
....obbbccco....
...obbbLbccbo...
...obbLLLbcbo...
..obbLbLbLbbbo..
..oabbbLbbbbbo..
..oabbbLbbbbao..
..oaabbLbbbbao..
...oabbLbbbao...
...oaabbbbaao...
....oaaaaaao....
.....oooooo.....
................
................
"""


def carved_rune():
    shades = dict(zip("oabcL", palette("3a3a3a 676767 828282 9c9c9c ffd35c")))
    image = Image.new("RGBA", (16, 16), CLEAR)
    for y, row in enumerate(RUNE.split()):
        for x, mark in enumerate(row):
            if mark != ".":
                image.putpixel((x, y), shades[mark])
    flat_item("carved_rune", image, "generated")


def flat_item(name, image, parent):
    save(image, f"item/{name}")
    dump(f"models/item/{name}.json", {"parent": f"minecraft:item/{parent}", "textures": {"layer0": f"{ID}:item/{name}"}})
    dump(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{ID}:item/{name}"}})


def main():
    altar_blocks()
    skovhorn()
    rotvid()
    mosekong()
    isgrim()
    solbrand()
    pickaxes()
    carved_rune()


if __name__ == "__main__":
    main()
