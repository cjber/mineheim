"""Draws the Mineheim pack icon: the healing mead bottle, the pack's own sprite, scaled 25x with
nearest-neighbour onto a plain background. Writes media/icon-400.png. Run scripts/mead_art.py first."""

from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SPRITE = ROOT / "mead/src/main/resources/assets/mineheim_mead/textures/item/healing_mead.png"
BACKGROUND = (31, 42, 51)
SCALE = 25


def main() -> None:
    sprite = Image.open(SPRITE).convert("RGBA")
    assert sprite.size == (16, 16), "sprite must be 16x16"
    image = Image.new("RGBA", (400, 400), BACKGROUND + (255,))
    image.alpha_composite(sprite.resize((16 * SCALE, 16 * SCALE), Image.NEAREST))
    out = ROOT / "media" / "icon-400.png"
    out.parent.mkdir(exist_ok=True)
    image.convert("RGB").save(out)
    print(out)


if __name__ == "__main__":
    main()
