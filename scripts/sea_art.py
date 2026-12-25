"""Draws the sea serpent, its meat and scales, and the round shield made of them.
Writes textures and models into wilds/src/main/resources."""

import json
import random
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "wilds/src/main/resources/assets/mineheim_wilds"

# From shadow to light.
BACK = [(17, 40, 46), (24, 54, 58), (33, 70, 70), (47, 91, 85), (69, 116, 101)]
BELLY = [(140, 118, 80), (170, 148, 104), (193, 173, 126), (212, 196, 152)]
FIN = [(84, 32, 24), (118, 47, 28), (152, 68, 34), (187, 97, 46)]
BONE = [(142, 128, 98), (180, 166, 132), (208, 197, 166), (229, 221, 197)]
MOUTH = [(74, 22, 28), (104, 34, 38), (132, 52, 50)]
WOOD = [(70, 49, 27), (92, 66, 37), (114, 84, 49)]
IRON = [(84, 88, 92), (130, 134, 138), (176, 180, 182), (214, 216, 216)]
EYE = [(196, 104, 18), (255, 196, 58)]
PUPIL = (18, 14, 12)
CLEAR = (0, 0, 0, 0)


def scales(rng, x, y, light=0):
    """Rows of overlapping scales, four wide and three high, each dark along its lower edge."""
    row = y // 3
    across = (x + 2 * (row % 2)) % 4
    tone = [2, 2, 1][y % 3]
    if across == 0:
        tone = 1
    if y % 3 == 0 and across == 2:
        tone = 3
    if rng.random() < 0.12:
        tone += rng.choice((-1, 1))
    return BACK[max(0, min(4, tone + light))]


def plates(rng, along):
    """The belly: broad plates across the body with a soft seam every fourth pixel."""
    tone = 1 if along % 4 == 3 else 2
    return BELLY[tone + (rng.random() < 0.25)]


def faces(u, v, w, h, d):
    """Where Minecraft looks for each face of a box."""
    return {
        "top": (u + d, v, w, d),
        "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h),
        "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h),
        "back": (u + 2 * d + w, v + d, w, h),
    }


def paint(image, u, v, w, h, d, colour):
    for face, (left, top, width, height) in faces(u, v, w, h, d).items():
        for y in range(height):
            for x in range(width):
                pixel = colour(face, x, y, width, height)
                if pixel:
                    image.putpixel((left + x, top + y), pixel)


def hide(rng, belly):
    """Scales above, plates below, with the lowest rows of each side already belly."""

    def colour(face, x, y, w, h):
        if face == "bottom":
            return plates(rng, y)
        if face == "top":
            return scales(rng, x, y, -1 if abs(x - w / 2 + 0.5) < w / 4 else 0)
        if y >= h - belly:
            return BACK[0] if y == h - belly else plates(rng, x if face in ("right", "left") else y)
        light = 1 if y > h * 0.45 else 0
        return scales(rng, x, y, light - (y < 2))

    return colour


def bone(rng):
    return lambda face, x, y, w, h: BONE[min(3, rng.choice((1, 2, 2, 3)))]


def horn(rng):
    """Dark at the root and pale at the tip, which is the end away from the face."""

    def colour(face, x, y, w, h):
        along = {"top": y / h, "bottom": y / h, "right": 1 - x / w, "left": x / w}.get(face, 0)
        if face == "back":
            along = 1
        return BONE[min(3, max(0, int((1 - along if face == "top" else along) * 3 + rng.random())))]

    return colour


def fin(image, u, v, w, h, rng, ragged=True):
    """A sail of rust red skin between darker spines, torn along its edge."""
    for x in range(w):
        spine = x % 5 == 2
        top = 0 if spine else (1 + (x % 5 in (0, 4)) + rng.choice((0, 0, 1)) if ragged else 1)
        for y in range(top, h):
            tone = 0 if spine else 3 - min(2, (y - top) * 3 // h)
            if not spine and rng.random() < 0.15:
                tone = max(0, tone - 1)
            image.putpixel((u + x, v + y), FIN[tone])


def upright_fin(image, u, v, h, d, rng):
    """A flat box has two sides, mirrored so that both show the same fin."""
    sail = Image.new("RGBA", (d, h), CLEAR)
    fin(sail, 0, 0, d, h, rng)
    image.paste(sail.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (u, v + d))
    image.paste(sail, (u + d, v + d))


def swept_fin(image, u, v, h, d, rng, both):
    """A fan that spreads toward the back: the frill, and the tail when it spreads both ways."""
    fan = Image.new("RGBA", (d, h), CLEAR)
    middle = (h - 1) / 2
    for x in range(d):
        for y in range(h):
            off = abs(y - middle) / (h / 2)
            spine = round((y - middle) / (x + 3) * 6) % 2 == 0
            reach = 0.35 + 0.65 * x / d
            notch = both and x > d * 0.55 and off < (x / d - 0.55) * 1.3
            if off > reach or notch or (x == d - 1 and not spine):
                continue
            fan.putpixel((x, y), FIN[0 if spine else rng.choice((1, 2, 2, 3))])
    image.paste(fan.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (u, v + d))
    image.paste(fan, (u + d, v + d))


def serpent():
    rng = random.Random(11)
    image = Image.new("RGBA", (256, 128), CLEAR)
    eyes = Image.new("RGBA", (256, 128), CLEAR)

    paint(image, 0, 0, 14, 10, 13, hide(rng, 2))
    skull = faces(0, 0, 14, 10, 13)
    # The eye wraps the front corner of the skull, below the brow.
    right, front, left = skull["right"], skull["front"], skull["left"]
    for y in range(3):
        for x, tone in ((0, 1), (1, 1), (2, 0)):
            pixel = PUPIL if x == 1 else EYE[tone]
            for at in ((right[0] + right[2] - 1 - x, right[1] + 3 + y), (left[0] + x, left[1] + 3 + y)):
                image.putpixel(at, pixel)
                if pixel != PUPIL:
                    eyes.putpixel(at, pixel)
        for x in (0, 1):
            for at in ((front[0] + x, front[1] + 3 + y), (front[0] + front[2] - 1 - x, front[1] + 3 + y)):
                image.putpixel(at, EYE[1 - x])
                eyes.putpixel(at, EYE[1 - x])

    def snout(face, x, y, w, h):
        if face == "bottom":
            return rng.choice(MOUTH)
        if face == "front" and y == 1 and x in (2, 7):
            return PUPIL
        if face in ("front", "right", "left") and y == h - 1:
            return rng.choice(BELLY[1:3])
        return scales(rng, x, y, 1 if face == "front" else 0)

    paint(image, 0, 23, 10, 6, 11, snout)

    def jaw(face, x, y, w, h):
        if face == "top":
            return rng.choice(MOUTH)
        return plates(rng, y if face == "bottom" else x) if face != "back" else BACK[0]

    paint(image, 0, 40, 8, 3, 12, jaw)

    def teeth(face, x, y, w, h):
        if face in ("top", "bottom", "back"):
            return None
        gap = 3 if face == "front" else 3
        at = x if face != "right" else w - 1 - x
        if at % gap == 0:
            return BONE[3 - y]
        return None

    paint(image, 0, 55, 10, 2, 10, teeth)
    paint(image, 54, 0, 4, 3, 7, lambda face, x, y, w, h: BACK[rng.choice((0, 1, 1, 2))])
    paint(image, 54, 10, 3, 3, 10, horn(rng))
    swept_fin(image, 84, 0, 13, 10, rng, False)
    upright_fin(image, 54, 24, 7, 14, rng)

    paint(image, 0, 67, 17, 17, 22, hide(rng, 5))
    paint(image, 128, 0, 14, 14, 22, hide(rng, 4))
    paint(image, 128, 36, 10, 10, 22, hide(rng, 3))
    paint(image, 128, 68, 6, 6, 22, hide(rng, 2))
    upright_fin(image, 200, 0, 9, 20, rng)
    upright_fin(image, 200, 30, 6, 16, rng)
    swept_fin(image, 200, 55, 20, 20, rng, True)

    save(image, "entity/serpent/serpent")
    save(eyes, "entity/serpent/serpent_eyes")


def save(image, name):
    path = ASSETS / f"textures/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def effect_icon(image):
    """Effect icons are 18 pixels wide, so the meal sits in a clear border."""
    icon = Image.new("RGBA", (18, 18), CLEAR)
    icon.paste(image, (1, 1))
    return icon


def drawn(rows, colours):
    image = Image.new("RGBA", (16, 16), CLEAR)
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != ".":
                image.putpixel((x, y), colours[key])
    return image


# A thick cut with its skin on: s skin, e the skin's edge, o outline, 1 to 3 the meat, f fat.
CUT = [
    "................",
    "................",
    "......ssss......",
    "....sseeees.....",
    "...sef3332es....",
    "..sef322233es...",
    "..sf322ff223es..",
    ".sef32f11f23es..",
    ".sf322f11f223es.",
    ".sf3222ff2223es.",
    ".sff32222223fes.",
    "..sff333333ffs..",
    "..oosffffffsoo..",
    "....oosssoo.....",
    "................",
    "................",
]
RAW = {
    "s": BACK[1], "e": BACK[3], "o": BACK[0], "f": (232, 214, 200),
    "1": (150, 72, 72), "2": (196, 112, 104), "3": (216, 142, 128),
}
COOKED = {
    "s": (40, 34, 30), "e": (70, 58, 44), "o": (28, 22, 20), "f": (222, 178, 112),
    "1": (110, 62, 32), "2": (166, 102, 52), "3": (192, 130, 70),
}

SCALE = [
    "................",
    "................",
    "......0000......",
    "....00444400....",
    "...0444333340...",
    "..044333333320..",
    "..043333233320..",
    "..043332333220..",
    "..033323332220..",
    "..033233322210..",
    "...0233222210...",
    "...0222222110...",
    "....01222110....",
    ".....011110.....",
    "......0000......",
    "................",
]

# The rim of the round shield is every edge pixel of this outline.
WIDTHS = [8, 8, 12, 12, 16, 16, 16, 16, 16, 16, 16, 16, 12, 12, 8, 8]


def inside(x, y):
    return 0 <= y < 16 and abs(x - 7.5) < WIDTHS[y] / 2


def is_rim(x, y):
    return not all(inside(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))


def shield_textures():
    rng = random.Random(5)
    front = Image.new("RGBA", (16, 16), CLEAR)
    back = Image.new("RGBA", (16, 16), CLEAR)
    for y in range(16):
        for x in range(16):
            if not inside(x, y):
                continue
            rim = is_rim(x, y)
            # Scales twice the size of the serpent's own, so that they read at a distance.
            row, across = y // 4, (x + 2 * ((y // 4) % 2)) % 4
            tone = 0 if y % 4 == 3 or across == 0 else 4 - y % 4
            front.putpixel((x, y), BONE[rng.choice((1, 2))] if rim else BACK[tone])
            back.putpixel((x, y), BONE[1] if rim else WOOD[0 if x % 4 == 3 else rng.choice((1, 2))])
    save(front, "item/scale_shield_front")
    save(back, "item/scale_shield_back")
    boss = Image.new("RGBA", (16, 16), IRON[1])
    for y in range(16):
        for x in range(16):
            edge = x in (0, 15) or y in (0, 15)
            boss.putpixel((x, y), IRON[0 if edge else rng.choice((1, 2, 2))])
    save(boss, "item/scale_shield_iron")


def plate(x0, y0, x1, y1):
    """One bar of the round plate, textured by its place in the circle. Up is +y, so v is turned over."""
    uv = [x0 + 8, 8 - y1, x1 + 8, 8 - y0]
    edge = [0, 8, 1, 9]
    return {
        "from": [x0, y0, 1],
        "to": [x1, y1, 2],
        "faces": {
            "south": {"uv": uv, "texture": "#front"},
            "north": {"uv": [uv[2], uv[1], uv[0], uv[3]], "texture": "#back"},
            **{side: {"uv": edge, "texture": "#front"} for side in ("east", "west", "up", "down")},
        },
    }


def block(start, end, texture):
    sides = ("north", "south", "east", "west", "up", "down")
    return {
        "from": start,
        "to": end,
        "faces": {side: {"uv": [2, 2, 8, 8], "texture": texture} for side in sides},
    }


def shield_models():
    elements = [
        plate(-4, 6, 4, 8),
        plate(-6, 4, 6, 6),
        plate(-8, -4, 8, 4),
        plate(-6, -6, 6, -4),
        plate(-4, -8, 4, -6),
        block([-2, -2, 2], [2, 2, 3], "#iron"),
        block([-1, -3, -5], [1, 3, 1], "#iron"),
    ]
    textures = {
        "front": "mineheim_wilds:item/scale_shield_front",
        "back": "mineheim_wilds:item/scale_shield_back",
        "iron": "mineheim_wilds:item/scale_shield_iron",
        "particle": "mineheim_wilds:item/scale_shield_front",
    }
    for name, parent in (("scale_shield", "shield"), ("scale_shield_blocking", "shield_blocking")):
        write(
            f"models/item/{name}.json",
            {"parent": f"minecraft:item/{parent}", "textures": textures, "elements": elements},
        )
    held = {
        "type": "minecraft:condition",
        "property": "minecraft:using_item",
        "on_false": model("scale_shield"),
        "on_true": model("scale_shield_blocking"),
    }
    write("items/scale_shield.json", {"model": held})


def model(name):
    return {"type": "minecraft:model", "model": f"mineheim_wilds:item/{name}"}


def write(name, content):
    path = ASSETS / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent=2) + "\n")


def main():
    serpent()
    shield_textures()
    shield_models()
    tones = {str(i): colour for i, colour in enumerate(BACK)}
    meals = {"serpent_meat": drawn(CUT, RAW), "cooked_serpent_meat": drawn(CUT, COOKED)}
    for name, image in meals.items():
        save(effect_icon(image), f"mob_effect/{name}")
    for name, image in {**meals, "serpent_scale": drawn(SCALE, tones)}.items():
        save(image, f"item/{name}")
        write(
            f"models/item/{name}.json",
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"mineheim_wilds:item/{name}"}},
        )
        write(f"items/{name}.json", {"model": model(name)})


if __name__ == "__main__":
    main()
