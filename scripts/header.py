"""Sets the pack's title over the header frame the capture gametest took, for the top of the store pages and
README. Reads capture/build/run/clientGameTest/screenshots/header.png and writes media/header.png. With --card OUT,
draws the same lettering alone on a clear 1920x1080 frame instead, for the title card scripts/film.sh lays over
the film's first shot.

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
SHADOW = (24, 14, 12)


def letter(
    image: Image.Image, centre_x: int, top: int, title_size: int, tag_size: int, ink=INK, glow=GLOW
) -> Image.Image:
    """Sets the title and tagline centred on centre_x, in ink over a soft glow."""
    title_font = ImageFont.truetype(str(FONT), title_size)
    tag_font = ImageFont.truetype(str(FONT), tag_size)
    measure = ImageDraw.Draw(image)
    tb = measure.textbbox((0, 0), TITLE, font=title_font)
    gb = measure.textbbox((0, 0), TAGLINE, font=tag_font)
    title_at = (centre_x - (tb[2] - tb[0]) // 2 - tb[0], top - tb[1])
    tag_at = (centre_x - (gb[2] - gb[0]) // 2 - gb[0], title_at[1] + tb[3] + tag_size * 14 // 38 - gb[1])

    def text(draw: ImageDraw.ImageDraw, fill) -> None:
        draw.text(title_at, TITLE, font=title_font, fill=fill)
        draw.text(tag_at, TAGLINE, font=tag_font, fill=fill)

    halo = Image.new("L", image.size, 0)
    text(ImageDraw.Draw(halo), 130)
    halo = halo.filter(ImageFilter.GaussianBlur(title_size * 16 // 140))
    light = Image.new(image.mode, image.size, glow)
    if image.mode == "RGBA":
        light.putalpha(halo)
        image = Image.alpha_composite(image, light)
        text(ImageDraw.Draw(image), ink + (255,))
    else:
        image = Image.composite(light, image, halo)
        text(ImageDraw.Draw(image), ink)
    return image


def header(frame: Path = FRAME, out: Path = OUT) -> None:
    image = Image.open(frame).convert("RGB")
    width, height = image.size
    assert (width, height) == (1920, 640), f"header frame must be 1920x640, got {width}x{height}"

    # A subtle wash of the sky's own light fades in from the left edge and calms the clouds behind the
    # title. The frame looks into the sunset: open sky on the left, the cog and longhouse on the right.
    wash = Image.linear_gradient("L").rotate(90, expand=True).resize((width, height))
    wash = wash.point(lambda v: int(70 * max(0.0, (0.58 - v / 255) / 0.58) ** 1.6))
    image = Image.composite(Image.new("RGB", image.size, GLOW), image, wash)
    image = letter(image, 470, 70, 140, 38)

    out.parent.mkdir(exist_ok=True)
    image.save(out, optimize=True)
    print(f"wrote {out}")


def card(out: Path) -> None:
    # Light lettering over a soft shadow reads over whatever the shot shows behind it.
    image = letter(Image.new("RGBA", (1920, 1080), (0, 0, 0, 0)), 960, 150, 180, 48, GLOW, SHADOW)
    out.parent.mkdir(parents=True, exist_ok=True)
    image.save(out)
    print(f"wrote {out}")


if __name__ == "__main__":
    if sys.argv[1:2] == ["--card"]:
        card(Path(sys.argv[2]))
    else:
        header(*(Path(a) for a in sys.argv[1:3]))
