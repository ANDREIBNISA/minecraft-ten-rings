// Makes the whole texture pack: node textures/make-textures.js (from the plugin's folder).
// Every model is made of boxes here; nothing in src/main/resources/pack is edited by hand.
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const NS = 'minecrafttenringsplugin', pack = path.resolve(__dirname, '../src/main/resources/pack');
const BLUE = 0x4FA8FF, GOLD = 0xFFAA2B;   // Only used when an item somehow has no colors of its own.

fs.rmSync(pack, {recursive: true, force: true});
const files = [];
function write(file, data) {
  const to = path.join(pack, file);
  fs.mkdirSync(path.dirname(to), {recursive: true});
  fs.writeFileSync(to, Buffer.isBuffer(data) ? data : JSON.stringify(data) + '\n');
  files.push(file);
}

// ---- Textures: 16x16, no transparency ----

function png(size, at) {
  const raw = Buffer.alloc(size * (size * 4 + 1));
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const c = at(x, y), o = y * (size * 4 + 1) + 1 + x * 4;
    raw.writeUInt32BE(((c << 8) | 255) >>> 0, o);
  }
  const table = Array.from({length: 256}, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xEDB88320 ^ (n >>> 1) : n >>> 1; return n >>> 0; });
  const crc = b => { let c = 0xFFFFFFFF; for (const v of b) c = table[(c ^ v) & 255] ^ (c >>> 8); return (c ^ 0xFFFFFFFF) >>> 0; };
  const chunk = (type, d) => { const l = Buffer.alloc(4), k = Buffer.alloc(4), b = Buffer.concat([Buffer.from(type), d]);
    l.writeUInt32BE(d.length); k.writeUInt32BE(crc(b)); return Buffer.concat([l, b, k]); };
  const head = Buffer.alloc(13); head.writeUInt32BE(size, 0); head.writeUInt32BE(size, 4); head[8] = 8; head[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head),
    chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]);
}
let seed = 7;
const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647;
const noise = colors => () => colors[Math.floor(rnd() * colors.length)];
const texture = (name, at) => write(`assets/${NS}/textures/item/${name}.png`, png(16, at));
texture('bronze', noise([0xA8702C, 0x8F5A20, 0xBB8238, 0x7D4D1A]));
// Nearly white: the game colors it with the ring's own color.
texture('core', noise([0xFFFFFF, 0xF4F4F4, 0xFFFFFF, 0xE2E2E2]));
// The wrap around the forearm in your own view, where Minecraft doesn't draw the arm.
texture('wrap', (x, y) => (y % 4 === 3 ? noise([0x4A1414, 0x541818]) : noise([0x8A2626, 0x7F2121, 0x952C2C]))());

// ---- Boxes ----

const round = v => v.map(n => Math.round(n * 1000) / 1000 || 0);
function box(from, to, tex, opts = {}) {
  const el = {from: round(from), to: round(to), faces: {}};
  // One pixel of the picture for each half unit of the model.
  const uv = (w, h) => round([0, 0, Math.min(16, Math.max(1, w * 2)), Math.min(16, Math.max(1, h * 2))]);
  const [w, h, d] = [0, 1, 2].map(i => to[i] - from[i]);
  for (const [side, a, b] of [['north', w, h], ['south', w, h], ['east', d, h], ['west', d, h], ['up', w, d], ['down', w, d]]) {
    el.faces[side] = {uv: uv(a, b), texture: '#' + tex};
    if (opts.tint !== undefined) el.faces[side].tintindex = opts.tint;
  }
  if (opts.rotation) el.rotation = opts.rotation;
  if (opts.glow) el.light_emission = opts.glow;
  return el;
}

// One ring with eight sides: bronze edges, a glowing band between them and a clasp on each side. `axis` is the way
// the hole goes. Sides are boxes on the four straight sides, and the same four turned by 45 degrees.
function ring([cx, cy, cz], size, axis, tint = 0) {
  const R = 3.2 * size, half = R * Math.tan(Math.PI / 8), parts = [];
  for (const angle of [0, 45]) for (const [side, along] of [[0, 1], [0, -1], [1, 1], [1, -1]]) {
    // A box `long` around the ring, `wide` along the hole and `thick` outwards, `off` along the hole.
    const part = (long, wide, thick, off, tex, opts) => {
      // The turned ones a hair thinner, so surfaces that would lie in each other don't flicker.
      const w = wide - (angle ? 0.03 : 0), out = [along * R - thick / 2, along * R + thick / 2], len = [-long / 2, long / 2];
      const u = side ? out : len, v = side ? len : out, a = [off - w / 2, off + w / 2];
      const at = i => axis === 'y' ? [cx + u[i], cy + a[i], cz + v[i]] : [cx + u[i], cy + v[i], cz + a[i]];
      parts.push(box(at(0), at(1), tex, {...opts, ...(angle ? {rotation: {origin: round([cx, cy, cz]), axis, angle}} : {})}));
    };
    part(2 * half + 0.25 * size, 0.32 * size, 0.62 * size, 0.42 * size, 'bronze');
    part(2 * half + 0.25 * size, 0.32 * size, 0.62 * size, -0.42 * size, 'bronze');
    part(2 * half + 0.1 * size, 0.56 * size, 0.54 * size, 0, 'core', {tint, glow: 15});
    part(0.42 * size, 1.24 * size, 0.82 * size, 0, 'bronze');
    // Seen from the front, a glowing line in the middle of the edge.
    if (axis === 'z') part(2 * half + 0.05 * size, 1.22 * size, 0.24 * size, 0, 'core', {tint, glow: 15});
  }
  return parts;
}

const textures = {bronze: `${NS}:item/bronze`, core: `${NS}:item/core`, wrap: `${NS}:item/wrap`, particle: `${NS}:item/bronze`};
const model = (name, json) => write(`assets/${NS}/models/item/${name}.json`, json);

// ---- How things sit on the arm. Matrices are rows; positions in pixels unless said otherwise. ----

const rad = a => a * Math.PI / 180;
const mul = (a, b) => a.map(r => [0, 1, 2].map(j => r[0] * b[0][j] + r[1] * b[1][j] + r[2] * b[2][j]));
const apply = (m, v) => m.map(r => r[0] * v[0] + r[1] * v[1] + r[2] * v[2]);
const add = (...vs) => vs.reduce((a, b) => a.map((v, i) => v + b[i]));
const flip = m => [0, 1, 2].map(i => m.map(r => r[i]));
const rx = a => [[1, 0, 0], [0, Math.cos(rad(a)), -Math.sin(rad(a))], [0, Math.sin(rad(a)), Math.cos(rad(a))]];
const ry = a => [[Math.cos(rad(a)), 0, Math.sin(rad(a))], [0, 1, 0], [-Math.sin(rad(a)), 0, Math.cos(rad(a))]];
const rz = a => [[Math.cos(rad(a)), -Math.sin(rad(a)), 0], [Math.sin(rad(a)), Math.cos(rad(a)), 0], [0, 0, 1]];
const angles = m => round([Math.atan2(-m[1][2], m[2][2]), Math.asin(Math.max(-1, Math.min(1, m[0][2]))), Math.atan2(-m[0][1], m[0][0])].map(a => a * 180 / Math.PI));

// The model is drawn the way an arm hangs with the hand at the top; its middle is this far below the shoulder.
const DOWN = 5.95;
// In your own view the arm isn't drawn while something is held: this is where the bare arm would be (in blocks).
let way = [[1, 0, 0], [0, 1, 0], [0, 0, 1]], where = [0, 0, 0];
for (const s of [[0.64, -0.6, -0.72], ry(45), [-1, 3.6, 3.5], rz(120), rx(200), ry(-135), [5.6, 0, 0], [-5 / 16, 2 / 16, 0], [-1 / 16, DOWN / 16, 0]])
  if (Array.isArray(s[0])) way = mul(way, s); else where = add(where, apply(way, s));
const HAND = [0.56, -0.52, -0.72];
const own = {
  firstperson_righthand: {rotation: angles(way), translation: round(add(where, HAND.map(v => -v)).map(v => v * 16)), scale: [0.8, 1, 0.8]},
  firstperson_lefthand: {rotation: angles(mul(way, ry(180))), translation: round(add(where, HAND.map(v => -v)).map(v => v * 16)), scale: [0.8, 1, 0.8]},
};
const third = {
  thirdperson_righthand: {rotation: [-90, 180, 0], translation: [0, -2, 10 - DOWN], scale: [1, 1, 1]},
  thirdperson_lefthand: {rotation: [-90, 0, 0], translation: [0, -2, 10 - DOWN], scale: [1, 1, 1]},
};
// Winding up: where the raised arm should be on the screen, in blocks from the eye (x right, y up, z towards you) and
// turned so the hand points up and back. While a throw is held, Minecraft moves the hand the way it does for a
// trident, so that move (from its own code) is taken off again.
function raised(at, turn) {
  const steps = [[-0.5, 0.7, 0.1], mul(mul(rx(-55), ry(35.3)), rz(-9.785)), [0, 0, 0.2]];
  const t = steps[1], from = add(HAND, steps[0], apply(t, steps[2]));
  // Then it's stretched by 1.2 along z and turned by -45 degrees.
  const back = v => { const a = apply(flip(t), add(v, from.map(n => -n))); return apply(ry(45), [a[0], a[1], a[2] / 1.2]); };
  return {rotation: angles(mul(ry(45), mul(flip(t), turn))), translation: round(back(at).map(v => v * 16)), scale: [0.8, 0.95, 0.8]};
}
const wind = {firstperson_righthand: raised([0.62, -0.12, -0.95], mul(mul(rz(14), rx(28)), ry(20)))};

// ---- Models ----

const slot = k => 6.75 + 1.3 * k;   // Ring 0 sits closest to the elbow, ring 4 at the hand.
const rings = n => Array.from({length: n}, (_, k) => ring([8, slot(k), 8], 1, 'y')).flat();
const forearm = [box([6, -6, 6], [10, 13.2, 10], 'wrap')];
for (let n = 0; n <= 5; n++) {
  if (n) model(`arm_${n}`, {textures, elements: rings(n), display: third});
  model(`own_${n}`, {textures, elements: [...forearm, ...rings(n)], display: own});
  model(`wind_${n}`, {parent: `${NS}:item/own_${n}`, display: wind});
}
// Thrown and swung rings: about a block wide, the hole pointing the way it flies.
model('ring', {textures, elements: ring([8, 8, 8], 2, 'z'), display: {gui: {rotation: [12, 28, 0], scale: [0.95, 0.95, 0.95]}}});
// In the inventory and on the ground: one ring of each arm, linked.
model('icon', {textures, elements: [...ring([5.7, 9.4, 7], 1.55, 'z', 1), ...ring([10.3, 6.6, 9], 1.55, 'z', 0)], display: {
  gui: {rotation: [10, 24, 0], scale: [1.02, 1.02, 1.02]},
  ground: {translation: [0, 2, 0], scale: [0.5, 0.5, 0.5]},
  fixed: {rotation: [0, 180, 0], scale: [0.9, 0.9, 0.9]},
  head: {translation: [0, 12, 0]},
}});

// ---- The item: Heart of the Sea, unless it says it's the rings ----

const tint = (index, color) => ({type: 'minecraft:custom_model_data', index, default: color});
const use = (name, right = true) => ({type: 'minecraft:model', model: `${NS}:item/${name}`,
  tints: right ? [tint(0, GOLD), tint(1, BLUE)] : [tint(0, BLUE), tint(1, GOLD)]});
// Which model, by how many rings are on the arm now.
const count = (name, right, none) => ({type: 'minecraft:range_dispatch', property: 'minecraft:custom_model_data', index: 0,
  entries: [1, 2, 3, 4, 5].map(n => ({threshold: n, model: use(`${name}_${n}`, right)})), fallback: none});
const own_ = ['firstperson_righthand', 'firstperson_lefthand'], lying = ['gui', 'ground', 'fixed', 'on_shelf', 'head'];
const seen = (inOwnView, still, right) => ({type: 'minecraft:select', property: 'minecraft:display_context',
  cases: [{when: own_, model: inOwnView}, {when: lying, model: still}],
  fallback: count('arm', right, {type: 'minecraft:empty'})});
write('assets/minecraft/items/heart_of_the_sea.json', {
  // The look changes when rings leave the arm: without this, the hand would dip each time.
  hand_animation_on_swap: false,
  model: {type: 'minecraft:select', property: 'minecraft:custom_model_data', index: 0, cases: [
    {when: `${NS}:ten_rings`, model: seen({type: 'minecraft:condition', property: 'minecraft:using_item',
      on_true: count('wind', true, use('wind_0')), on_false: count('own', true, use('own_0'))}, use('icon'), true)},
    {when: `${NS}:other_arm`, model: seen(count('own', false, use('own_0', false)), use('ring', false), false)},
    {when: `${NS}:ring`, model: use('ring')},
  ], fallback: {type: 'minecraft:model', model: 'minecraft:item/heart_of_the_sea'}},
});
write('pack.mcmeta', {pack: {description: 'Ten Rings', min_format: 97, max_format: 97}});
fs.writeFileSync(path.join(pack, 'files.txt'), files.sort().join('\n') + '\n');
console.log(files.length + ' files');
