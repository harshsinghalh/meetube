// Same seed, random stream, compact layout and stratification as Android's
// UniverseParticles. Prepare only once, entirely off the UI thread.
const count = 48000;
const storage = new ArrayBuffer(count * 48);
const positions = new Int16Array(storage);
const colors = new Uint8Array(storage);
const { PI, sin, cos, acos, abs, max, min, pow, log, sqrt, round } = Math;
const TAU = 2 * PI, RADIUS = 2.35;
let seed = 421977, offset = 0, speed = 0;

function rand() {
  seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0;
  return seed / 4294967296;
}
function gaussian() {
  let u, v;
  do { u = rand(); } while (!u);
  do { v = rand(); } while (!v);
  return sqrt(-2 * log(u)) * cos(TAU * v);
}

const normalized = (x: number) => round(max(-1, min(1, x)) * 32767);
function point(state: number, x: number, y: number, z: number) {
  const at = offset / 2 + state * 4;
  positions[at] = normalized(x / 4);
  positions[at + 1] = normalized(y / 4);
  positions[at + 2] = normalized(z / 4);
}
function sphere(state: number, theta: number, phi: number, r: number) {
  point(state, r * sin(phi) * cos(theta), r * cos(phi), r * sin(phi) * sin(theta));
}

function linear(rgb: number) {
  return [16,8,0].map(shift => {
    const x = ((rgb >>> shift) & 255) / 255;
    return 255 * (x <= .04045 ? x / 12.92 : pow((x + .055) / 1.055, 2.4));
  });
}
const WHITE = linear(0xf8fafc), BLUE = linear(0x60a5fa), CYAN = linear(0x06b6d4),
  VIOLET = linear(0x7928ca), MAGENTA = linear(0xec4899), GOLD = linear(0xffd166), ORANGE = linear(0xff7315);

function color(state: number, a: number[], b: number[], t: number) {
  const at = offset + 32 + state * 4;
  for (let i = 0; i < 3; i++) colors[at + i] = round(a[i] + t * (b[i] - a[i]));
}

function spiral(i: number, u: number) {
  if (u < .56) {
    const n = pow(rand(), 1.35), r = n * RADIUS * .88;
    const a = (i % 4) * PI * .5 + r * 2.45;
    const scatter = (.12 + n * .34) * gaussian() * .45;
    const y = (.06 + (1 - n) * .24) * gaussian();
    const x = cos(a) * r + cos(a + 1.57) * scatter;
    const z = sin(a) * r + sin(a + 1.57) * scatter;
    point(0, x, y * .88 + z * .28, z * .88 - y * .28);
    if (n < .16) color(0, WHITE, GOLD, rand() * .55);
    else if (n < .55) color(0, BLUE, CYAN, rand() * .6);
    else color(0, VIOLET, MAGENTA, rand() * .65);
    speed = .22 / (.25 + n);
  } else if (u < .80) {
    const theta = rand() * TAU, phi = acos(2 * rand() - 1);
    const r = (.35 + pow(rand(), .7) * .6) * RADIUS;
    const warp = sin(theta * 3) * .22 + cos(phi * 4) * .18;
    const equator = (r + warp) * sin(phi);
    point(0, equator * cos(theta), (r - warp * .6) * cos(phi), equator * sin(theta));
    const pick = rand();
    if (pick < .4) color(0, VIOLET, BLUE, rand() * .4);
    else if (pick < .75) color(0, MAGENTA, ORANGE, rand() * .25);
    else color(0, CYAN, WHITE, rand() * .3);
    speed = .06 + rand() * .08;
  } else {
    sphere(0, rand() * TAU, acos(2 * rand() - 1), pow(rand(), .35) * RADIUS * .99);
    const pick = rand();
    const star = pick < .35 ? WHITE : pick < .7 ? BLUE : GOLD;
    color(0, star, star, 0);
    speed = .03;
  }
}

function sagittarius(u: number) {
  if (u < .68) {
    const n = pow(rand(), 1.5), r = .56 + n * RADIUS * .74, a = rand() * TAU;
    point(1, cos(a) * r, (.02 + n * .09) * gaussian(), sin(a) * r);
    if (n < .14) color(1, WHITE, GOLD, .35);
    else if (n < .52) color(1, ORANGE, GOLD, rand() * .65);
    else color(1, ORANGE, MAGENTA, rand() * .45);
  } else if (u < .86) {
    const a = rand() * TAU, r = .54 + abs(gaussian()) * .24;
    point(1, cos(a) * r, sin(a) * r, (rand() - .5) * .25 * r);
    color(1, GOLD, WHITE, rand() * .5);
  } else {
    sphere(1, rand() * TAU, acos(2 * rand() - 1), (.72 + rand() * .27) * RADIUS);
    color(1, BLUE, WHITE, rand());
  }
}

function collision(i: number, u: number) {
  if (u < .84) {
    const first = (i & 1) === 0;
    const n = pow(rand(), 1.25), r = n * 1.15;
    const a = r * 2.8 + (first ? 0 : PI + 1.1);
    const tail = max(0, n - .55) * 1.9;
    const x = cos(a) * (r + tail * .55), z = sin(a) * (r + tail * .35);
    const y = gaussian() * (.08 + n * .14) + sin(a) * tail * .45;
    point(2, x + (first ? -.62 : .62), y + (first ? .24 : -.24), z + (first ? .18 : -.18));
    if (n < .18) color(2, WHITE, GOLD, .4);
    else if (first) color(2, CYAN, BLUE, rand());
    else color(2, MAGENTA, ORANGE, rand() * .6);
  } else {
    const t = (rand() - .5) * 2, spread = (1 - abs(t)) * .22;
    point(2, t * .75 + gaussian() * spread, -t * .28 + sin(t * 3.14) * .25
        + gaussian() * spread, -t * .2 + gaussian() * spread);
    color(2, WHITE, CYAN, rand() * .7);
  }
}

function supernova(u: number) {
  const theta = rand() * TAU, phi = acos(2 * rand() - 1);
  if (u < .62) {
    const clump = sin(theta * 5) * cos(phi * 5) * .16;
    sphere(3, theta, phi, (.64 + clump + gaussian() * .055) * RADIUS);
    const pick = rand();
    if (pick < .45) color(3, ORANGE, GOLD, rand() * .5);
    else if (pick < .8) color(3, MAGENTA, VIOLET, rand());
    else color(3, CYAN, WHITE, .4);
  } else if (u < .90) {
    const r = pow(rand(), .75) * RADIUS * .82;
    sphere(3, theta, phi, r);
    color(3, GOLD, WHITE, 1 - r / (RADIUS * .85));
  } else {
    sphere(3, theta, phi, pow(rand(), 2.2) * .36);
    color(3, WHITE, BLUE, rand() * .35);
  }
}

for (let i = 0; i < count; i++) {
  offset = ((i * 13727) % count) * 48;
  const u = i / count;
  spiral(i, u);
  sagittarius(u);
  collision(i, u);
  supernova(u);
  const size = rand() < .04 ? 2.8 + rand() * 2.4 : .75 + rand() * 1.65;
  positions[offset / 2 + 3] = normalized(size / 5.2);
  positions[offset / 2 + 7] = normalized(rand());
  positions[offset / 2 + 11] = normalized(speed);
}
self.postMessage(storage, { transfer: [storage] });
export {};
