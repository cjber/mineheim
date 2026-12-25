"""Draws the raven of the raiders' banner, for banners and for shields. Writes into
wilds/src/main/resources. Minecraft colours the white itself."""

from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "wilds/src/main/resources/assets/mineheim_wilds"

BANNER = (
    ".......####.......",
    ".....###.##.......",
    "....#######.......",
    "##.....####.....##",
    "###...######...###",
    "####.########.####",
    "##################",
    "##################",
    "#.##############.#",
    "..#.##########.#..",
    "....#.######.#....",
    "......######......",
    ".......####.......",
    "......######......",
    ".....##.##.##.....",
    "....##..##..##....",
)
SHIELD = (
    "...###....",
    "..##.#....",
    "....##....",
    "#..####..#",
    "##########",
    "##########",
    "#.######.#",
    "...####...",
    "....##....",
    "...####...",
    "..#.##.#..",
)


def draw(rows, corners, folder):
    image = Image.new("RGBA", (64, 64))
    for left, top in corners:
        for y, row in enumerate(rows):
            for x, cell in enumerate(row):
                if cell == "#":
                    # The feathers' lower edges are a little darker.
                    edge = y + 1 == len(rows) or rows[y + 1][x] != "#"
                    shade = 214 if edge else 242
                    image.putpixel((left + x, top + y), (shade, shade, shade, 255))
    path = ASSETS / "textures/entity" / folder / "raven.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


# The front and the back of the cloth.
draw(BANNER, ((2, 10), (23, 10)), "banner")
draw(SHIELD, ((2, 6),), "shield")
