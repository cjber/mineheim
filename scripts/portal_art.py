"""Draws the wooden portal: its block and item models, the lit runes and the light inside it.
Writes into portals/src/main/resources. The logs, planks and stones are Minecraft's own textures."""

import json
import math
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "portals/src/main/resources/assets/mineheim_portals"

TEXTURES = {
    "log": "minecraft:block/spruce_log",
    "end": "minecraft:block/spruce_log_top",
    "beam": "minecraft:block/stripped_spruce_log",
    "beam_end": "minecraft:block/stripped_spruce_log_top",
    "board": "minecraft:block/spruce_planks",
    "stone": "minecraft:block/mossy_cobblestone",
    "particle": "minecraft:block/spruce_log",
}

# One rune for each post, on an 8 x 8 grid.
RUNES = (
    ["...#....", "...##...", "...#.#..", "...##...", "...#....", "...#....", "...#....", "........"],
    ["...#....", "..###...", ".#.#.#..", "...#....", "...#....", "...#....", "...#....", "........"],
)
RUNE_DARK = (38, 24, 14)
RUNE_LIT = (150, 246, 206)
LIGHT = [(38, 120, 112), (58, 164, 142), (96, 208, 172), (168, 244, 210)]


def box(x1, y1, z1, x2, y2, z2, side, end=None, along="y"):
    """A box in the model space of the centre block (-16..32 across and up), its grain along one axis."""
    dx, dy, dz = x2 - x1, y2 - y1, z2 - z1
    sizes = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
    ends = ("up", "down") if along == "y" else ("east", "west")
    faces = {}
    for name, (w, h) in sizes.items():
        if name in ends and end:
            faces[name] = {"uv": [8 - w / 2, 8 - h / 2, 8 + w / 2, 8 + h / 2], "texture": "#" + end}
        elif along == "x" and end:
            faces[name] = {"uv": [0, 0, h, w], "texture": "#" + side, "rotation": 90}
        else:
            faces[name] = {"uv": [0, 0, w, h], "texture": "#" + side}
    return {"from": [x1, y1, z1], "to": [x2, y2, z2], "faces": faces}


def runes(texture, z, **extra):
    out = []
    for i, x in enumerate((-15, 23)):
        faces = {
            "north": {"uv": [i * 8, 0, i * 8 + 8, 8], "texture": texture},
            "south": {"uv": [i * 8, 0, i * 8 + 8, 8], "texture": texture},
        }
        out.append({"from": [x, 2, 8 - z], "to": [x + 8, 10, 8 + z], "faces": faces, **extra})
    return out


def frame():
    out = []
    for x in (-16, 22):
        out.append(box(x, -16, 2, x + 10, -10, 14, "stone"))
        # Two logs, since a face shows at most one texture's height.
        out.append(box(x + 1, -10, 4, x + 9, 6, 12, "log", "end"))
        out.append(box(x + 1, 6, 4, x + 9, 22, 12, "log", "end"))
    # A step in each upper corner, so the opening is not a plain rectangle.
    out.append(box(-7, 16, 5, -1, 22, 11, "beam", "beam_end"))
    out.append(box(17, 16, 5, 23, 22, 11, "beam", "beam_end"))
    for x in (-16, 0, 16):
        out.append(box(x, 22, 3, x + 16, 30, 13, "beam", "beam_end", "x"))
    out.append(box(-8, 23, 2, 8, 29, 14, "board"))
    out.append(box(8, 23, 2, 24, 29, 14, "board"))
    # The posts end in plain horns above the beam.
    for x in (-15, 25):
        out.append(box(x, 30, 5, x + 6, 32, 11, "log", "end"))
    return out + runes("#rune", 4.02)


def light():
    face = {"uv": [3, 10 / 3, 13, 16], "texture": "#light"}
    pane = {
        "from": [-7, -16, 8],
        "to": [23, 22, 8],
        "faces": {"north": face, "south": face},
        "light_emission": 15,
        "shade": False,
    }
    return [pane, *runes("#rune", 4.04, light_emission=15, shade=False)]


def rune_texture(colour):
    img = Image.new("RGBA", (16, 16))
    for n, glyph in enumerate(RUNES):
        for y, row in enumerate(glyph):
            for x, ch in enumerate(row):
                if ch == "#":
                    img.putpixel((n * 8 + x, y), colour + (255,))
    return img


SIZE, FRAMES = 48, 16


def light_texture():
    """Streaks of light that rise from the ground like an aurora and fade out below the beam."""
    sheet = Image.new("RGBA", (SIZE, SIZE * FRAMES))
    for f in range(FRAMES):
        t = 2 * math.pi * f / FRAMES
        for x in range(SIZE):
            a = 2 * math.pi * x / SIZE
            # How high each upright streak reaches, in pixels, and how bright it is.
            reach = 27 + 6 * math.sin(5 * a + t) + 4 * math.sin(11 * a - 2 * t)
            streak = 0.5 + 0.3 * math.sin(7 * a + t) + 0.2 * math.sin(13 * a - t)
            for y in range(SIZE):
                left = 1 - y / reach
                if left <= 0:
                    continue
                step = min(3, max(0, int((0.55 * streak + 0.6 * left) * 4)))
                # Four steps of fading, so the edge is made of pixels.
                alpha = math.ceil(min(1, left * 2.2) * 4) / 4
                sheet.putpixel((x, (f + 1) * SIZE - 1 - y), LIGHT[step] + (round(200 * alpha),))
    return sheet


def dump(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n")


def main():
    blocks = ASSETS / "textures/block"
    blocks.mkdir(parents=True, exist_ok=True)
    rune_texture(RUNE_DARK).save(blocks / "portal_runes.png")
    rune_texture(RUNE_LIT).save(blocks / "portal_runes_lit.png")
    light_texture().save(blocks / "portal_light.png")
    dump(blocks / "portal_light.png.mcmeta", {"animation": {"width": SIZE, "height": SIZE, "frametime": 3, "interpolate": True}})
    models = ASSETS / "models"
    carved = {**TEXTURES, "rune": "mineheim_portals:block/portal_runes"}
    lit = {
        "light": "mineheim_portals:block/portal_light",
        "rune": "mineheim_portals:block/portal_runes_lit",
        "particle": TEXTURES["particle"],
    }
    dump(models / "block/wooden_portal.json", {"ambientocclusion": False, "textures": carved, "elements": frame()})
    dump(models / "block/wooden_portal_glow.json", {"ambientocclusion": False, "textures": lit, "elements": light()})
    dump(models / "block/wooden_portal_part.json", {"textures": {"particle": TEXTURES["particle"]}})
    small = [0.2, 0.2, 0.2]
    display = {
        "gui": {"rotation": [20, 205, 0], "scale": [0.31, 0.31, 0.31]},
        "ground": {"translation": [0, 3, 0], "scale": small},
        "fixed": {"rotation": [0, 180, 0], "scale": [0.33, 0.33, 0.33]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.7, -3.1], "scale": small},
        "firstperson_righthand": {"rotation": [0, 35, 0], "translation": [0, -0.8, 0], "scale": small},
    }
    dump(
        models / "item/wooden_portal.json",
        {"parent": "mineheim_portals:block/wooden_portal", "gui_light": "side", "display": display},
    )


if __name__ == "__main__":
    main()
