"""Draws the MineHeim pack icon: a hearth fire under a longhouse gable, as 20x20 pixel art
scaled to 400x400 on a plain background. Writes media/icon-400.png."""

from pathlib import Path

from PIL import Image

COLOURS = {
    ".": (31, 42, 51),  # background
    "R": (122, 84, 50),  # roof timber
    "r": (86, 58, 34),  # roof timber shade
    "W": (66, 46, 28),  # wall post
    "S": (110, 110, 116),  # hearth stone
    "L": (101, 67, 38),  # log
    "l": (168, 128, 82),  # log end
    "O": (232, 110, 30),  # flame
    "Y": (250, 196, 60),  # flame core
    "H": (255, 240, 170),  # flame heart
}

ART = """
......R......R......
.......R....R.......
........RRRR........
.......RrrrrR.......
......Rr....rR......
.....Rr......rR.....
....Rr........rR....
...Rr..........rR...
..Rr.....O......rR..
.Rr......OO......rR.
Rr..W...OOO....W..rR
r...W...OYOO...W...r
....W..OOYYO...W....
....W..OYYYOO..W....
....W.OOYHYYO..W....
....W.OYHHHYO..W....
....W.lLLLLLl..W....
....W..lL..Ll..W....
....WSSSSSSSSSSW....
....................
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
