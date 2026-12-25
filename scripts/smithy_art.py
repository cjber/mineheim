"""Draws the smith's forge: its block and item models, the coals, the fire door and the screen.
Writes into smithy/src/main/resources. The stone, copper, log and anvil are Minecraft's own textures."""

import json
import random
from pathlib import Path

from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parent.parent / "smithy/src/main/resources/assets/mineheim_smithy"

TEXTURES = {
    "stone": "minecraft:block/cobblestone",
    "copper": "minecraft:block/cut_copper",
    "log": "minecraft:block/spruce_log",
    "log_end": "minecraft:block/spruce_log_top",
    "iron": "minecraft:block/anvil",
    "coals": "mineheim_smithy:block/forge_coals",
    "door": "mineheim_smithy:block/forge_door",
    "particle": "minecraft:block/cobblestone",
}

SIDES = ("north", "south", "east", "west")

# From cold coal to white heat.
HEAT = [(34, 30, 32), (74, 30, 20), (150, 52, 16), (222, 104, 24), (250, 186, 66)]

# The fire door on an 8 x 7 grid: s its stone edge, then steps of HEAT.
DOOR = [
    "..ssss..",
    ".s0000s.",
    "s000000s",
    "s001100s",
    "s012210s",
    "s123321s",
    "s234432s",
]
DOOR_EDGE = (62, 62, 62)


def box(start, end, side, top=None, faces=SIDES + ("up", "down")):
    """A box whose textures follow its place in the block, as Minecraft does for faces without a uv."""
    textures = {name: side if name in SIDES or top is None else top for name in faces}
    return {"from": start, "to": end, "faces": {name: {"texture": "#" + t} for name, t in textures.items()}}


def forge():
    lit = {"light_emission": 12, "shade": False}
    return [
        box([0, 0, 0], [16, 9, 16], "stone"),
        box([0, 9, 12], [16, 16, 16], "stone"),
        # The hearth on the right hand side, with a hood over the coals.
        box([7, 14, 5], [16, 16, 12], "copper"),
        box([7, 9, 1], [16, 10, 2], "copper"),
        box([7, 9, 2], [8, 10, 12], "copper"),
        box([15, 9, 2], [16, 10, 12], "copper"),
        {**box([8, 9, 2], [15, 9.5, 12], "coals", faces=("up",)), **lit},
        {
            "from": [8, 1, -0.02],
            "to": [16, 8, 0],
            "faces": {"north": {"uv": [0, 0, 8, 7], "texture": "#door"}},
            **lit,
        },
        # The anvil on its log.
        box([1, 9, 2], [6, 12, 11], "log", "log_end"),
        box([2, 12, 4], [5, 13, 9], "iron"),
        box([1.5, 13, 2], [5.5, 15, 11], "iron"),
    ]


def coals_texture(frames=4):
    """Lumps of coal two pixels wide that glow and dim in turn."""
    dice = random.Random(4)
    sheet = Image.new("RGB", (16, 16 * frames))
    for y in range(0, 16, 2):
        for x in range(0, 16, 2):
            heat = dice.choice((0, 1, 2, 2, 3, 3))
            phase = dice.randrange(frames)
            for f in range(frames):
                step = heat + (f == phase)
                for px, py, up in ((0, 0, 1), (1, 0, 0), (0, 1, 0), (1, 1, -1)):
                    sheet.putpixel((x + px, f * 16 + y + py), HEAT[max(0, min(4, step + up))])
    return sheet


def door_texture():
    img = Image.new("RGBA", (16, 16))
    for y, row in enumerate(DOOR):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), (DOOR_EDGE if ch == "s" else HEAT[int(ch)]) + (255,))
    return img


def screen_texture(width=176, height=196):
    """The usual grey container panel with one slot for the item and the player's inventory."""
    img = Image.new("RGBA", (256, 256))
    draw = ImageDraw.Draw(img)
    black, light, shade, panel = (0, 0, 0, 255), (255, 255, 255, 255), (85, 85, 85, 255), (198, 198, 198, 255)
    draw.rounded_rectangle((0, 0, width - 1, height - 1), 3, fill=black)
    draw.rectangle((1, 1, width - 4, height - 4), fill=light)
    draw.rectangle((3, 3, width - 2, height - 2), fill=shade)
    draw.rectangle((3, 3, width - 4, height - 4), fill=panel)
    for corner in ((1, 1), (width - 2, height - 2)):
        img.putpixel(corner, black)
    for corner in ((width - 3, 2), (2, height - 3)):
        img.putpixel(corner, panel)

    def slot(x, y):
        draw.rectangle((x - 1, y - 1, x + 16, y + 16), fill=(55, 55, 55, 255))
        draw.rectangle((x, y, x + 16, y + 16), fill=light)
        draw.rectangle((x, y, x + 15, y + 15), fill=(139, 139, 139, 255))
        for corner in ((x + 16, y - 1), (x - 1, y + 16)):
            img.putpixel(corner, (139, 139, 139, 255))

    slot(17, 32)
    for column in range(9):
        for row in range(3):
            slot(8 + column * 18, 114 + row * 18)
        slot(8 + column * 18, 172)
    return img


def dump(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n")


def main():
    blocks, screens = ASSETS / "textures/block", ASSETS / "textures/gui/container"
    for folder in (blocks, screens):
        folder.mkdir(parents=True, exist_ok=True)
    coals_texture().save(blocks / "forge_coals.png")
    dump(blocks / "forge_coals.png.mcmeta", {"animation": {"frametime": 12, "interpolate": True}})
    door_texture().save(blocks / "forge_door.png")
    screen_texture().save(screens / "forge.png")
    model = "mineheim_smithy:block/forge"
    dump(
        ASSETS / "models/block/forge.json",
        {"parent": "minecraft:block/block", "textures": TEXTURES, "elements": forge()},
    )
    turns = {"north": 0, "east": 90, "south": 180, "west": 270}
    variants = {f"facing={name}": {"model": model, "y": turn} for name, turn in turns.items()}
    dump(ASSETS / "blockstates/forge.json", {"variants": variants})
    dump(ASSETS / "items/forge.json", {"model": {"type": "minecraft:model", "model": model}})


if __name__ == "__main__":
    main()
