// Regenerate the original 64x cutouts and geometry with Node.js 22.15+.
// Run "node tools/art/ornamental_grasses.cjs" from a Botanikos checkout.
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { deflateSync, crc32 } = require('node:zlib');
const ASSETS = path.resolve(__dirname, '../../src/main/resources/assets/botanikos');
const GRASS = path.join(ASSETS, 'grass');
const TEXTURES = path.join(ASSETS, 'textures/block/ornamental_grass');
const SPECIES = ['pampas_grass', 'dark_fountain_grass', 'pink_miscanthus', 'feather_reed_grass'];
const PAGE = 1024;
const PI = Math.PI,
  { cos, sin, abs, max, min, hypot, floor, round, sqrt, pow } = Math;
const sat = (n, hi = 1) => (n <= 0 ? 0 : n >= hi ? hi : n);
const rgb = (r, g, b) => 0xff000000 | (sat(b, 255) << 16) | (sat(g, 255) << 8) | sat(r, 255);
const shade = (v, l) => rgb((v & 255) * l, ((v >> 8) & 255) * l, ((v >> 16) & 255) * l);
const lerp = (a, b, t) => a + (b - a) * t;
const mix = (a, b, t) =>
  rgb(
    lerp(a & 255, b & 255, t),
    lerp((a >> 8) & 255, (b >> 8) & 255, t),
    lerp((a >> 16) & 255, (b >> 16) & 255, t),
  );
function hash(i) {
  i = Math.imul(i ^ (i >>> 16), 0x7feb352d);
  i = Math.imul(i ^ (i >>> 15), 0x846ca68b);
  return (i ^ (i >>> 16)) >>> 0;
}
function seed(s) {
  return (a = 0, b = 1) => a + ((b - a) * hash((s += 0x9e3779b9 | 0))) / 4294967296;
}
function ramp(list) {
  const p = list
    .split(' ')
    .map((t) => rgb(parseInt(t.slice(0, 2), 16), parseInt(t.slice(2, 4), 16), parseInt(t.slice(4), 16)));
  const book = Array.from({ length: 256 }, (_, i) => {
    const v = (i / 255) * (p.length - 1),
      lo = min(p.length - 2, floor(v));
    return mix(p[lo], p[lo + 1], v - lo);
  });
  return (n) => book[sat(n * 255, 255) | 0];
}
const greens = [
  ramp('0c1714 172a1c 29412a 415d39 67814a 93a362 c3c281 e1cf95'),
  ramp('171f11 292e15 414821 5d6c2d 7d9340 9fa956 c6b966 dfc67c'),
  ramp('091916 122f21 20452d 355e3b 5b834c 89a75e bccc86 e0d99d'),
  ramp('0e1f15 172e1b 2b4924 47662b 708a42 9aa458 c5bc71 e7cf83'),
];
const straw = ramp('342014 53361a 785325 a47939 c99e56 e5be7a f8dda4 fff2cc');
const flowers = [
  ramp('654634 886344 ab8864 c3a583 dcc4a0 ebd8b7 f7e8cc fff6e4 fffdf3'),
  ramp('1b1424 302535 483848 58495b 72637a 90839a afa4b9 cec5d3 e9e1e1'),
  ramp('422e2b 673c3e 89515c 9d636d b87c88 d29aa2 e4b7b8 f6d6cd fff0e5'),
  ramp('503119 735029 936939 b38a52 d2a768 e2c188 efd49f f6e3b8 fff1cb'),
];
// The main plane also carries green blades and stems behind the plumes.
const ivory = new Set(Array.from({ length: 256 }, (_, i) => flowers[0](i / 255) >>> 0));
// A detail stroke either opens a gap or lifts the colour towards warm white.
// Zero leaves the original texel untouched. All finished pixels stay binary.
const GAP = 256;
const silkWhite = rgb(255, 254, 249);

// Coordinates are pixels from the root centre, Y up. Longer blades and
// additional stems fill larger clumps while the brush stays the same width.
function plants(size) {
  const H = (size + 0.5) * 64,
    scale = H / 160,
    W = 2 * Math.ceil(96 * scale);
  function layer(angle, off, w = W, h = H) {
    const px = new Uint32Array(w * h);
    function dot(x, y, v) {
      x = round(x) + (w >> 1);
      y = round(y);
      if (x >= 0 && x < w && y >= 0 && y < h) px[x + y * w] = v;
    }
    function stroke(x, y, a, b, ink, width = 1) {
      const dx = a - x,
        dy = b - y,
        n = max(1, Math.ceil(max(abs(dx), abs(dy)) * 1.34)),
        d = hypot(dx, dy) || 1;
      for (let i = 0; i <= n; ++i) {
        const t = i / n,
          p = x + dx * t,
          q = y + dy * t;
        dot(p, q, ink);
        if (width >= 1.5) dot(p + dy / d, q - dx / d, ink);
      }
    }
    return { px, angle, off, dot, stroke, wings: [] };
  }
  // Foliage is drawn as tapered, folded ribbons on offset see-through sheets.
  function blade(s, r, kind, side, mode) {
    const bush = [68, 84, 76, 43][kind] * scale,
      height = [78, 100, 112, 81][kind] * scale;
    const rootX = side * r(-0.07, 0.37) * bush,
      base = -2;
    const reach = r(0.23, 1),
      outer = reach ** 0.73;
    const tipX = side * bush * (0.05 + outer * 0.99) + r(-4, 4) * scale;
    const bent = mode === 0 ? r(0.8, 1) : mode === 1 ? r(0.27, 0.86) : r(0.05, 0.45);
    const rise = height * (1 - 0.48 * outer ** 2) * r(0.65, 1.16) * (1.1 - 0.28 * bent);
    const tipY = max(2, rise * (1 - 0.96 * bent ** 1.7) + r(-6, 6) * scale);
    const ctrlX = rootX + (tipX - rootX) * r(0.15, 0.49),
      ctrlY = rise * (1.15 + 0.72 * bent);
    const wide = r(0.76, 1.34) * [2.52, 1.62, 2.52, 1.38][kind] * (mode === 0 ? 1.05 : 1);
    const dead = r() < [0.11, 0.15, 0.052, 0.13][kind] && (mode === 0 || r() < 0.28);
    const palette = dead ? straw : greens[kind],
      tone = r(0.18, 0.58) + (mode === 2 ? 0.04 : 0);
    const phase = r(0, 6.28),
      twist = r(3, 8),
      streak = r(0.04, 0.19),
      tipFade = r(0.45, 0.94);
    const total = 2.25 * (abs(ctrlY - base) + abs(ctrlY - tipY) + abs(tipX - rootX));
    const ridge = kind === 2 && r() < 0.7;
    for (let i = 0; i <= total; i++) {
      const t = i / total,
        u = 1 - t,
        x = u * u * rootX + 2 * t * u * ctrlX + t * t * tipX,
        y = u * u * base + 2 * t * u * ctrlY + t * t * tipY;
      const dx = (ctrlX - rootX) * u + (tipX - ctrlX) * t,
        dy = (ctrlY - base) * u + (tipY - ctrlY) * t;
      const l = hypot(dx, dy) || 1,
        fold = sin(t * twist + phase);
      const width = wide * (0.84 + 0.22 * abs(fold)) * (1 - t ** 2.6);
      const value =
        tone +
        0.14 * sat(y / (65 * scale)) -
        0.19 * (1 - sat(y / (44 * scale))) +
        0.055 * fold +
        0.09 * sat((t - tipFade) * 5) +
        r(-0.042, 0.042);
      const main = palette(value);
      if (width > 1.25) {
        s.dot(x - (dy / l) * 0.72, y + (dx / l) * 0.72, palette(value - 0.125));
        if (width > 2.03) s.dot(x + (dy / l) * 0.82, y - (dx / l) * 0.82, palette(value + streak));
      }
      s.dot(x, y, ridge && width > 1.4 ? mix(main, rgb(209, 217, 160), 0.41) : main);
    }
  }
  function stalk(s, r, k, tipX, tipY, length, tilt, light) {
    const dir = tipX < 0 ? -1 : 1;
    const vx = sin(tilt),
      vy = cos(tilt);
    const bx = tipX - length * vx,
      by = tipY - length * vy;
    const rootX = bx * r(0.09, 0.39) + r(-5, 5),
      kneeX = bx - vx * by * r(0.32, 0.52);
    const base = r(-2, 3),
      tint = r(-0.06, 0.06);
    // Slender stalk with slight curvature up into the plume.
    for (let i = 0; i <= by * 2.2; i++) {
      const t = i / (by * 2.2),
        u = 1 - t;
      const x = rootX * u * u + 2 * kneeX * u * t + bx * t * t,
        y = lerp(base, by, t);
      const col = mix(
        greens[k](0.23 + 0.35 * t + tint),
        straw(0.34 + 0.39 * t + tint),
        k === 3 ? t ** 0.65 : 0.65 * t * t,
      );
      if ((k === 0 || k === 2 || (k === 1 && t > 0.5)) && t < 0.997) s.dot(x - dir * 0.91, y, shade(col, 0.7));
      s.dot(x, y, shade(col, r(0.88, 1.1)));
    }
    // A local frame along the flower head, narrower at either end.
    const curl = r(-1.25, 1.25) + (k === 1 ? 1.7 * dir : 0);
    function pt(t, w = 0) {
      const u = w - curl * 4 * t * (1 - t);
      return [bx + length * t * vx + u * vy, by + length * t * vy - u * vx];
    }
    plume(s, r, k, length, light, pt, tipX, tipY);
    return { pt, vx, vy, length, light, curl, tipY, rootX, kneeX, bx, by, base, tint };
  }
  function plume(s, r, k, length, light, pt, tipX, tipY) {
    const pal = flowers[k];
    function silk(t, w, end, extent, col, weight = 1) {
      const [x, y] = pt(t, w),
        [xx, yy] = pt(end, extent);
      s.stroke(x, y, xx, yy, pal(col), weight);
    }
    for (let i = 0; i < length * 1.6; i++) {
      const q = i / (length * 1.6);
      s.dot(...pt(q), pal(0.3 + 0.28 * q + light));
    }
    if (k === 0) {
      // Pampas. Many overlapping short, fleecy tassels in a tapered ivory plume.
      const radius = r(4.8, 7.7);
      for (let i = 0; i < 135; i++) {
        const t = i / 155,
          side = r() < 0.5 ? -1 : 1,
          h = r(0.07, 0.28) * (1 - t * 0.48);
        const extent = side * radius * pow(0.12 + sin(PI * (t + 0.11)), 0.69) * (1 - 0.49 * t) * r(0.54, 1.34);
        const end = min(0.996, t + h);
        const val = 0.33 + 0.28 * t + 0.15 * r() + light - (side > 0 ? 0.085 : 0);
        silk(t, 0, end, extent, val - 0.1, 2);
        silk(t + 0.01, 0.7 * side, end, extent + side * 0.48, val + r(0.01, 0.16));
        if (r() < 0.55)
          silk(t + 0.04, extent * 0.64, min(1, end + 0.04), extent + side * r(0.15, 1.65), val + 0.14);
      }
      for (let i = 0; i < 74; i++) {
        const t = r(0.015, 0.89),
          w = r(-1, 1) * radius * 0.59 * (1 - t);
        silk(t, w, t + r(0.024, 0.13), w + r(-1.4, 1.4), 0.49 + 0.3 * t + r(-0.14, 0.2) + light);
      }
      silk(0.85, 0, 1, 0, 0.84 + light);
    } else if (k === 1) {
      // Fountain grass. A dark seed core with an irregular fringe of silver bristles.
      const radius = r(3.8, 5.6);
      for (let i = 0; i < length * 2.5; i++) {
        const t = i / (length * 2.5),
          w = radius * pow(sin(PI * t), 0.455);
        for (const a of [-1, 1]) {
          const br = w * r(0.59, 1.21),
            end = min(1, t + r(0.024, 0.11));
          silk(t, 0, end, a * br, 0.48 + r(-0.15, 0.19) + light);
          silk(t, 0, lerp(t, end, 0.72), a * br * 0.49, r(0.125, 0.34) + light + 0.04 * t);
          if (r() < 0.56) s.dot(...pt(end, a * br), pal(r(0.58, 0.85) + light));
        }
        s.dot(...pt(t, r(-1.2, 1.2)), pal(r(0.08, 0.34) + light));
      }
    } else if (k === 2) {
      // Miscanthus. Open pink fans, with individual branching filaments.
      const breadth = r(8, 14),
        n = round(r(9, 16));
      for (let a = 0; a < n; a++) {
        const spread = ((a / (n - 1)) * 2 - 1) * breadth;
        const end = 1 - (0.38 * abs(spread)) / breadth - r(0, 0.16),
          start = r(0.0, 0.24);
        const val = light + r(0.23, 0.48),
          sweep = r(-1.7, 1.7);
        let last = pt(start);
        for (let j = 1; j <= 16; j++) {
          const f = j / 16,
            tt = lerp(start, end, f),
            ww = spread * f ** 1.33 + sweep * sin(f * PI);
          const p = pt(tt, ww);
          s.stroke(...last, ...p, pal(val + 0.3 * f + r(-0.14, 0.09)));
          if (f > 0.28 && r() < 0.88) {
            const flake = ww + r(-2.8, 2.8);
            silk(tt, ww, min(1, tt + r(0.02, 0.104)), flake, val + 0.22 * f + r(-0.08, 0.24));
          }
          last = p;
        }
      }
      silk(0.7, 0.2, 1, 0, light + 0.74);
    } else {
      // Feather reed. Fine, closely packed spikelets rising above bare stems.
      const width = r(0.72, 1.74);
      for (let j = 0; j < length * 1.25; j++) {
        const t = j / (length * 1.25),
          w = width * pow(sin(PI * t), 0.59) * r(0.41, 1.18);
        const a = r() < 0.5 ? -1 : 1;
        silk(t, 0, min(1, t + r(0.02, 0.17)), a * w, light + 0.29 + 0.22 * t + r(-0.12, 0.24) + (a < 0 ? 0.12 : 0));
      }
    }
    s.dot(tipX, tipY, pal(0.82 + light));
  }
  // Alternate slender openings with raised ivory strands. Keep the stroke
  // shapes and the highlight strengths on independent random sequences.
  function pampasDetail(mask, pt, length, id, plane) {
    const r = seed(hash(0x51ac + id * 3 + plane));
    const glint = seed(hash(0x60af + id * 3 + plane));
    for (const side of [-1, 1]) {
      let open = glint() < 0.5;
      for (let row = r(0, 3); row < length * 0.85; row += r(3.4, 5.6) * scale ** 0.32) {
        const t = row / length;
        const width = side * (1 - 0.45 * t);
        const start = width * r(1.4, 2.7);
        const reach = width * r(6.2, 9);
        const tip = min(0.99, t + r(0.13, 0.23) * (1 - 0.48 * t));
        const fork = lerp(t, tip, 0.42);
        const middle = lerp(start, reach, 0.54);
        const weight = r() < 0.55 ? 2 : 1;
        const light = glint(135, 226);
        const root = pt(t, start);
        const bend = pt(fork, middle);
        mask.stroke(...root, ...bend, open ? GAP : light * 0.62);
        mask.stroke(...bend, ...pt(tip, reach), open ? GAP : light, weight);
        open = !open;
      }
      // Leave successively shorter wisps on either side of the central tip.
      const taper = r(0.09, 0.17) * length;
      for (let w = 1; w <= 5; w += 0.5) {
        const from = 1 - (taper * w * r(0.55, 1.15)) / (4 * length);
        const root = pt(from, side * w);
        mask.stroke(...root, ...pt(1, side * w), GAP);
        mask.stroke(...root, ...pt(lerp(from, 1, 0.14), side * w), glint(100, 190));
      }
    }
    // Keep the spine continuous, with a few short glints along its fibres.
    for (let row = 0; row <= 2 * length; row++) mask.dot(...pt(row / (2 * length)), 0);
    for (let row = glint(0, 5); row < length; row += glint(5, 10)) {
      const t = row / length;
      const reach = glint(-1.8, 1.8);
      mask.stroke(...pt(t), ...pt(min(1, t + glint(0.05, 0.12)), reach), glint(90, 184));
    }
  }

  // The original texture retains the stem, green blades and first plane.
  // Centre two further cutouts on the same curved spine at +/- 60 degrees.
  function starHead(sheet, k, spine, id, out) {
    const { pt, vx, vy, length, light, curl, tipY } = spine;
    if (k === 0) {
      sheet.detail ??= layer(0, 0);
      pampasDetail(sheet.detail, pt, length, id, 0);
    }
    const cx = cos(sheet.angle),
      cz = sin(sheet.angle);
    const half = [12, 8, 18, 4][k],
      w = half * 2 + 1,
      h = length + 1;
    // A narrow crosswise edge on the exposed stalk keeps its head connected
    // even when the original full-height card is seen precisely edge-on.
    const { rootX, kneeX, bx, by, base, tint } = spine;
    const distance = by - base,
      reach = round(min(distance * 0.59, max(7, by - [51, 64, 77, 46][k] * scale)));
    const divisions = max(
      1,
      Math.ceil(reach / 60),
      Math.ceil((sqrt(abs(rootX - 2 * kneeX + bx) / 2) * reach) / distance),
    );
    const stemPoint = (d) => {
      const t = 1 - d / distance,
        b = 1 - t,
        x = rootX * b * b + 2 * kneeX * t * b + bx * t * t;
      return [cx * x - cz * sheet.off, by + 0.5 - d, cz * x + cx * sheet.off];
    };
    for (let i = 0; i < divisions; i++) {
      const lo = round(reach * (1 - i / divisions)),
        hi = round(reach * (1 - (i + 1) / divisions));
      const from = stemPoint(lo),
        to = stemPoint(hi),
        rows = lo - hi;
      const px = new Uint32Array(rows);
      for (let j = 0; j < rows; j++) {
        const t = 1 - (lo - j - 0.5) / distance;
        px[j] = shade(
          mix(greens[k](0.23 + 0.35 * t + tint), straw(0.34 + 0.39 * t + tint), k === 3 ? t ** 0.65 : 0.65 * t * t),
          0.9,
        );
      }
      const u = [-cz, 0, cx],
        v = to.map((x, j) => (x - from[j]) / rows);
      out.push({ px, w: 1, h: rows, origin: from.map((x, j) => x - 0.5 * u[j]), u, v });
    }
    const point = (row) => {
      const [x, y] = pt((row - 0.5) / length);
      return [cx * x - cz * sheet.off, min(H, y + 0.5), cz * x + cx * sheet.off];
    };
    // Fit the bent centreline to within a fraction of a texture pixel.
    const parts = max(1, Math.ceil(sqrt(abs(curl) / 0.31)));
    const sideScale = [0.92, 0.94, 0.74, 0.72][k];
    for (const side of [-1, 1]) {
      const ink = layer(0, 0, w, h),
        rnd = seed(hash(0x98b070 + id * 11 + side));
      const local = (t, radius = 0) => [radius * sideScale, length * t];
      plume(ink, rnd, k, length, light + rnd(-0.047, 0.045), local, 0, length);
      const mask = k === 0 ? layer(0, 0, w, h) : null;
      if (mask) pampasDetail(mask, local, length, id, side);
      // Keep the fringe open where three feathered profiles meet.
      for (let y = 0; y < h; y++)
        for (let x = 0; x < w; x++) {
          const ix = x + y * w,
            d = abs(x - half);
          if (!ink.px[ix] || d < 1) continue;
          const factor = d / half;
          if (rnd() < [0.06, 0.18, 0.27, 0.22][k] * factor * 1.65) ink.px[ix] = 0;
          else ink.px[ix] = shade(ink.px[ix], 0.955 + ((side * (x - half)) / half) * 0.105);
        }
      const normal = (side * sqrt(3)) / 2;
      // For the tallest tips shear the texture margin parallel to the
      // stem to keep the bounding box at the full plant height.
      const top = tipY + 1 + abs(vx) * w * 0.25 > H - 0.2;
      const along = top ? 0.5 / vy : 0.5 * vy;
      const u = [along * cx - normal * cz, top ? 0 : -0.5 * vx, along * cz + normal * cx];
      for (let i = 0; i < parts; i++) {
        const lo = round((h * i) / parts),
          hi = round((h * (i + 1)) / parts);
        const a = point(lo),
          b = point(hi);
        const v = b.map((value, axis) => (value - a[axis]) / (hi - lo));
        let left = half,
          right = half;
        for (let y = lo; y < hi; y++)
          for (let x = 0; x < w; x++) {
            if (ink.px[x + y * w]) {
              left = min(left, x);
              right = max(right, x);
            }
          }
        const width = right - left + 1,
          px = new Uint32Array(width * (hi - lo));
        for (let y = lo; y < hi; y++) px.set(ink.px.subarray(y * w + left, y * w + right + 1), (y - lo) * width);
        const origin = a.map((value, axis) => value + (left - half - 0.5) * u[axis]);
        const detailAt = mask && ((x, y) => mask.px[(lo + y) * w + left + x]);
        out.push({ px, w: width, h: hi - lo, origin, u, v, detailAt });
      }
    }
  }
  function model(k, version) {
    const key = version * 4 + k;
    const r = seed(hash(137040 + k * 455 + version * 9109));
    const count = [10, 10, 11, 9][k],
      radius = [19, 20, 23, 9][k] * scale;
    const extra = r(-0.12, 0.12),
      phase = r(0, PI);
    const sheets = Array.from({ length: count }, (_, i) => {
      const s = layer((PI * i) / count + phase + r(-0.073, 0.073), r(-radius, radius));
      for (let l = 0; l < round([25, 24, 29, 19][k] * scale); l++) {
        blade(s, r, k, l % 2 ? 1 : -1, l < 7 * scale ? 0 : l < 16 * scale ? 1 : 2);
      }
      return s;
    });
    // Split stems over the full circumference. A single highest spike fixes the height.
    const n = round([14, 36, 50, 65][k] * scale);
    for (let j = 0; j < n; j++) {
      const pct = (j + r(0.04, 0.96)) / n,
        side = j % 2 === 0 ? 1 : -1;
      const layerIndex = (j * [3, 3, 4, 5][k] + floor(j / count)) % count;
      const s = sheets[layerIndex],
        f = pow(pct, 0.81);
      const x = scale * (side * (f * [53, 86, 78, 36][k] + r(-4, 4)) + extra * 41);
      const y =
        j === 0 ? H - 1 : H - 2 - round(scale * ([24, 42, 24, 35][k] * pow(f, 1.92) + r(1, [19, 28, 21, 34][k])));
      const len = round(
        scale *
          r(
            ...[
              [38, 57],
              [31, 48],
              [33, 56],
              [20, 45],
            ][k],
          ),
      );
      const ang = side * [0.38, 1.06, 0.52, 0.34][k] * f + r(-0.16, 0.16) + extra;
      const spine = stalk(s, r, k, x, j === 1 ? H - 3 : y, len, ang, r(-0.098, 0.103));
      starHead(s, k, spine, key * 100 + j, s.wings);
    }
    // Thin outer sprays break the edge of the root, with arched tips skimming the soil.
    const skirt = seed(hash(7003 + key * 239));
    for (let j = 0; j < 7; j++) {
      const s = layer(((j + 0.22) * PI) / 7 + phase, skirt(0.69, 1.34) * radius * (j % 2 ? 1 : -1));
      const R = [70, 80, 76, 42][k] * scale,
        A = [62, 71, 88, 48][k] * scale;
      for (let q = 0; q < round([21, 16, 24, 13][k] * scale); q++) {
        const dir = q % 2 === 0 ? 1 : -1,
          offsetX = skirt(-0.22, 0.39) * R;
        const end = skirt(0.35, 1.05) * R,
          hi = A * skirt(0.32, 1.13),
          tip = skirt(1, min(31 * scale, hi * 0.84));
        const p1 = lerp(offsetX, end, skirt(0.14, 0.37)),
          p2 = lerp(offsetX, end, skirt(0.74, 1.06));
        const hues = skirt() < 0.08 ? straw : greens[k],
          value = skirt(0.14, 0.47);
        const w = [1.9, 1.38, 2.32, 1.14][k] * skirt(0.65, 1.22);
        for (let step = 0; step <= H * 2; step++) {
          const t = step / (H * 2),
            u = 1 - t,
            x = dir * (offsetX * u * u * u + 3 * p1 * t * u * u + 3 * p2 * u * t * t + end * t * t * t);
          const y = -2 * u * u * u + 3 * u * u * t * hi * 0.89 + 3 * u * t * t * hi * 1.16 + t * t * t * tip;
          const tone =
            value + 0.24 * sat(y / (57 * scale)) - 0.15 * u * u + 0.05 * sin(11 * t + q) + skirt(-0.032, 0.032);
          if (w * (1 - t * t) > 1.08) s.dot(x + dir, y, hues(tone - 0.11));
          s.dot(x, y, hues(tone));
        }
      }
      sheets.push(s);
    }
    return sheets.map(({ px, angle, off, wings, detail }) => {
      const u = [cos(angle), 0, sin(angle)];
      const start = -W / 2 - 0.5;
      const sheet = {
        px,
        detailAt: detail && ((x, y) => (ivory.has(px[y * W + x]) ? detail.px[y * W + x] : 0)),
        w: W,
        h: H,
        u,
        v: [0, 1, 0],
        origin: [start * u[0] - off * u[2], 0, start * u[2] + off * u[0]],
      };
      return { phase, faces: [sheet, ...wings].map(trim).filter(Boolean) };
    });
  }
  return model;
}

// Only pay for occupied texels and their bounding rectangle. Preserve the
// original plane (including its slope) when dropping the transparent border.
function cutout(face) {
  const { w, h, px } = face;
  let l = w,
    r = -1,
    b = h,
    t = -1;
  for (let y = 0; y < h; y++)
    for (let x = 0; x < w; x++)
      if (px[x + y * w]) {
        l = min(l, x);
        r = max(r, x);
        b = min(b, y);
        t = max(t, y);
      }
  if (r < 0) return null;
  const width = r - l + 1,
    height = t - b + 1;
  const pixels = new Uint32Array(width * height);
  for (let y = b; y <= t; y++) pixels.set(px.subarray(y * w + l, y * w + r + 1), (t - y) * width);
  // Apply the detail after measuring the uncut outline, keeping all atlas
  // rectangles and the three intersecting planes in their original positions.
  if (face.detailAt) {
    for (let y = b; y <= t; y++)
      for (let x = l; x <= r; x++) {
        const i = (t - y) * width + x - l;
        if (!pixels[i]) continue;
        const mark = face.detailAt(x, y);
        if (mark === GAP) pixels[i] = 0;
        else if (mark) pixels[i] = mix(pixels[i], silkWhite, mark / 255);
      }
  }
  return { tile: { w: width, h: height, px: pixels }, x: l, y: b };
}

function trim(face) {
  const crop = cutout(face);
  if (!crop) return null;
  const { u, v, origin } = face;
  const { tile, x: l, y: b } = crop;
  return {
    tile,
    start: origin.map((o, i) => (o + l * u[i] + b * v[i]) / 64 + (i === 1 ? 0 : 0.5)),
    right: u.map((x) => (x * tile.w) / 64),
    up: v.map((y) => (y * tile.h) / 64),
  };
}

// Sprays are independent. Keep every stalk, head and its two transverse
// cutouts together, so the three planes still meet when rearranged.
// Combining two sets of sprays gives six clumps for a third of the texture space.
function grow(k, size) {
  const paint = plants(size);
  const sources = [paint(k, 0), paint(k, 5)];
  // Alternate individual sprays or pairs in the four mixed layouts.
  const patterns = ['0000', '1010', '0110', '1001', '0101', '1111'];
  return Array.from({ length: 6 }, (_, variant) => {
    const r = seed(hash(917 + variant * 37 + k * 719));
    const phase = r(0, 2 * PI);
    return sources[0].flatMap((_, i) => {
      const group = sources[patterns[variant][i % 4]][i];
      if (variant === 0 || variant === 5) return group.faces;
      const turn = phase - group.phase + r(-0.1, 0.1) + (r() < 0.5 ? PI : 0);
      const c = cos(turn),
        s = sin(turn);
      const rotate = ([x, y, z], o = 0) => [o + (x - o) * c - (z - o) * s, y, o + (x - o) * s + (z - o) * c];
      return group.faces.map(({ tile, start, right, up }) => ({
        tile,
        start: rotate(start, 0.5),
        right: rotate(right),
        up: rotate(up),
      }));
    });
  });
}

// Pack the cutouts tallest first into shelves. Leave a pixel of clear space
// around each one for nearest sampling at the sprite edges.
function pack(tiles, firstPage = 0) {
  const shelves = [],
    pages = [];
  for (const tile of tiles.sort((a, b) => b.h - a.h || b.w - a.w)) {
    const w = tile.w + 2,
      h = tile.h + 2;
    let row = shelves.find((r) => r.x + w <= PAGE && r.height <= h * 1.15);
    if (!row) {
      let page = pages.findIndex((p) => p.used + h <= PAGE);
      if (page === -1) page = pages.push({ used: 0, px: new Uint32Array(PAGE * PAGE) }) - 1;
      row = { page, x: 0, y: pages[page].used, height: h };
      shelves.unshift(row);
      pages[page].used += h;
    }
    Object.assign(tile, { page: firstPage + row.page, x: row.x + 1, y: row.y + 1 });
    for (let i = 0; i < tile.h; i++) {
      pages[row.page].px.set(tile.px.subarray(i * tile.w, (i + 1) * tile.w), (tile.y + i) * PAGE + tile.x);
    }
    row.x += w;
  }
  return pages;
}

// Small RGBA PNG encoder. Each input colour is packed as 0xAABBGGRR.
function png(file, width, height, pixels) {
  const uint = (n) => {
    const b = Buffer.alloc(4);
    b.writeUInt32BE(n);
    return b;
  };
  function chunk(type, body) {
    const content = Buffer.concat([Buffer.from(type), body]);
    return Buffer.concat([uint(body.length), content, uint(crc32(content))]);
  }
  const stride = width * 4 + 1,
    raw = Buffer.alloc(height * stride);
  for (let y = 0; y < height; y++)
    for (let x = 0; x < width; x++) {
      raw.writeUInt32LE(pixels[y * width + x], y * stride + 1 + x * 4);
    }
  const header = Buffer.concat([uint(width), uint(height), Buffer.from([8, 6, 0, 0, 0])]);
  fs.writeFileSync(
    file,
    Buffer.concat([
      Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
      chunk('IHDR', header),
      chunk('IDAT', deflateSync(raw, { level: 9 })),
      chunk('IEND', Buffer.alloc(0)),
    ]),
  );
}

// Big-endian header and 3 x 6 face lists. See OrnamentalGrassMesh.read.
function writeGeometry(file, models) {
  const data = Buffer.alloc(4 + models.reduce((sum, faces) => sum + 2 + 45 * faces.length, 0));
  let offset = data.writeUInt32BE(0x424f4701);
  for (const faces of models) {
    offset = data.writeUInt16BE(faces.length, offset);
    for (const { tile, start, right, up } of faces) {
      const { page, x, y, w, h } = tile;
      offset = data.writeUInt8(page, offset);
      for (const n of [x, y, x + w, y + h]) offset = data.writeUInt16BE(n, offset);
      for (const f of [...start, ...right, ...up]) offset = data.writeFloatBE(f, offset);
    }
  }
  fs.writeFileSync(file, data);
}

// Orthographic inventory view, projected directly from the medium clump.
// Supersample so that a fine stalk can still occupy part of an icon pixel.
function icon(faces, height = 2.5, span = 3) {
  const dim = 64,
    samples = 4,
    n = dim * samples,
    scale = n / span;
  const pixels = new Uint32Array(n * n),
    depth = new Float64Array(n * n).fill(-Infinity);
  const project = ([x, y, z]) => [(x * 0.8 + z * 0.6) * scale, -y * scale, z * 0.8 - x * 0.6];
  for (const { tile, start, right, up } of faces) {
    const [x, y, z] = project([start[0] - 0.5, start[1] - height / 2, start[2] - 0.5]);
    const [a, b, c] = project(right),
      [d, e, f] = project(up),
      det = a * e - b * d;
    if (abs(det) < 1e-8) continue;
    for (let j = 0; j < n; j++)
      for (let i = 0; i < n; i++) {
        const dx = i + 0.5 - n / 2 - x,
          dy = j + 0.5 - n / 2 - y;
        const u = (dx * e - dy * d) / det,
          v = (dy * a - dx * b) / det;
        if (u < 0 || u >= 1 || v <= 0 || v > 1) continue;
        const color = tile.px[floor(u * tile.w) + tile.w * floor((1 - v) * tile.h)];
        const p = i + n * j,
          dist = z + c * u + f * v;
        if (color && dist > depth[p]) {
          pixels[p] = color;
          depth[p] = dist;
        }
      }
  }
  const result = new Uint32Array(dim * dim);
  for (let y = 0; y < dim; y++)
    for (let x = 0; x < dim; x++) {
      let r = 0,
        g = 0,
        b = 0,
        count = 0;
      for (let i = 0; i < samples; i++)
        for (let j = 0; j < samples; j++) {
          const p = pixels[(y * samples + j) * n + x * samples + i];
          if (p) {
            r += p & 255;
            g += (p >> 8) & 255;
            b += (p >> 16) & 255;
            count++;
          }
        }
      if (count >= 2) result[y * dim + x] = rgb(r / count, g / count, b / count);
    }
  return result;
}

function savePlants(names, species, firstPage, makeIcon) {
  const tiles = [...new Set(species.flat(2).map((face) => face.tile))];
  const pages = pack(tiles, firstPage);
  for (const [i, page] of pages.entries())
    png(path.join(TEXTURES, 'sheet_' + (firstPage + i) + '.png'), PAGE, PAGE, page.px);
  for (const [k, models] of species.entries()) {
    writeGeometry(path.join(GRASS, names[k] + '.bin'), models);
    png(path.join(TEXTURES, names[k] + '.png'), 64, 64, makeIcon(models));
  }
  return firstPage + pages.length;
}

function main() {
  fs.mkdirSync(TEXTURES, { recursive: true });
  fs.mkdirSync(GRASS, { recursive: true });
  const grasses = SPECIES.map((_, k) => [1, 2, 3].flatMap((size) => grow(k, size)));
  const firstPage = savePlants(SPECIES, grasses, 0, models => icon(models[11]));
  // Keep the established grass page numbers and crops stable.
  const lavender = require('./lavender.cjs')({ seed, ramp, mix, shade, cutout });
  const count = savePlants(['lavender_white', 'lavender_lilac'], lavender, firstPage,
    models => icon(models[6], 1.5, 2.12));
  console.log('Generated ' + count + ' pages. Keep OrnamentalGrassMesh.PAGE_COUNT in sync.');
}
main();
