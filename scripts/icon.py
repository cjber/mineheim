"""Draws the Mineheim pack icon: a Viking round shield over a crossed bearded battleaxe on a plain
fjord-slate background, hand-placed on a 40x40 pixel grid and scaled 10x with nearest-neighbour to
400x400. Writes media/icon-400.png."""

from __future__ import annotations

import math
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
GRID = 40
SCALE = 10
BACKGROUND = (24, 34, 44)


def draw_icon() -> Image.Image:
    img = Image.new("RGB", (GRID, GRID), BACKGROUND)
    px = img.load()

    def put(x: int, y: int, c: tuple[int, int, int]) -> None:
        if 0 <= x < GRID and 0 <= y < GRID:
            px[x, y] = c

    out = (16, 20, 26)
    steel_d = (96, 108, 120)
    steel_m = (148, 162, 176)
    steel_l = (206, 220, 232)
    steel_hi = (238, 246, 252)
    wood_d = (84, 52, 28)
    wood_m = (126, 80, 44)
    wood_l = (164, 112, 66)
    red_d = (128, 32, 30)
    red_m = (176, 48, 42)
    red_l = (212, 74, 60)
    gold_d = (158, 112, 36)
    gold_m = (212, 162, 58)
    gold_l = (244, 206, 98)

    # Diagonal Viking battleaxe shaft behind the shield (with clean 3px corner margins).
    for t in range(-15, 16):
        cx = 20 + t
        cy = 20 - t
        for dx, dy, col in [
            (-1, -1, out),
            (1, 1, out),
            (0, -1, wood_l),
            (0, 0, wood_m),
            (1, 0, wood_d),
        ]:
            put(cx + dx, cy + dy, col)

    # Iron pommel at bottom-left.
    for dx in range(-2, 3):
        for dy in range(-2, 3):
            if abs(dx) + abs(dy) <= 2:
                put(6 + dx, 34 + dy, steel_l if dx + dy < 0 else steel_d)

    # Curved bearded axe blade at top-right.
    for x in range(25, 36):
        for y in range(4, 16):
            dx, dy = x - 28, y - 9
            r2 = dx * dx + dy * dy
            if 10 <= r2 <= 40 and x >= 27 and (x + y) >= 34:
                if r2 >= 30:
                    put(x, y, steel_hi if y < 9 else steel_l)
                elif r2 >= 19:
                    put(x, y, steel_m)
                else:
                    put(x, y, steel_d)

    # Outline the axe blade and pommel against the background.
    snap = [[px[x, y] for y in range(GRID)] for x in range(GRID)]
    for x in range(GRID):
        for y in range(GRID):
            if snap[x][y] == BACKGROUND:
                for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                    if 0 <= nx < GRID and 0 <= ny < GRID and snap[nx][ny] not in (BACKGROUND, out):
                        put(x, y, out)
                        break

    # Round Viking shield centred at (19.5, 20.5).
    scx, scy = 19.5, 20.5
    for y in range(GRID):
        for x in range(GRID):
            dx, dy = x - scx, y - scy
            r = math.hypot(dx, dy)
            if r <= 13.8:
                if r > 12.7:
                    put(x, y, out)
                elif r > 11.0:
                    ang = dx - dy
                    put(x, y, steel_l if ang < -4 else (steel_m if ang < 5 else steel_d))
                elif r > 10.2:
                    put(x, y, out)
                else:
                    is_red = (dx * dy) < 0
                    seam = int(x - 1) % 4 == 0
                    grain = (x * 3 + y) % 7 == 0
                    lit = (dx + dy) < -2
                    dark = (dx + dy) > 5
                    if seam:
                        c = (90, 24, 22) if is_red else (120, 82, 26)
                    elif is_red:
                        c = red_l if (lit and not grain) else (red_d if dark else red_m)
                    else:
                        c = gold_l if (lit and not grain) else (gold_d if dark else gold_m)
                    put(x, y, c)

    # Eight iron rim rivets.
    for k in range(8):
        a = k * math.pi / 4.0
        put(int(round(scx + 11.8 * math.cos(a))), int(round(scy + 11.8 * math.sin(a))), steel_hi)

    # Raised iron shield boss.
    for y in range(GRID):
        for x in range(GRID):
            dx, dy = x - scx, y - scy
            r = math.hypot(dx, dy)
            if r <= 4.4:
                if r > 3.5:
                    put(x, y, out)
                elif r <= 1.5 and dx <= 0 and dy <= 0:
                    put(x, y, steel_hi)
                elif dx + dy < 0:
                    put(x, y, steel_l)
                elif dx + dy < 2.2:
                    put(x, y, steel_m)
                else:
                    put(x, y, steel_d)

    return img.resize((GRID * SCALE, GRID * SCALE), Image.Resampling.NEAREST)


def main() -> None:
    out = ROOT / "media" / "icon-400.png"
    out.parent.mkdir(exist_ok=True)
    draw_icon().save(out, optimize=True)
    print(out)


if __name__ == "__main__":
    main()
