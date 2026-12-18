"""Draws the Mineheim pack icon: a painted round shield over two crossed axes, as 20x20 pixel
art scaled to 400x400 on a plain background. Writes media/icon-400.png."""

from pathlib import Path

from PIL import Image

COLOURS = {
    ".": (31, 42, 51),  # background
    "h": (96, 62, 34),  # axe haft
    "H": (150, 104, 60),  # axe haft light
    "A": (150, 156, 166),  # axe head
    "a": (222, 228, 236),  # axe edge
    "I": (72, 74, 82),  # iron rim
    "i": (196, 170, 96),  # rim rivet
    "R": (168, 36, 32),  # red board
    "W": (226, 214, 188),  # white board
    "B": (110, 114, 124),  # boss
    "b": (176, 180, 190),  # boss light
}

ART = """
.aaa............aaa.
aAAAA..........AAAAa
aAAH............HAAa
aAAhH....II....HhAAa
.a..hHIIIiiIIIHh..a.
.....IIRRRWWWII.....
....IRRRRRWWWWWI....
...IIRRRRRWWWWWII...
...IRRRRRRWWWWWWI...
...IRRRRRbbWWWWWI...
..IiRRRRbBBbWWWWiI..
..IiWWWWbBBbRRRRiI..
...IWWWWWbbRRRRRI...
...IWWWWWWRRRRRRI...
...IIWWWWWRRRRRII...
...HIWWWWWRRRRRIH...
..Hh.IIWWWRRRII.hH..
.Hh...IIIiiIII...hH.
Hh.......II.......hH
h..................h
"""

SCALE = 20


def main() -> None:
    rows = ART.strip("\n").split("\n")
    assert len(rows) == 20 and all(len(row) == 20 for row in rows), "art must be 20x20"
    image = Image.new("RGB", (20, 20))
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            image.putpixel((x, y), COLOURS[key])
    out = Path(__file__).resolve().parent.parent / "media" / "icon-400.png"
    out.parent.mkdir(exist_ok=True)
    image.resize((20 * SCALE, 20 * SCALE), Image.NEAREST).save(out)
    print(out)


if __name__ == "__main__":
    main()
