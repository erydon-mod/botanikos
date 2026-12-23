// Original 64x lavender cutouts. Run ornamental_grasses.cjs to pack the shared atlas.
'use strict';

const { sin, cos, PI, abs, round, ceil, sqrt, max, hypot } = Math;
const add = (a, b, t = 1) => a.map((v, i) => v + b[i] * t);
const unit = a => {
  const length = hypot(...a);
  return a.map(x => x / length);
};
const cross = ([a, b, c], [x, y, z]) => [b*z - c*y, c*x - a*z, a*y - b*x];

module.exports = function lavender({ seed, ramp, mix, shade, cutout }) {
  const sage = ramp('152523 203e34 355442 527158 75926e 91ab86 b1c69f d0dbbc e6e8c8');
  const glaucous = ramp('182b2c 223f38 35594e 4e7561 70917b 93ac95 afc7af d2ddc2 e6edd9');
  const stalk = ramp('38402a 53683c 748853 91a96a b4c685 d9dc9a e5e5c4');
  const wood = ramp('291f1d 46392f 706349 897956 ae9876 cdbd97');
  const petals = [
    ramp('636b4c 858d61 969e7c b3b59c ccccbf e1e0d5 eeece2 f9f6e7 fffef6 ffffff'),
    ramp('382850 523670 69508c 8463ab 9674c4 ac8add bfa1e8 d6b9f3 e4cef9 f7e8ff'),
  ];

  // Draw from the base upwards. The shared trimmer converts to top-down PNG coordinates.
  function sheet(w, h) {
    const px = new Uint32Array(w * h);
    function dot(x, y, colour) {
      x = round(x) + (w >> 1);
      y = round(y);
      if (x >= 0 && x < w && y >= 0 && y < h) px[y * w + x] = colour;
    }
    function line(x, y, endX, endY, c, d = c, thick = false) {
      const dx = endX - x, dy = endY - y, n = max(1, ceil(1.48 * max(abs(dx), abs(dy))));
      for (let i = 0; i <= n; i++) {
        const f = i / n, u = x + f * dx, v = y + f * dy, col = mix(c, d, f);
        if (thick && f < .73 && f > .06)
          dot(u + Math.sign(dy), v - (abs(dx) > abs(dy) ? Math.sign(dx) : 0), shade(col, .72));
        dot(u, v, col);
      }
    }
    // Trim once in local pixel coordinates and keep the offset from the stem axis.
    function finish(baseLight = 1) {
      // Keep the interior of the mound in shade even with ambient occlusion off.
      if (baseLight < 1) {
        for (let y = 0; y < h; y++) {
          const light = baseLight + (1 - baseLight) * y / (h - 1);
          for (let i = w*y; i < w*(y + 1); i++) if (px[i]) px[i] = shade(px[i], light);
        }
      }
      const { tile, x, y } = cutout({ w, h, px });
      return { tile, x: x - w / 2, y };
    }
    return { dot, line, finish };
  }

  function place({ tile, x, y }, origin, u, v, height) {
    const start = add(add(origin, u, x), v, y);
    const right = u.map(t => t * tile.w), up = v.map(t => t * tile.h);
    // A tilted leaf's transparent lower corner can fall below ground. Lift only
    // that end of the sprig, leaving its tip in place. Level the tallest buds.
    const lift = max(0, -start[1], -start[1] - right[1]);
    const overshoot = max(0, start[1] + up[1] + max(0, right[1]) - height);
    start[1] += lift;
    up[1] = max(0, up[1] - lift - overshoot);
    return {
      tile,
      start: start.map((t, i) => t / 64 + (i === 1 ? 0 : .5)),
      right: right.map(t => t / 64),
      up: up.map(t => t / 64),
    };
  }

  function foliage(r, length, dx) {
    const { line, dot, finish } = sheet(35, ceil(length) + 7);
    const leaf = r() < .56 ? sage : glaucous, lum = r(-.105, .105) - .06 * dx;
    const m = .46 + .23 * r(), lean = r(-1.5, 1.5), len = r(5.5, 8.8);
    line(0, 0, lean, length, wood(r(.12, .39)), leaf(.58 + lum), true);
    function sprig(x, y, ax, ay, top, sideLight) {
      const k = hypot(ax - x, ay - y), sx = (ax - x) / k, sy = (ay - y) / k;
      line(x, y, ax, ay, leaf(.24 + lum), leaf(top + lum));
      const count = max(3, round(k / r(2.05, 2.95)));
      for (let p = 0; p < count; p++) {
        const f = (p + r(-.16, .16)) / count, ox = x + sx*k*f, oy = y + sy*k*f;
        const l = len * r(.74, 1.17) * (1 - .48 * f**2), w = r(.25, .68) * (1 - .45*f);
        for (const sign of [-1, 1]) {
          const a = l * r(.67, 1.08), b = w * sign * l;
          const light = sideLight + lum + r(-.12, .14) + top * .44 + f * .21;
          const tx = ox + a*sx + b*sy, ty = oy + a*sy - b*sx;
          line(ox, oy, tx, ty, leaf(light - .21), leaf(light + .1), a > 4 && r() < .77);
          if (r() < .26) dot(tx, ty, leaf(light + .16));
        }
      }
    }
    for (const b of [-1, 1]) {
      const y0 = length * r(.16, .42), y1 = length * r(.61, .89);
      sprig(lean*y0/length, y0, b*r(4, 9), y1, m - .08, r(.08, .16));
    }
    sprig(.28 * lean, .28 * length, lean, length, m, r(.12, .20));
    return finish(.48);
  }

  // Widely spaced lower whorls narrow into close, pale buds. All three
  // planes carry the same stem, with individual petals breaking the outline.
  function flowers(r, id, steps, low, height, flower) {
    const spike = round((10.5 + .095*height) * r(.74, 1.12) * (low ? .72 : 1));
    const bottom = steps - spike;
    const mood = r(-.105, .075), light = r(.50, .75), rich = r(.72, 1.12) * (low ? .87 : 1);
    const whorls = [];
    for (let y = bottom; y < steps - 1;) {
      const f = (y - bottom) / spike;
      whorls.push([y, f]);
      y += f < .28 ? round(r(3.5, 4.65)) : round(r(1.84, 3.18));
    }
    return [0, 1, 2].map(face => {
      const { line, dot, finish } = sheet(11, steps);
      const rr = seed(id + face * 393);
      const shine = light + rr(-.095, .09), facet = mood + rr(-.06, .06);
      line(0, 0, 0, bottom, stalk(.17), stalk(shine));
      if (face !== 2) {
        for (let k = 0; k < 3; k++) {
          const h = round((.30 + .16*k) * bottom);
          for (const q of [-1, 1]) if (rr() < .76) line(0, h, q*rr(1, 3), h + rr(2, 5), sage(.32), sage(shine));
        }
      }
      for (let y = bottom; y < steps; y++) {
        const f = (y - bottom) / spike;
        dot(0, y, flower(f < .29 ? rr(.12, .3) : rr(.21, .49) + facet));
      }
      for (const [h, f] of whorls) {
        const spread = (1.9 - .84*f*f) * rich;
        for (const q of [-1, 1]) {
          if (rr() < .14 + .15*f) continue;
          const y = h + (rr() < .38 ? 1 : 0), w = round(rr(.68, 1.36) * spread);
          const c = facet + rr(.25, .48) + .07*f;
          dot(q, y, flower(c - .09));
          dot(q, y + 1, flower(c + .08));
          if (w > 1) dot(2*q, y + 1, flower(c + .21));
          if (rr() < .8 - .25*f) {
            const tip = rr(.58, .96) + facet;
            dot(q*w, y + 2, flower(tip));
            if (rr() < .27) dot(q*(w + 1), y + 2, flower(tip + .1));
            if (rr() < .48) dot(q, y + 2, flower(tip - .11));
          }
        }
        dot(0, h + 1, flower(facet + rr(.36, .68)));
      }
      dot(0, steps - 1, flower(facet + rr(.58, .89)));
      return finish();
    });
  }

  function grow(kind, height, size) {
    const leaves = new Map(), spikes = new Map();
    return Array.from({ length: 6 }, (_, layout) => {
      const faces = [], key = 30719 + layout*43571 + height*1193 + kind*16061, rand = seed(key);
      const twist = rand(0, 2*PI), curl = rand(-.05, .05), aspect = rand(.96, 1.04);
      // Preserve each layout's geometry. Reuse artwork of the same length
      // from the first clump instead of storing six full sets of cutouts.
      function reuse(bank, length, i, draw) {
        if (!bank.has(length)) bank.set(length, []);
        const choices = bank.get(length);
        if (layout && choices.length) return choices[(i + layout) % choices.length];
        const result = draw();
        choices.push(result);
        return result;
      }

      // A low cushion of forked sprigs, with extra leaves across its centre.
      const n = round(38 + height*height*.0085), fill = round(7 + height*.09);
      for (let i = 0; i < n + fill; i++) {
        const r = seed(key + i*7829), phi = twist + i*2.39996 + r(-.12, .12), dx = cos(phi), dz = sin(phi);
        const inner = i >= n, t = inner ? r(.025, .35) : ((i + .35) / n) ** .57;
        const rho = height * (.50*t + r(-.026, .025)), root = inner ? -.16*height : height*t*r(.15, .27);
        const y = height * (.475 - .125*t*t - .24*t**6) * r(.84, 1.05), jump = r(-.04, .04)*height;
        const run = [(rho - root)*dx*aspect - dz*jump, y, (rho - root)*dz/aspect + dx*jump];
        const v = unit(run), across = [-dz, 0, dx], side = unit(cross(across, v));
        const u = unit(add(across, side, Math.tan(r(-1.18, 1.18)))), length = hypot(...run);
        const art = reuse(leaves, ceil(length), i, () => foliage(r, length, dx));
        faces.push(place(art, [dx*root, 0, dz*root], u, v, height));
      }

      // The outer ring sits below the main dome. One central stalk fixes the height.
      const high = [25, 45, 71][size], extra = [6, 13, 22][size];
      for (let i = 0; i < high + extra; i++) {
        const r = seed(key + 151131 + i*34487), low = i >= high;
        const t = i === 0 ? 0 : low ? r(.78, 1.01) : sqrt((i + .25) / high);
        const a = twist + (low ? (i - high + .4)*2*PI/extra : 2.4*i) + r(-.14, .14);
        const radius = t*r(.554, .633), dx = cos(a), dz = sin(a);
        const tx = height * (dx*radius*aspect + curl), tz = height * (dz*radius/aspect + curl*.6);
        const ty = i === 0 ? height : low
          ? height * (.71 - .18*t**4 + r(-.052, .06))
          : height * (.976 - .19*t*t - .19*t**5 - r(0, .122));
        const lean = i === 0 ? 0 : r(.36, .57), j = i === 0 ? 0 : r(-.044, .044);
        const begin = i === 0
          ? [tx + .089*height, height*.16, tz - .04*height]
          : [height*(dx*radius*lean - dz*j), height*r(.115, .235), height*(dz*radius*lean + dx*j)];
        const axis = add([tx, ty, tz], begin, -1), steps = round(hypot(...axis)), v = unit(axis);
        const across = unit(cross(v, [0, 0, 1])), side = cross(v, across), roll = r(0, PI/3);
        const star = reuse(spikes, low ? -steps : steps, i,
          () => flowers(r, 36471 + key + 23433*i, steps, low, height, petals[kind]));
        star.forEach((art, face) => {
          const angle = roll + face*PI/3, u = add(across.map(c => c*cos(angle)), side, sin(angle));
          faces.push(place(art, begin, u, axis.map(c => c / steps), height));
        });
      }
      return faces;
    });
  }
  return [0, 1].map(kind => [64, 96, 128].flatMap((height, size) => grow(kind, height, size)));
};
