"""Sets the pack's title over the header frame the capture gametest took, for the top of the store pages and
README. Reads capture/build/run/clientGameTest/screenshots/header.png and writes media/header.png.

The frame is a real capture; this only sets the title and a tagline over its sky, with a subtle wash from the
left and a soft glow behind the lettering, in Metamorphous by Sorkin Type (SIL Open Font License, scripts/fonts/OFL.txt)."""

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
FRAME = ROOT / "capture/build/run/clientGameTest/screenshots/header.png"
FONT = ROOT / "scripts/fonts/Metamorphous-Regular.ttf"
OUT = ROOT / "media/header.png"
TITLE = "Mineheim"
# Metamorphous draws "u" like "v", so the tagline avoids it.
TAGLINE = "Food, stamina, sailing and mead"
INK = (48, 26, 22)
GLOW = (255, 236, 200)
# The frame looks into the sunset: open sky on the left, the cog and longhouse on the right.
CENTRE_X = 470
TOP = 70


def main(frame: Path = FRAME, out: Path = OUT) -> None:
    image = Image.open(frame).convert("RGB")
    width, height = image.size
    assert (width, height) == (1920, 640), f"header frame must be 1920x640, got {width}x{height}"

    title_font = ImageFont.truetype(str(FONT), 140)
    tag_font = ImageFont.truetype(str(FONT), 38)
    measure = ImageDraw.Draw(image)
    tb = measure.textbbox((0, 0), TITLE, font=title_font)
    gb = measure.textbbox((0, 0), TAGLINE, font=tag_font)
    title_at = (CENTRE_X - (tb[2] - tb[0]) // 2 - tb[0], TOP - tb[1])
    tag_at = (CENTRE_X - (gb[2] - gb[0]) // 2 - gb[0], title_at[1] + tb[3] + 14 - gb[1])

    def text(draw: ImageDraw.ImageDraw, fill) -> None:
        draw.text(title_at, TITLE, font=title_font, fill=fill)
        draw.text(tag_at, TAGLINE, font=tag_font, fill=fill)

    # A subtle wash of the sky's own light fades in from the left edge and calms the clouds behind the
    # title, then a soft glow behind the dark lettering keeps it readable.
    wash = Image.linear_gradient("L").rotate(90, expand=True).resize((width, height))
    wash = wash.point(lambda v: int(70 * max(0.0, (0.58 - v / 255) / 0.58) ** 1.6))
    image = Image.composite(Image.new("RGB", image.size, GLOW), image, wash)
    halo = Image.new("L", image.size, 0)
    text(ImageDraw.Draw(halo), 130)
    halo = halo.filter(ImageFilter.GaussianBlur(16))
    image = Image.composite(Image.new("RGB", image.size, GLOW), image, halo)
    text(ImageDraw.Draw(image), INK)

    out.parent.mkdir(exist_ok=True)
    image.save(out, optimize=True)
    print(f"wrote {out}")


if __name__ == "__main__":
    main(*(Path(a) for a in sys.argv[1:3]))
