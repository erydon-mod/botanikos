"""Paint the original topiary sprites at their in-game pixel scale (Pillow)."""

from math import ceil, cos, floor, pi, sin
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw


TEXTURES = Path(__file__).resolve().parents[2] / "src/main/resources/assets/botanikos/textures/block"

# Colours run from the interior of a clipped shoot to the waxy new growth.
PALETTES = {
    "buxus": [(8, 18, 12), (12, 26, 16), (17, 36, 21), (23, 46, 26),
              (31, 57, 31), (42, 69, 37), (54, 80, 43), (68, 91, 51)],
    "yew": [(13, 22, 19), (20, 32, 24), (29, 44, 30), (38, 56, 35),
            (51, 70, 42), (67, 86, 52), (88, 102, 66)],
}


def colour(species, value):
    palette = PALETTES[species]
    value = max(0, min(len(palette) - 1, value))
    index = floor(value)
    fraction = value - index
    return tuple(round(a + (b - a) * fraction)
                 for a, b in zip(palette[index], palette[min(index + 1, len(palette) - 1)]))


def point(x, y, angle, distance):
    return x + cos(angle) * distance, y + sin(angle) * distance


def box_leaf(draw, origin, angle, length, width, tone):
    """Separate neighbouring blades with a small cast shadow, not pale flecks."""
    x, y = origin
    ux, uy = cos(angle), sin(angle)
    blade = []
    for py in range(floor(y - length), ceil(y + length) + 1):
        for px in range(floor(x - length), ceil(x + length) + 1):
            dx, dy = px + 0.5 - x, py + 0.5 - y
            along = (dx * ux + dy * uy) / length
            across = (-dx * uy + dy * ux) / width
            bulge = max(0.4, 0.55 + 0.75 * along)
            edge = abs(2 * along - 1) ** 2.9 + (across / bulge) ** 2
            if edge > 1:
                continue
            value = tone + (0.44 if across < 0 else -0.24)
            if along < 0.16 or edge > 0.90:
                value -= 0.65
            elif abs(across) < 0.19 and 0.2 < along < 0.78:
                value = tone + 0.90
            blade.append(((px, py), colour("buxus", value)))
            draw.point((px, py + 1), colour("buxus", tone - 2.25))
    for pixel, ink in blade:
        draw.point(pixel, ink)


def box_pair(draw, rng, x, y, axis, opening, length, tone):
    # The two blades have separate stalks and small gaps around their outlines.
    # One is slightly more edge-on than its opposite partner.
    for side in (-1, 1):
        heading = axis + side * opening + rng.uniform(-0.12, 0.12)
        base = point(x, y, heading, 0.68)
        reach = length * rng.uniform(0.88, 1.08)
        width = reach * rng.uniform(0.29, 0.36)
        value = tone + rng.uniform(-0.16, 0.16)
        draw.line(((x, y), base), fill=colour("buxus", value - 1.1))
        box_leaf(draw, base, heading, reach, width, value)


def yew_shoot(rng, side, start, axis, length, pairs, needle, light, spacing):
    sprite = Image.new("RGBA", (side, side))
    draw = ImageDraw.Draw(sprite)
    x, y = start
    bend = rng.uniform(-0.34, 0.34)
    for i in range(pairs):
        t = i / pairs
        direction = axis + bend * (t - 0.5)
        nx, ny = point(x, y, direction, length / pairs)
        draw.line(((x, y), (nx, ny)), fill=colour("yew", light - 0.9))
        for sign in (-1, 1):
            angle = direction + sign * rng.uniform(*spacing)
            reach = needle * (1 - 0.38 * t) * rng.uniform(0.84, 1.10)
            mid = point(x, y, angle, reach * 0.56)
            tip = point(*mid, angle - sign * 0.15, reach * 0.44)
            value = light + 0.3 * t + rng.uniform(-0.45, 0.55)
            draw.line(((x, y), mid), fill=colour("yew", value - 0.3))
            draw.line((mid, tip), fill=colour("yew", value + 0.7))
        x, y = nx, ny
    draw.line(((x, y), point(x, y, direction, 1.6)), fill=colour("yew", light + 0.85))
    return sprite


def repeat_stamp(tile, sprite, x, y):
    half = sprite.width // 2
    left, top = x - half, y - half
    shifts = []
    for start in (left, top):
        offsets = [0]
        if start < 0:
            offsets.append(tile.width)
        if start + sprite.width > tile.width:
            offsets.append(-tile.width)
        shifts.append(offsets)
    for dx in shifts[0]:
        for dy in shifts[1]:
            tile.alpha_composite(sprite, (left + dx, top + dy))


def centres(rng, grid, pixels):
    # Layers of growth overlap. Give the outermost leaves enough space that
    # their neighbours read as separate blades, including at tile boundaries.
    anchors = [(round((cx + rng.uniform(0.17, 0.83)) * pixels / grid),
                round((cy + rng.uniform(0.17, 0.83)) * pixels / grid))
               for cy in range(grid) for cx in range(grid)]
    rng.shuffle(anchors)
    return anchors


def foliage(species, rng, blocks=1):
    pixels = 64 * blocks
    tile = Image.new("RGBA", (pixels, pixels))
    if species == "buxus":
        # Each shoot has bare space around its opposite leaf pairs. This is
        # where the player sees the next shoot farther inside the shrub.
        for grid, reach, tone in [(8, 3.90, 3.10), (8, 4.55, 4.15)]:
            for x, y in centres(rng, grid * blocks, pixels):
                sprite = Image.new("RGBA", (32, 32))
                draw = ImageDraw.Draw(sprite)
                axis = rng.uniform(-pi, pi)
                base = point(16, 16, axis, -1.55)
                tip = point(16, 16, axis, 1.55)
                draw.line((base, tip), fill=colour("buxus", tone - 1.5))
                box_pair(draw, rng, *base, axis, 1.38, reach, tone + rng.uniform(-0.16, 0.16))
                box_pair(draw, rng, *tip, axis + rng.uniform(-0.40, 0.40), 0.98, reach * 0.86,
                         tone + rng.uniform(0.12, 0.36))
                repeat_stamp(tile, sprite, x, y)
    else:
        for grid, length, pairs, needle, tone in [(4, 12, 5, 4.8, 2.65), (6, 14, 6, 5.6, 3.65)]:
            for x, y in centres(rng, grid * blocks, pixels):
                axis = rng.uniform(-pi, pi)
                start = point(16, 16, axis, -length / 2)
                sprite = yew_shoot(rng, 32, start, axis, length, pairs, needle,
                                   tone + rng.uniform(-0.35, 0.55), (0.70, 1.04))
                repeat_stamp(tile, sprite, x, y)
    return tile


def stem(rng):
    # Short vertical breaks in grey-brown bark remain legible on a thin stem.
    tile = Image.new("RGB", (64, 64), (86, 76, 57))
    draw = ImageDraw.Draw(tile)
    for _ in range(510):
        x, y = rng.randrange(64), rng.randrange(64)
        length = rng.randrange(2, 13)
        end_x = x + rng.choice((-1, 0, 0, 0, 1))
        shift = rng.randrange(-22, 24)
        ink = (86 + shift, 76 + shift, 57 + shift)
        for dx in (-64, 0, 64):
            for dy in (-64, 0, 64):
                draw.line((x + dx, y + dy, end_x + dx, y + length + dy), fill=ink)
    return tile


def outer_box_leaf(patch):
    # One blade per card. Its stalk meets its partner at the node in the mesh.
    # The square sprite is mapped onto a card about half as wide as it is long.
    blade = Image.new("RGBA", (16, 20))
    draw = ImageDraw.Draw(blade)
    bend, light_side, tone = [(0.95, -1, 4.86), (-0.85, 1, 4.60),
                              (0.50, 1, 5.00), (-1.10, -1, 4.74)][patch]
    draw.line((8, 18, 8, 15), fill=colour("buxus", tone - 1.3))
    for y in range(1, 18):
        along = (17.2 - y) / 16.5
        half_width = 7.7 * (0.52 + 0.58 * along) * (1 - abs(2 * along - 1) ** 2.7) ** 0.5
        spine = 7.6 + bend * sin(pi * along)
        for x in range(16):
            across = (x - spine) / half_width
            if abs(across) > 1 or (patch % 2 == 0 and along > 0.95 and abs(x - spine) < 0.8):
                continue
            lit = across * light_side
            value = tone + 0.28 * along + (0.44 if lit > 0 else -0.36)
            if abs(across) > 0.79 or along < 0.10 or along > 0.94:
                value = tone - 2.17
            elif abs(x - spine) < 0.68 and 0.12 < along < 0.79:
                value = tone + 1.33
            elif 0.29 < lit < 0.61 and 0.5 < along < 0.76:
                value += 0.42
            draw.point((x, y), fill=colour("buxus", value))
    return blade


def sprigs(species, rng):
    atlas = Image.new("RGBA", (64, 64))
    for patch in range(4):
        if species == "buxus":
            sprig = outer_box_leaf(patch)
        else:
            tilt = rng.uniform(-0.18, 0.18)
            sprig = yew_shoot(rng, 24, (12, 21), -pi / 2 + tilt, 16, 6, 8.2, 3.7, (0.72, 1.12))
        packed = sprig.resize((30, 30), Image.Resampling.NEAREST)
        atlas.alpha_composite(packed, (32 * (patch % 2) + 1, 32 * (patch // 2) + 1))
    return atlas


if __name__ == "__main__":
    for name, seed in [("buxus", 71917), ("yew", 19427)]:
        rng = Random(seed)
        foliage(name, rng).save(TEXTURES / f"topiary_{name}.png", optimize=True)
        sprigs(name, rng).save(TEXTURES / f"topiary_{name}_sprig.png", optimize=True)
    stem(Random(95481)).save(TEXTURES / "topiary_stem.png", optimize=True)
    foliage("buxus", Random(167043), blocks=6).save(TEXTURES / "box_edging_repeat.png", optimize=True)
    foliage("yew", Random(176539), blocks=6).save(TEXTURES / "yew_hedge_repeat.png", optimize=True)
