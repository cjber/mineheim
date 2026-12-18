"""Sets the pack's title over the header frame the capture gametest took, for the top of the store pages and
README. Reads capture/build/run/clientGameTest/screenshots/header.png and writes media/header.png.

The frame is a real capture; this only darkens the sky behind the title a little and sets the title and a
tagline in Metamorphous by Sorkin Type (SIL Open Font License, scripts/fonts/OFL.txt)."""

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
FRAME = ROOT / "capture/build/run/clientGameTest/screenshots/header.png"
FONT = ROOT / "scripts/fonts/Metamorphous-Regular.ttf"
OUT = ROOT / "media/header.png"
TITLE = "Mineheim"
TAGLINE = "A Valheim-style survival modpack"
INK = (250, 234, 204)
SHADE = (16, 12, 28)


def shadow(size: tuple[int, int], draw, blur: float, strength: int) -> Image.Image:
    """A soft dark halo under the text, so it reads on any sky."""
    mask = Image.new("L", size, 0)
    draw(ImageDraw.Draw(mask), strength)
    return mask.filter(ImageFilter.GaussianBlur(blur))


def main(frame: Path = FRAME, out: Path = OUT) -> None:
    image = Image.open(frame).convert("RGB")
    width, height = image.size
    assert (width, height) == (1920, 640), f"header frame must be 1920x640, got {width}x{height}"

    # Darken the top of the sky, fading out before the scene, so the title has contrast.
    fade = Image.linear_gradient("L").resize((1, height))
    fade = fade.point(lambda v: int(140 * max(0.0, 1 - v / 255 / 0.5) ** 1.5)).resize((width, height))
    image = Image.composite(Image.new("RGB", image.size, SHADE), image, fade)

    title_font = ImageFont.truetype(str(FONT), 156)
    tag_font = ImageFont.truetype(str(FONT), 40)
    measure = ImageDraw.Draw(image)
    tb = measure.textbbox((0, 0), TITLE, font=title_font)
    gb = measure.textbbox((0, 0), TAGLINE, font=tag_font)
    title_at = ((width - (tb[2] - tb[0])) // 2 - tb[0], 34 - tb[1])
    tag_at = ((width - (gb[2] - gb[0])) // 2 - gb[0], title_at[1] + tb[3] + 16 - gb[1])

    def text(draw: ImageDraw.ImageDraw, fill) -> None:
        draw.text(title_at, TITLE, font=title_font, fill=fill)
        draw.text(tag_at, TAGLINE, font=tag_font, fill=fill)

    halo = shadow(image.size, text, 10, 170)
    image = Image.composite(Image.new("RGB", image.size, SHADE), image, halo)
    text(ImageDraw.Draw(image), INK)

    out.parent.mkdir(exist_ok=True)
    image.save(out, optimize=True)
    print(f"wrote {out}")


if __name__ == "__main__":
    main(*(Path(a) for a in sys.argv[1:3]))
