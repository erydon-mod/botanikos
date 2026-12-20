"""Paint the wisteria's repeating bark, canopy and cutout atlases (Pillow)."""

from math import ceil, cos, floor, hypot, pi, sin, tau
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw


TEXTURES = Path(__file__).resolve().parents[2] / "src/main/resources/assets/botanikos/textures/block"
GREEN = [(6, 17, 13), (10, 28, 17), (16, 40, 22), (23, 54, 26), (33, 67, 31),
         (46, 83, 39), (65, 100, 47), (91, 117, 58), (123, 138, 79)]
WOOD = [(31, 24, 20), (53, 44, 37), (77, 65, 54), (102, 90, 74),
        (129, 115, 94), (159, 143, 117)]
LILAC = [(44, 33, 70), (61, 45, 97), (84, 63, 127), (105, 83, 153),
         (129, 104, 175), (154, 126, 193), (179, 153, 210), (204, 182, 225),
         (225, 208, 236), (247, 236, 247)]
PEARL = [(73, 86, 85), (98, 112, 112), (124, 141, 139), (151, 165, 167),
         (178, 190, 190), (201, 209, 205), (222, 226, 217), (239, 240, 228),
         (251, 249, 236), (255, 255, 249)]


def ink(palette, tone):
    tone = max(0, min(tone, len(palette) - 1))
    i = min(floor(tone), len(palette) - 2)
    return tuple(round(a + (b - a) * (tone - i)) for a, b in zip(palette[i], palette[i + 1]))


def bark():
    """Follow twisting grain around old branch scars. Wrap scars and grain at both seams."""
    tile = Image.new("RGB", (64, 64))
    rng = Random(9056)
    knots = [(10, 17, 3.8, 6.4, 0.25), (44, 42, 3, 5, -0.3), (59, 3, 2, 3.7, 0.5)]
    for y in range(64):
        v = y * tau / 64
        for x in range(64):
            u = x * tau / 64
            twist = u + 0.29 * sin(v + 0.85 * sin(u)) + 0.09 * sin(3 * v - u)
            scar = 0
            for cx, cy, width, height, lean in knots:
                dy = (y - cy + 32) % 64 - 32
                dx = (x - cx - lean * dy + 32) % 64 - 32
                radius = hypot(dx / width, dy / height)
                if radius < 1.8:
                    twist -= dx * (1.8 - radius) ** 2 * 0.11
                    scar = 0.9 * sin(11 * radius - 1.7) * (1.8 - radius)
                    scar -= 2.2 * max(0, 1 - 2.7 * radius)
            grain = 8 * twist + 0.8 * sin(5 * u + v) + rng.uniform(-0.31, 0.31)
            # Deep, interrupted fissures beside raised strips of pale wood.
            crack = max(0, cos(grain)) ** 7 * (1.25 + 0.86 * sin(3 * v + twist))
            value = 2.65 + 0.68 * sin(grain) - crack + scar
            value += 0.45 * sin(18 * twist + 2 * sin(3 * v)) + 0.22 * sin(28 * twist)
            value += 0.5 * sin(3 * twist - v) + rng.uniform(-0.53, 0.53)
            warmth = 0.65 * sin(4 * twist + 2 * v) + 0.35 * cos(7 * twist - v)
            r, g, b = ink(WOOD, value)
            tile.putpixel((x, y), (round(r + 10 * warmth), g, round(b - 10 * warmth)))
    return tile


def leaflet(draw, rng, base, angle, length, tone):
    """Pointed blade with a crease, folded halves and a small cast shadow."""
    x, y = base
    dx, dy = sin(angle), cos(angle)
    width = length * rng.uniform(0.19, 0.265)
    bend = rng.uniform(-0.23, 0.23)
    pixels = []
    for py in range(floor(y - length), ceil(y + length) + 1):
        for px in range(floor(x - length), ceil(x + length) + 1):
            along = ((px - x) * dx + (py - y) * dy) / length
            if not 0 < along < 1:
                continue
            across = ((px - x) * dy - (py - y) * dx) / width + bend * sin(pi * along)
            edge = abs(across) / (sin(pi * along) ** 0.72 * (1.15 - 0.42 * along))
            if edge > 1:
                continue
            light = (0.62 if across < 0 else -0.35) + rng.uniform(-0.23, 0.23)
            if abs(across) * width < 0.44 and along < 0.83:
                light = 1.2
            value = tone + light - 0.95 * edge ** 4 - 1.2 * (1 - along) ** 4
            draw.point((px, py + 1), ink(GREEN, tone - 2.35))
            pixels.append(((px, py), ink(GREEN, value)))
    for pixel, colour in pixels:
        draw.point(pixel, colour)


def shoot(draw, rng, start, tilt, arc, span, reach, pairs, tone):
    """A pinnate shoot with opposing pairs and a single terminal leaf."""
    def position(t):
        across = arc * sin(pi * t)
        return (start[0] + span * t * sin(tilt) + across * cos(tilt),
                start[1] + span * t * cos(tilt) - across * sin(tilt))

    draw.line([position(i / 16) for i in range(17)], ink(GREEN, tone - 0.75))
    for i in range(pairs):
        t = 0.12 + 0.77 * i / (pairs - 1)
        for side in (-1, 1):
            base = position(t + rng.uniform(-0.024, 0.024))
            angle = tilt + side * (1.45 - 0.52 * t + rng.uniform(-0.17, 0.17))
            size = reach * (0.75 + 0.25 * sin(pi * t)) * rng.uniform(0.88, 1.06)
            leaflet(draw, rng, base, angle, size, tone + rng.uniform(-0.64, 0.64))
    leaflet(draw, rng, position(0.99), tilt - 1.8 * arc / span, reach * 0.85, tone + 0.6)


def leaves():
    rng = Random(53156)
    tile = Image.new("RGBA", (64, 64))
    positions = [(x * 16 + rng.randrange(16), y * 16 + rng.randrange(16))
                 for y in range(4) for x in range(4)]
    rng.shuffle(positions)
    for i, (x, y) in enumerate(positions):
        sprite = Image.new("RGBA", (64, 64))
        shoot(ImageDraw.Draw(sprite), rng, (32, 32), rng.uniform(-1.12, 1.12),
              rng.uniform(-2.5, 2.5), rng.uniform(16, 22), rng.uniform(8, 10), 4, 2.3 + 0.15 * i)
        # Wrap whole shoots, preserving their overlap order on all four edges.
        for ox in (x - 32, x + 32 if x < 32 else x - 96):
            for oy in (y - 32, y + 32 if y < 32 else y - 96):
                tile.alpha_composite(sprite, (ox, oy))
    return tile


def spray(draw, index):
    rng = Random(4811 + index)
    arc = (-7, 5, -4, 8)[index]
    shoot(draw, rng, (32, 1), arc * -0.012, arc, 44, 21, 5 + index % 2, 3.95 + 0.18 * index)


def flowers(draw, index, palette=LILAC):
    """One pendent raceme on a narrow card. Coordinates are in 24 by 64 units."""
    rng = Random(3984 + index)
    offset = (0.1, -0.58, 0.25, -0.31)[index]
    lean = (-2.2, 1.6, -0.9, 2.5)[index]

    def xy(x, y):
        return round(31.5 + x * 64 / 24), round(y)

    def axis(t):
        return lean * t + 0.7 * sin(pi * t * 1.8) * (-1 if index % 2 else 1), 1 + 58 * t

    stem = (53, 82, 34)
    draw.line([xy(*axis(i / 20)) for i in range(21)], stem, width=2)
    blossoms = []
    count = (35, 30, 38, 33)[index]
    for i in range(count):
        t = i / (count - 1)
        angle = index + 2.4 * i + rng.uniform(-0.31, 0.31)
        depth = cos(angle)
        x, y = axis(t)
        radius = (6.8 + rng.uniform(-0.6, 0.6)) * (1 - t ** 1.43)
        bx = x + radius * sin(angle)
        by = y + 3.6 + rng.uniform(-0.9, 0.9) if t < 0.86 else y + 0.65
        size = (1 - 0.69 * t ** 1.64) * rng.uniform(0.81, 1.08)
        draw.line([xy(x, y), xy(bx, by)], stem)
        blossoms.append((depth, bx, by, size, t, sin(angle)))

    for depth, x, y, size, t, side in sorted(blossoms):
        tone = 4.1 + offset + depth - 1.35 * t + rng.uniform(-0.57, 0.57)

        def petal(points, light):
            polygon = [xy(x + size * (u + side * v * 0.18), y + size * v) for u, v in points]
            draw.polygon(polygon, ink(palette, tone + light))

        # Keel, paired wings, broad upright standard and a pale eye.
        petal([(-1.5, 0), (1.6, 0.2), (1.2, 3.4), (-0.1, 5.2), (-1.4, 3.6)], -1.5)
        petal([(-1.2, 0), (0.7, 1.7), (0, 4.8), (-1.4, 2.8)], 0.4)
        if t < 0.81:
            petal([(-3.6, 0.5), (3.6, 0), (2.6, 2.9), (0.3, 1.6), (-2.7, 3.1)], -0.7)
            petal([(-3.7, 0), (-2.7, -1.6), (-1.4, -1.9), (0, -1), (1.8, -2),
                   (3.5, -1.4), (3.6, 0), (1.2, 1.5), (-1.7, 1.4)], 1.3)
            petal([(-3.5, 0), (-2.6, -1.6), (-1.4, -1.9), (-0.1, -0.7), (-2.2, -0.75)], 2.35)
            petal([(-0.8, 0.7), (0.9, 0.5), (0, 1.6)], 3.0)


def atlas(painter):
    sheet = Image.new("RGBA", (128, 128))
    for index in range(4):
        cell = Image.new("RGBA", (64, 64))
        painter(ImageDraw.Draw(cell), index)
        x0, y0, x1, y1 = cell.getbbox()
        assert x0 >= 1 and y0 == 1 and max(x1, y1) <= 63, (painter.__name__, index, cell.getbbox())
        sheet.paste(cell, (index % 2 * 64, index // 2 * 64))
    return sheet


if __name__ == "__main__":
    for name, image in (("bark", bark()), ("leaves", leaves()),
                        ("spray", atlas(spray)), ("flowers", atlas(flowers)),
                        ("flowers_white", atlas(lambda draw, i: flowers(draw, i, PEARL)))):
        image.save(TEXTURES / f"wisteria_{name}.png")
