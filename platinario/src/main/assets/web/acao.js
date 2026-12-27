// Personagens em ação. Tudo é função do tempo em segundos, em um mundo de 750 x 1000 com o chão em y = 800.
import { ceu, disco, serra, sorteio } from './cenas.js';
export const L = 750, A = 1000, CHAO = 800, RAD = Math.PI / 180;
export const lim = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
export const curva = { l: x => x, o: x => 1 - (1 - x) ** 3, i: x => x ** 3, io: x => x < 0.5 ? 4 * x ** 3 : 1 - (-2 * x + 2) ** 3 / 2, q: x => 1 - (1 - x) ** 5 };
/** Interpola chaves [tempo, valor, curva até a próxima]; o valor pode ser número ou pose. */
export function chave(t, k) {
  if (t <= k[0][0]) return k[0][1];
  for (let i = 0; i < k.length - 1; i++) {
    const [a, va, e] = k[i], [b, vb] = k[i + 1];
    if (t > b) continue;
    const p = curva[e || 'io'](lim((t - a) / (b - a)));
    if (typeof va === 'number') return va + (vb - va) * p;
    const o = {}; for (const q in va) o[q] = va[q] + (vb[q] - va[q]) * p; return o;
  }
  return k.at(-1)[1];
}
export const poli = (g, p) => { g.beginPath(); p.forEach(([x, y], i) => i ? g.lineTo(x, y) : g.moveTo(x, y)); g.closePath(); };
const mistura = (a, b, p) => { const h = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16)), x = h(a), y = h(b); return `rgb(${x.map((v, i) => Math.round(v + (y[i] - v) * p))})`; };

/** Quebra polígonos em faces de cristal, já com a cor de cada face. */
export function facetas(pecas, [esc, med, cla]) {
  const tri = [];
  for (const { p, parte } of pecas) {
    const n = p.length, cx = p.reduce((s, q) => s + q[0], 0) / n, cy = p.reduce((s, q) => s + q[1], 0) / n;
    p.forEach((a, i) => {
      const b = p[(i + 1) % n], nx = (a[0] + b[0]) / 2 - cx, ny = (a[1] + b[1]) / 2 - cy, d = Math.hypot(nx, ny) || 1, luz = (-nx * 0.55 - ny * 0.83) / d;
      tri.push({ v: [a, b, [cx, cy]], parte, cor: luz > 0 ? mistura(med, cla, luz) : mistura(med, esc, -luz) });
    });
  }
  return tri;
}
/** Desenha as faces; depois de `corte`, racham ao longo de um golpe e voam. */
export function cristal(g, tri, x, y, esc, desde, r, semParte) {
  tri.forEach((f, i) => {
    if (f.parte && f.parte === semParte) return;
    const c = f.v.reduce((s, q) => [s[0] + q[0] / 3, s[1] + q[1] / 3], [0, 0]);
    let dx = 0, dy = 0, gira = 0, a = 1;
    if (desde > 0) {
      const lado = c[0] + c[1] * 0.35 + 85 > 0 ? 1 : -1, racha = 1 - Math.exp(-desde * 14), voo = Math.max(0, desde - 0.16), z = sorteio(i + r);
      const ang = Math.atan2(c[1] + 230, c[0]) + (z() - 0.5) * 0.9, v = 420 + z() * 900;
      dx = lado * 13 * racha + Math.cos(ang) * v * voo; dy = -lado * 9 * racha + Math.sin(ang) * v * voo + 900 * voo * voo;
      gira = (z() - 0.5) * 16 * voo; a = lim(1.5 - voo * 1.35);
    }
    if (a <= 0) return;
    g.save(); g.globalAlpha *= a; g.translate(x + (c[0] + dx) * esc, y + (c[1] + dy) * esc); g.rotate(gira); g.scale(esc, esc);
    g.fillStyle = f.cor; g.strokeStyle = f.cor; g.lineWidth = 1; poli(g, f.v.map(q => [q[0] - c[0], q[1] - c[1]])); g.fill(); g.stroke(); g.restore();
  });
}
export function brilho(g, x, y, r, cor) {
  if (r < 3) return;
  const f = g.createRadialGradient(x, y, 0, x, y, r); f.addColorStop(0, cor); f.addColorStop(1, 'transparent');
  g.save(); g.globalCompositeOperation = 'lighter'; g.fillStyle = f; g.fillRect(x - r, y - r, 2 * r, 2 * r); g.restore();
}
/** Lascas e anel no ponto de contato. */
export function impacto(g, x, y, dt, tam, cor, seed) {
  if (dt < 0 || dt > 0.45) return;
  const p = dt / 0.45, r = sorteio(seed);
  g.save(); g.globalAlpha = 0.55 * (1 - p); brilho(g, x, y, tam * 1.1, cor); g.restore();
  g.save(); g.translate(x, y); g.fillStyle = '#fff';
  for (let i = 0; i < 26; i++) {
    const a = r() * 6.283, d = tam * (0.3 + r() * 1.5) * curva.q(p), w = tam * (0.02 + r() * 0.035) * (1 - p), l = tam * (0.12 + r() * 0.4) * (1 - p);
    g.save(); g.rotate(a); g.fillStyle = i % 3 ? '#fff' : cor; g.beginPath(); g.moveTo(d, -w); g.lineTo(d + l, 0); g.lineTo(d, w); g.lineTo(d - l * 0.4, 0); g.fill(); g.restore();
  }
  if (dt < 0.09) { g.beginPath(); for (let i = 0; i < 16; i++) { const a = i / 16 * 6.283 + seed, d = tam * (i % 2 ? 0.1 : 0.5); g.lineTo(Math.cos(a) * d, Math.sin(a) * d); } g.fill(); }
  g.restore();
}
export const camada = (pinta, w = L, h = A) => { const c = document.createElement('canvas'); c.width = w * 1.5; c.height = h * 1.5; const g = c.getContext('2d'); g.scale(1.5, 1.5); pinta(g); return c; };
export const uma = f => { let v; return () => v ||= f(); };
export const por = (g, c, x = 0, y = 0) => g.drawImage(c, x, y, c.width / 1.5, c.height / 1.5);

/* ---------- Guerreiro ---------- */
const P = {
  guarda: { tr: 14, aS: 30, aE: 60, bS: -20, bE: 50, lH: 40, lK: 42, rH: -28, rK: 24, sw: 120 },
  desliza: { tr: -32, aS: -50, aE: 25, bS: 70, bE: 30, lH: 88, lK: 12, rH: 62, rK: 118, sw: -70 },
  baixo: { tr: 34, aS: -62, aE: 20, bS: 40, bE: 40, lH: 62, lK: 66, rH: -34, rK: 32, sw: -58 },
  sobe: { tr: -10, aS: 152, aE: 10, bS: -52, bE: 30, lH: 30, lK: 14, rH: -36, rK: 10, sw: 205 },
  desce: { tr: 38, aS: 18, aE: 6, bS: -75, bE: 20, lH: 64, lK: 58, rH: -44, rK: 20, sw: 4 },
  agacha: { tr: 46, aS: -70, aE: 10, bS: -52, bE: 20, lH: 84, lK: 118, rH: 14, rK: 92, sw: -72 },
  ar: { tr: -22, aS: 196, aE: 18, bS: 178, bE: 22, lH: 78, lK: 104, rH: -14, rK: 74, sw: 262 },
  crava: { tr: 48, aS: 62, aE: 6, bS: 52, bE: 10, lH: 88, lK: 100, rH: -50, rK: 46, sw: 66 },
  vence: { tr: -5, aS: 158, aE: 14, bS: -28, bE: 48, lH: 17, lK: 7, rH: -17, rK: 5, sw: 174 },
};
export const corrida = (f, sw = -78) => { const s = Math.sin(f), c = Math.cos(f); return { tr: 30, aS: -55 + s * 12, aE: 20, bS: 45 * s, bE: 60, lH: 18 + 52 * s, lK: 48 + 42 * c, rH: 18 - 52 * s, rK: 48 - 42 * c, sw: sw + s * 6 }; };
const guerreiro = {
  pose(t) {
    if (t < 0.62) return corrida(t * 17);
    return chave(t, [[0.62, P.guarda], [0.8, P.desliza], [1.02, P.desliza], [1.2, P.baixo, 'i'], [1.36, P.sobe], [1.5, P.sobe, 'i'], [1.66, P.desce], [1.84, P.desce], [1.98, P.agacha, 'o'], [2.2, P.ar], [2.5, P.ar, 'i'], [2.66, P.crava], [3.3, P.crava], [3.9, P.vence]]);
  },
  x: t => chave(t, [[0, -110, 'l'], [0.62, 215, 'l'], [0.8, 285, 'o'], [1.05, 372], [1.36, 385], [1.66, 398], [1.84, 390], [1.98, 340, 'l'], [2.35, 352], [2.5, 368, 'i'], [2.66, 440], [3.3, 440], [3.9, 455]]),
  h: t => t > 1.98 && t < 2.66 ? chave(t, [[1.98, 0, 'q'], [2.36, 330], [2.5, 330, 'i'], [2.66, 0]]) : t < 0.62 ? Math.abs(Math.cos(t * 17)) * 12 : 0,
  esc: t => chave(t, [[0, 1.55], [3.3, 1.55], [3.9, 1.95]]),
};
const BASE = {
  juntas(t) {
    const p = this.pose(t), S = this.esc(t), v = (o, a, l) => [o[0] + Math.sin(a * RAD) * l * S, o[1] + Math.cos(a * RAD) * l * S];
    const q = [0, 0], jl = v(q, p.lH, 45), pl = v(jl, p.lH - p.lK, 48), jr = v(q, p.rH, 45), pr = v(jr, p.rH - p.rK, 48);
    const o = v(q, 180 - p.tr, 60), cab = v(o, 180 - p.tr * 0.6, 25), cf = v(o, p.aS, 34), mf = v(cf, p.aS + p.aE, 32), ct = v(o, p.bS, 34), mt = v(ct, p.bS + p.bE, 32);
    const j = { q, jl, pl, jr, pr, o, cab, cf, mf, ct, mt, base: v(mf, p.sw, -16), meio: v(mf, p.sw, 50), ponta: v(mf, p.sw, 148) };
    const dx = this.x(t), dy = CHAO - 8 * S - this.h(t) - Math.max(pl[1], pr[1]);
    for (const k in j) j[k] = [j[k][0] + dx, j[k][1] + dy];
    return Object.assign(j, { p, S });
  },
  roupa: { bracoT: '#1d2036', pernaT: '#1a1c30', pe2: '#120f1e', perna: '#2c3152', pe: '#1b1628', joelho: '#8391b8', tronco: '#343b63', placa: '#7f8db6', cinto: '#c99a4a', saia: '#4b2331', gola: '#d9cbb6', braco: '#4a5587', ombro: '#93a2cc', mao: '#c99a4a', rim: '#ffc49a' }, capa: ['#8e1626', '#c92a37'], cabeca: 'elmo', arma: 'espada',
  desenha(g, t, vivo) {
    const j = this.juntas(t), S = j.S, vx = (this.x(t + 0.02) - this.x(t - 0.02)) / 0.04, vy = (this.h(t + 0.02) - this.h(t - 0.02)) / 0.04;
    // Rastro da lâmina
    const C = this.roupa;
    if (this.arma === 'espada') for (let i = 0; i < 16; i++) {
      const a = this.juntas(t - i * 0.009), b = this.juntas(t - (i + 1) * 0.009), vel = Math.hypot(a.ponta[0] - b.ponta[0], a.ponta[1] - b.ponta[1]);
      if (vel < 22) continue;
      g.save(); g.globalCompositeOperation = 'lighter'; g.globalAlpha = (1 - i / 16) ** 1.4 * lim(vel / 90) * 0.6; g.fillStyle = i < 2 ? '#e9fbff' : i < 7 ? '#7fd4ff' : '#2f7fd0'; const dentro = (j, k) => { const f = 0.25 + 0.75 * k / 16; return [j.meio[0] + (j.ponta[0] - j.meio[0]) * f, j.meio[1] + (j.ponta[1] - j.meio[1]) * f]; }; poli(g, [dentro(a, i), a.ponta, b.ponta, dentro(b, i + 1)]); g.fill(); g.restore();
    }
    const membro = (a, b, c, l1, l2, l3, cor) => { g.fillStyle = cor; for (const [p, q, w, z] of [[a, b, l1, l2], [b, c, l2, l3]]) { const n = Math.atan2(q[1] - p[1], q[0] - p[0]); g.beginPath(); g.arc(p[0], p[1], w * S, n + 1.57, n - 1.57); g.arc(q[0], q[1], z * S, n - 1.57, n + 1.57); g.fill(); } };
    const pe = (k, p, cor) => { g.fillStyle = cor; const [x, y] = p, n = Math.atan2(p[1] - k[1], p[0] - k[0]) - 1.57; g.save(); g.translate(x, y); g.rotate(n * 0.6); g.beginPath(); g.moveTo(-9 * S, -9 * S); g.lineTo(6 * S, -9 * S); g.quadraticCurveTo(20 * S, 0, 21 * S, 8 * S); g.lineTo(-9 * S, 8 * S); g.fill(); g.restore(); };
    const corpo = (rim) => {
      const k = (c) => rim || c;
      membro(j.o, j.ct, j.mt, 8, 7, 6, k(C.bracoT));
      membro(j.q, j.jr, j.pr, 11, 8, 6.5, k(C.pernaT)); pe(j.jr, j.pr, k(C.pe2));
      // Capa
      if (this.capa) { const n = 9, up = [], dn = []; let px = j.o[0] - 4 * S, py = j.o[1] + 2 * S;
      for (let i = 0; i <= n; i++) {
        const f = i / n, vento = 26 + vx * 0.055, a = Math.atan2(95 + vy * -0.12 - Math.abs(vx) * 0.05, -vento - 24) + Math.sin(t * 9 - i * 0.85) * 0.34 * f;
        const w = (9 + 24 * f + Math.sin(t * 7 - i) * 3 * f) * S; up.push([px - Math.sin(a) * w, py + Math.cos(a) * w * 0.6]); dn.unshift([px + Math.sin(a) * w * 0.7, py - Math.cos(a) * w * 0.6]);
        px += Math.cos(a) * 14 * S; py = Math.min(CHAO - 4, py + Math.sin(a) * 14 * S);
      }
      g.fillStyle = k(this.capa[0]); poli(g, [...up, ...dn]); g.fill();
      if (!rim) { g.fillStyle = this.capa[1]; poli(g, [...up.map(([x, y], i) => [x + (dn[n - i][0] - x) * 0.45, y + (dn[n - i][1] - y) * 0.45]), ...dn]); g.fill(); } }
      membro(j.q, j.jl, j.pl, 12, 9, 7, k(C.perna)); pe(j.jl, j.pl, k(C.pe));
      if (!rim) { g.fillStyle = C.joelho; const [x, y] = j.jl; g.beginPath(); g.arc(x, y, 8.5 * S, 0, 7); g.fill(); }
      // Tronco
      const a = Math.atan2(j.o[1] - j.q[1], j.o[0] - j.q[0]); g.save(); g.translate(...j.q); g.rotate(a + 1.57); g.scale(S, S);
      g.fillStyle = k(C.tronco); poli(g, [[-13, 6], [-18, -48], [-14, -64], [16, -64], [20, -44], [13, 6]]); g.fill();
      if (!rim) { g.fillStyle = C.placa; poli(g, [[2, -60], [16, -62], [19, -44], [12, -24], [3, -30]]); g.fill(); g.fillStyle = C.cinto; g.fillRect(-14, -4, 28, 8); if (C.saia) { g.fillStyle = C.saia; poli(g, [[-13, 4], [13, 4], [17, 30], [4, 24], [-6, 33], [-17, 24]]); g.fill(); } }
      if (C.gola) { g.fillStyle = k(C.gola); g.beginPath(); for (let i = 0; i <= 14; i++) { const z = i / 14 * 6.283, d = i % 2 ? 1 : 0.76; g.lineTo(Math.cos(z) * 26 * d, -61 + Math.sin(z) * 13 * d); } g.fill(); }
      g.restore();
      // Cabeça com elmo de chifres
      g.save(); g.translate(...j.cab); g.rotate(j.p.tr * 0.35 * RAD); g.scale(S, S);
      if (this.cabeca !== 'elmo') this.cabeca(g, k, rim); else {
      g.fillStyle = k('#e8dcc4'); for (const m of [-1, 1]) { g.beginPath(); g.moveTo(m * 9, -9); g.quadraticCurveTo(m * 29, -10, m * 25, -34); g.quadraticCurveTo(m * 15, -21, m * 4, -17); g.fill(); }
      g.fillStyle = k('#4b557f'); g.beginPath(); g.arc(0, 0, 16, 0, 7); g.fill();
      if (!rim) { g.fillStyle = '#93a2cc'; g.beginPath(); g.arc(0, 0, 16, -1.9, 0.1); g.lineTo(4, -2); g.fill(); g.fillStyle = '#0d0a18'; poli(g, [[1, -4], [16, -5], [15, 3], [5, 3]]); g.fill(); g.fillStyle = '#8ff0ff'; poli(g, [[6, -2], [14, -3], [12, 1]]); g.fill(); } }
      g.restore();
      // Espada
      const [bx, by] = j.base, n2 = Math.atan2(j.ponta[1] - by, j.ponta[0] - bx); g.save(); g.translate(bx, by); g.rotate(n2); g.scale(S, S);
      if (typeof this.arma === 'function') this.arma(g, k, rim, t); else if (this.arma === 'espada') {
      g.fillStyle = k('#3a2130'); g.fillRect(-4, -3.5, 27, 7); g.fillStyle = k('#d6a552'); g.fillRect(22, -15, 6, 30); g.beginPath(); g.arc(-5, 0, 5.5, 0, 7); g.fill();
      g.fillStyle = k('#dff6ff'); poli(g, [[28, -8], [146, -6], [166, 0], [146, 6], [28, 8]]); g.fill();
      if (!rim) { g.fillStyle = '#7fc4e6'; poli(g, [[28, 0], [166, 0], [146, 6], [28, 8]]); g.fill(); } }
      g.restore();
      membro(j.o, j.cf, j.mf, 9.5, 8, 7, k(C.braco)); if (!rim) { g.fillStyle = C.ombro; g.beginPath(); g.arc(j.o[0], j.o[1], 12 * S, 0, 7); g.fill(); g.fillStyle = C.mao; g.beginPath(); g.arc(j.mf[0], j.mf[1], 7 * S, 0, 7); g.fill(); }
    };
    g.save(); g.translate(-3.2, -2.6); corpo(C.rim); g.restore(); corpo();
    if (vivo && this.arma === 'espada') { const m = [(j.meio[0] + j.ponta[0]) / 2, (j.meio[1] + j.ponta[1]) / 2]; brilho(g, m[0], m[1], 170, `rgba(90,200,255,${0.28 + 0.1 * Math.sin(t * 8)})`); }
  },
};
/** Boneco articulado: `o` traz pose, x, h, esc e a roupa. */
export const boneco = o => ({ ...BASE, ...o });
Object.setPrototypeOf(guerreiro, BASE);
const cache = new Map();
export const porTom = (nome, tom, f) => { const k = nome + tom; if (!cache.has(k)) { if (cache.size > 24) cache.delete(cache.keys().next().value); cache.set(k, f()); } return cache.get(k); };
export const hsl = (h, s, l) => { const f = n => { const k = (n + h / 30) % 12; return Math.round(255 * (l - s * Math.min(l, 1 - l) * Math.max(-1, Math.min(k - 3, 9 - k, 1)))).toString(16).padStart(2, '0'); }; return '#' + f(0) + f(8) + f(4); };
export const cristais = h => [hsl(h, 0.55, 0.2), hsl(h, 0.5, 0.52), hsl(h, 0.95, 0.9)];
/** Fundo com a arte do jogo desfocada; sem arte, o cenário próprio da ação. */
export function cenario(g, amb, proprio, sombra = 0.3) {
  if (!amb?.arte) { por(g, proprio()); return; }
  g.imageSmoothingQuality = 'high'; g.drawImage(amb.arte, 0, 0, L, A);
  const f = g.createLinearGradient(0, 0, 0, A); f.addColorStop(0, `rgba(0,0,0,${sombra})`); f.addColorStop(0.5, `rgba(0,0,0,${sombra * 0.5})`); f.addColorStop(1, `rgba(0,0,0,${Math.min(0.9, sombra + 0.4)})`); g.fillStyle = f; g.fillRect(0, 0, L, A);
}
export function chao(g, amb, proprio) {
  if (!amb?.arte) { por(g, proprio()); return; }
  const h = amb.matiz; [[806, 0.34, 0.5], [846, 0.36, 0.3], [915, 0.4, 0.13]].forEach(([y, s, l], i) => { g.fillStyle = hsl(h, s, l); g.beginPath(); g.moveTo(0, y); g.quadraticCurveTo(200, y - 24 - i * 9, 420, y + i * 3); g.quadraticCurveTo(620, y + 26, L, y - 18); g.lineTo(L, A); g.lineTo(0, A); g.fill(); });
}
const gelo = ['#1c3a66', '#4f93c2', '#d6f5ff'];
const pecasRei = [
  { p: [[25, 0], [18, -130], [92, -112], [88, 0]] }, { p: [[-72, 0], [-98, -112], [-28, -132], [-14, 0]] },
  { p: [[-112, -120], [-158, -300], [-60, -365], [84, -352], [150, -282], [102, -118]] },
  { p: [[60, -340], [165, -330], [190, -200], [150, -90], [105, -110], [120, -220]] },
  { p: [[-112, -180], [-132, -292], [-42, -332], [12, -222], [-30, -150]] },
  { p: [[-98, -415], [-120, -510], [-66, -446]] }, { p: [[-62, -445], [-46, -560], [-14, -450]] }, { p: [[-12, -444], [40, -520], [26, -420]] },
  { p: [[-78, -345], [-102, -418], [-42, -456], [26, -428], [22, -345]] },
  { p: [[0, 0], [-46, 20], [-66, 130], [-96, 150], [-90, 240], [-20, 262], [30, 200], [18, 130], [36, 30]].map(([x, y]) => [x - 128, y - 300]), parte: 'braco' },
];
const reiDe = amb => porTom('rei', amb?.arte ? amb.matiz : 'gelo', () => facetas(pecasRei, amb?.arte ? cristais(amb.matiz) : gelo));
const fundoGelo = uma(() => camada(g => {
  const f = g.createLinearGradient(0, 0, 0, 800); ['#4a0f2a', '#a32a3a', '#e0563f', '#f9bd8f'].forEach((c, i) => f.addColorStop(i / 3, c)); g.fillStyle = f; g.fillRect(0, 0, L, A);
  const r = sorteio(4); disco(g, 390, 470, 175, '#ffedd2');
  const h = g.createRadialGradient(390, 470, 150, 390, 470, 520); h.addColorStop(0, 'rgba(255,225,185,.6)'); h.addColorStop(1, 'transparent'); g.fillStyle = h; g.fillRect(0, 0, L, A);
  g.save(); g.translate(0, 110); serra(g, r, 530, 260, 120, '#b1525a', '#e29b8f'); serra(g, r, 640, 200, 150, '#6d2d42', '#f3cdbd'); g.restore();
  g.fillStyle = '#6d2d42'; g.fillRect(0, 720, L, 300);
}));
const chaoGelo = uma(() => camada(g => {
  g.fillStyle = '#f0d3c8'; g.beginPath(); g.moveTo(0, 806); g.quadraticCurveTo(180, 782, 400, 798); g.quadraticCurveTo(600, 806, 750, 786); g.lineTo(750, 1000); g.lineTo(0, 1000); g.fill();
  g.fillStyle = '#b98391'; g.beginPath(); g.moveTo(0, 846); g.quadraticCurveTo(250, 806, 480, 850); g.quadraticCurveTo(640, 872, 750, 830); g.lineTo(750, 1000); g.lineTo(0, 1000); g.fill();
  g.fillStyle = '#5b2638'; g.beginPath(); g.moveTo(0, 915); g.quadraticCurveTo(200, 868, 420, 925); g.quadraticCurveTo(620, 962, 750, 900); g.lineTo(750, 1000); g.lineTo(0, 1000); g.fill();
}));
const batalha = {
  impacto: 2.66, camera: [[0, [375, 500, 1]], [0.8, [375, 500, 1]], [1.3, [390, 590, 1.3]], [1.9, [400, 590, 1.3]], [2.35, [385, 480, 1.05]], [2.5, [385, 480, 1.05]], [2.66, [375, 541.5, 1.447]]],
  tempo: t => chave(t, [[0, 0, 'l'], [1.35, 1.35, 'l'], [1.43, 1.36, 'l'], [1.74, 1.65, 'l'], [1.83, 1.66, 'l'], [2.55, 2.36, 'l'], [2.95, 2.5, 'l'], [3.11, 2.66, 'l'], [3.33, 2.67, 'l'], [9, 8.34]]),
  tremor: t => [[0.98, 10], [1.35, 9], [1.65, 12], [2.67, 30]].reduce((s, [q, a]) => s + (t > q && t < q + 0.4 ? a * (1 - (t - q) / 0.4) ** 2 : 0), 0),
  mundo(g, t, amb) {
    const rei = () => reiDe(amb); cenario(g, amb, fundoGelo);
    const desde = t - 2.67, golpe = [1.35, 1.65].reduce((s, q) => t > q ? Math.max(s, 1 - (t - q) / 0.16) : s, 0), rx = 575 + (t > 1.35 ? 10 * curva.o(lim((t - 1.35) / 0.2)) : 0) + (t > 1.65 ? 14 * curva.o(lim((t - 1.65) / 0.2)) : 0) + golpe * Math.sin(t * 160) * 8, ry = CHAO + 6 + Math.sin(t * 2.4) * 3;
    if (desde < 1.3) {
      cristal(g, rei(), rx, ry, 0.98, desde, 60, 'braco');
      if (desde <= 0) {
        const a = chave(t, [[0, 8], [0.35, 12], [0.78, 118], [0.86, 122, 'i'], [0.98, -4], [1.25, -2], [1.6, 22], [2.1, 26], [2.5, 105]]) * RAD;
        g.save(); g.translate(rx - 128 * 0.98, ry - 300 * 0.98); g.rotate(a); cristal(g, rei().filter(f => f.parte), 128 * 0.98, 300 * 0.98, 0.98, 0, 0); g.restore();
        for (const x of [-76, -36]) { brilho(g, rx + x, ry - 385, 46, 'rgba(120,235,255,.95)'); g.fillStyle = golpe > 0.3 ? '#ff8a6b' : '#f2feff'; poli(g, [[rx + x - 13, ry - 392], [rx + x + 11, ry - 384], [rx + x - 5, ry - 378]]); g.fill(); }
        // Rachaduras acumulam a cada golpe
        g.strokeStyle = '#f4feff'; g.lineWidth = 4; const r = sorteio(8);
        for (let k = 0; k < (t > 1.65 ? 9 : t > 1.35 ? 4 : 0); k++) { let x = rx - 90 + r() * 30, y = ry - 235 + r() * 30; g.beginPath(); g.moveTo(x, y); for (let i = 0; i < 4; i++) { x += (r() - 0.35) * 60; y += (r() - 0.6) * 75; g.lineTo(x, y); } g.stroke(); }
        if (golpe) { g.save(); g.globalAlpha = golpe * 0.4; cristal(g, rei().map(f => ({ ...f, cor: '#bfeaff' })), rx, ry, 0.98, 0, 0, 'braco'); g.restore(); }
      } else {
        cristal(g, rei().filter(f => f.parte), rx, ry, 0.98, desde, 99);
        g.save(); g.globalAlpha = Math.exp(-desde * 5); brilho(g, rx - 60, ry - 230, 560, 'rgba(170,240,255,.9)'); g.restore();
      }
    }
    chao(g, amb, chaoGelo);
    // Pancada do rei no chão
    const pd = t - 0.98; if (pd > 0 && pd < 0.9) { const r = sorteio(2); for (let i = 0; i < 30; i++) { const a = -r() * Math.PI, v = 160 + r() * 420; g.save(); g.globalAlpha = 1 - pd / 0.9; g.fillStyle = i % 2 ? '#fff3ec' : '#d9a7a5'; g.beginPath(); g.arc(420 + Math.cos(a) * v * curva.o(pd / 0.9) * 0.6, 800 + Math.sin(a) * v * pd + 500 * pd * pd, (6 + r() * 13) * (1 - pd * 0.6), 0, 7); g.fill(); g.restore(); } }
  },
  heroi(g, t) { guerreiro.desenha(g, t, false); },
  ator(g, t, vivo) {
    guerreiro.desenha(g, t, vivo);
    impacto(g, 470, 560, t - 1.35, 150, '#7fdcff', 3); impacto(g, 490, 610, t - 1.65, 190, '#7fdcff', 6); impacto(g, 520, 640, t - 2.66, 330, '#bff3ff', 9);
  },
  frente(g, t) {
    const r = sorteio(12); g.fillStyle = '#fff';
    for (let i = 0; i < 90; i++) { const z = 0.4 + r() * 1.6, x = ((r() * 900 - t * 170 * z) % 900 + 900) % 900 - 75, y = (r() * 1000 + t * 95 * z) % 1000; g.globalAlpha = 0.35 + z * 0.3; g.beginPath(); g.ellipse(x, y, 2.4 * z + 1.4, 1.5 * z, -0.4, 0, 7); g.fill(); }
    g.globalAlpha = 1;
  },
  salta: 1, matiz: 352,
};

/* ---------- Nave ---------- */
const pecasRocha = () => { const r = sorteio(21), p = []; const anel = (cx, cy, R, n) => Array.from({ length: n }, (_, i) => { const a = i / n * 6.283; return [cx + Math.cos(a) * R * (0.82 + r() * 0.3), cy + Math.sin(a) * R * (0.82 + r() * 0.3)]; }); p.push({ p: anel(0, 0, 170, 13) }, { p: anel(-60, -55, 75, 8) }, { p: anel(60, 40, 85, 8) }, { p: anel(30, -90, 45, 7) }, { p: anel(-70, 70, 50, 7) }); return p; };
const rochaPropria = uma(() => facetas(pecasRocha(), ['#2b1740', '#7a4b74', '#f3b08e']));
const fundoEspaco = uma(() => camada(g => {
  const f = g.createLinearGradient(0, 0, 300, 1000); ['#0a0d2c', '#2a1f66', '#7c3a8c', '#d4699a'].forEach((c, i) => f.addColorStop(i / 3, c)); g.fillStyle = f; g.fillRect(0, 0, L, A);
  const r = sorteio(5); for (let i = 0; i < 9; i++) { const x = r() * L, y = 300 + r() * 600, h = g.createRadialGradient(x, y, 0, x, y, 260); h.addColorStop(0, i % 2 ? 'rgba(255,150,190,.2)' : 'rgba(90,130,255,.22)'); h.addColorStop(1, 'transparent'); g.fillStyle = h; g.fillRect(0, 0, L, A); }
  const p = g.createLinearGradient(20, 560, 330, 900); p.addColorStop(0, '#ffe0a6'); p.addColorStop(0.45, '#ee7a70'); p.addColorStop(1, '#3f1a5c');
  const anel = (a, b) => { g.save(); g.translate(215, 690); g.rotate(-0.36); ['#ffe9c4', '#f4b196', '#bf6c95', '#8b4c8c'].forEach((c, i) => { g.strokeStyle = c; g.lineWidth = 13; g.beginPath(); g.ellipse(0, 0, 290 + i * 20, 66 + i * 7, 0, a, b); g.stroke(); }); g.restore(); };
  anel(Math.PI, 6.2832); disco(g, 215, 690, 185, p); anel(0, Math.PI);
}));
const nave = {
  x: t => chave(t, [[0, -160, 'o'], [0.65, 250], [1.0, 300], [1.45, 215], [2.3, 235], [2.45, 200, 'i'], [2.62, 262], [2.8, 235], [3.3, 260], [4.1, 470]]),
  y: t => chave(t, [[0, 900, 'o'], [0.65, 640], [1.0, 470], [1.45, 640], [2.0, 600], [2.45, 610], [3.3, 600], [4.1, 470]]) + Math.sin(t * 3) * 7,
  desenha(g, t) {
    const x = this.x(t), y = this.y(t), vy = (this.y(t + 0.03) - this.y(t - 0.03)) / 0.06, rol = curva.io(lim((t - 0.85) / 0.65)) * 6.283 * 2, s = chave(t, [[0, 1.05], [3.3, 1.05], [4.1, 1.75]]);
    const turbo = 1 + (t < 0.6 ? 1.2 : 0) + (t > 3.4 ? 0.9 : 0), f = 1 + Math.sin(t * 70) * 0.13;
    g.save(); g.translate(x, y); g.rotate(-0.32 + lim(vy / 1500, -0.35, 0.35)); g.scale(s, s);
    brilho(g, -110, 0, 120 * turbo, 'rgba(255,140,80,.55)');
    for (const [c, l, w] of [['#ff6a4d', 150, 17], ['#ffb45c', 105, 12], ['#fff4cf', 62, 7]]) { g.fillStyle = c; g.beginPath(); g.moveTo(-62, -w); g.quadraticCurveTo(-62 - l * turbo * f * 0.6, -w * 0.7, -62 - l * turbo * f, 0); g.quadraticCurveTo(-62 - l * turbo * f * 0.6, w * 0.7, -62, w); g.fill(); }
    const c = Math.cos(rol), asa = (m, k) => { const q = m * k; g.fillStyle = q > 0 ? '#c93756' : '#ff6c80'; g.beginPath(); g.moveTo(22, 8 * m); g.lineTo(-58, 86 * q); g.lineTo(-84, 84 * q); g.lineTo(-62, 14 * m); g.fill(); g.fillStyle = '#ffd3a0'; g.beginPath(); g.moveTo(-50, 80 * q); g.lineTo(-20, 78 * q); g.lineTo(-58, 88 * q); g.fill(); };
    asa(-1, c);
    g.fillStyle = '#f4f6ff'; g.beginPath(); g.moveTo(118, 0); g.quadraticCurveTo(40, -36, -62, -25); g.lineTo(-62, 25); g.quadraticCurveTo(40, 36, 118, 0); g.fill();
    g.fillStyle = '#98a3d8'; g.beginPath(); g.moveTo(118, 0); g.quadraticCurveTo(40, 36, -62, 25); g.lineTo(-62, 5); g.fill();
    g.fillStyle = '#414b86'; g.fillRect(-72, -20, 14, 40);
    asa(1, c * 0.85 || 0.01);
    g.fillStyle = '#1c2450'; g.beginPath(); g.ellipse(42, -7 * Math.sign(c || 1), 27, 11, 0, 0, 7); g.fill(); g.fillStyle = '#8fe6ff'; g.beginPath(); g.ellipse(47, -10 * Math.sign(c || 1), 16, 5, 0, 0, 7); g.fill();
    g.restore();
  },
};
const espaco = {
  impacto: 2.66, camera: [[0, [375, 500, 1]], [0.75, [375, 500, 1]], [1.5, [360, 520, 1.12]], [2.3, [395, 500, 1.12]], [2.5, [395, 500, 1.2]], [2.66, [375, 541.5, 1.447]]],
  tempo: t => chave(t, [[0, 0, 'l'], [2.5, 2.4, 'l'], [2.85, 2.6, 'l'], [2.95, 2.66, 'l'], [3.05, 2.67, 'l'], [9, 8.62]]),
  tremor: t => [[1.7, 4], [1.85, 4], [2.0, 5], [2.15, 5], [2.66, 24]].reduce((s, [q, a]) => s + (t > q && t < q + 0.35 ? a * (1 - (t - q) / 0.35) ** 2 : 0), 0),
  alvo: t => [chave(t, [[0, 700], [1.5, 560], [2.66, 520]]), chave(t, [[0, 150], [1.5, 380], [2.66, 440]]), chave(t, [[0, 0.35], [1.6, 0.82], [2.66, 1.05]])],
  mundo(g, t, amb) {
    const rocha = () => amb?.arte ? porTom('rocha', amb.matiz, () => facetas(pecasRocha(), [hsl(amb.matiz, 0.4, 0.13), hsl(amb.matiz, 0.32, 0.4), hsl(amb.matiz, 0.8, 0.82)])) : rochaPropria();
    cenario(g, amb, fundoEspaco, 0.45); const r = sorteio(9), v = t < 3 ? 1 : 0.5; g.strokeStyle = '#fff'; g.lineCap = 'round';
    for (let i = 0; i < 90; i++) { const z = 0.2 + r() * 1.5, d = t * 520 * z * v, x = ((r() * 1000 - d) % 1000 + 1000) % 1000 - 100, y = ((r() * 1200 + d * 0.42) % 1200) - 100; g.globalAlpha = 0.25 + z * 0.4; g.lineWidth = z * 2; g.beginPath(); g.moveTo(x, y); g.lineTo(x + 26 * z * z, y - 11 * z * z); g.stroke(); } g.globalAlpha = 1;
    for (let i = 0; i < 9; i++) { const p = (t * 0.75 + i / 9) % 1, y0 = r() * 700, s = 0.09 + r() * 0.13; if (t > 2.6) continue; g.save(); g.translate(900 - p * 1150, y0 - 60 + p * 420); g.rotate(t * 3 + i); cristal(g, rocha().slice(0, 13), 0, 0, s, 0, 0); g.restore(); }
    const [x, y, s] = this.alvo(t), d = t - 2.67;
    if (d < 1.4) { g.save(); if (d <= 0) { g.translate(x, y); g.rotate(t * 0.35); cristal(g, rocha(), 0, 0, s, 0, 0); g.restore(); } else { cristal(g, rocha(), x, y, s * 1.02, d, 40); g.restore(); } }
    if (d > 0) { g.save(); g.globalAlpha = Math.exp(-d * 4.5); brilho(g, x, y, 680, 'rgba(255,190,120,.95)'); g.restore(); const p = lim(d / 0.8); if (p < 1) { g.save(); g.globalAlpha = 1 - p; g.strokeStyle = '#ffe0b0'; g.lineWidth = 34 * (1 - p); g.beginPath(); g.ellipse(x, y, 620 * curva.o(p), 170 * curva.o(p), -0.36, 0, 7); g.stroke(); g.restore(); } }
    [1.7, 1.85, 2.0, 2.15].forEach((q, i) => impacto(g, x - 110 + i * 22, y + 70 - i * 25, t - q, 85, '#ffb27a', i + 2));
  },
  ator(g, t) {
    const [ax, ay] = this.alvo(t);
    [1.55, 1.7, 1.85, 2.0].forEach((q, i) => { const p = (t - q) / 0.15; if (p < 0 || p > 1) return; const x = nave.x(q) + 90, y = nave.y(q) - 34, X = ax - 100, Y = ay + 60, b = Math.max(0, p - 0.45); g.save(); g.globalCompositeOperation = 'lighter'; g.lineCap = 'round'; for (const [c, w] of [['#ff3f7a', 20], ['#fff', 7]]) { g.strokeStyle = c; g.lineWidth = w; g.beginPath(); g.moveTo(x + (X - x) * b, y + (Y - y) * b); g.lineTo(x + (X - x) * p, y + (Y - y) * p); g.stroke(); } g.restore(); });
    const carga = lim((t - 2.2) / 0.3), nx = nave.x(t) + 122, ny = nave.y(t) - 40;
    if (t < 2.55) { if (carga) brilho(g, nx, ny, 40 + 130 * carga, 'rgba(120,230,255,.95)'); }
    else if (t < 2.95) { const a = 1 - lim((t - 2.68) / 0.27), w = 1 + Math.sin(t * 190) * 0.15; g.save(); g.globalCompositeOperation = 'lighter'; g.globalAlpha = a; g.lineCap = 'round'; for (const [c, l] of [['#2f7dff', 70], ['#7fe6ff', 42], ['#fff', 20]]) { g.strokeStyle = c; g.lineWidth = l * w; g.beginPath(); g.moveTo(nx, ny); g.lineTo(ax, ay); g.stroke(); } g.restore(); }
    nave.desenha(g, t);
  },
  frente() {}, salta: 0.7, matiz: 246,
};

/* ---------- Carro ---------- */
const HOR = 520;
const fundoAsfalto = uma(() => camada(g => {
  const f = g.createLinearGradient(0, 0, 0, HOR); ['#1f0a45', '#7a1b78', '#e2437a', '#ffb65a'].forEach((c, i) => f.addColorStop(i / 3, c)); g.fillStyle = f; g.fillRect(0, 0, L, A);
  const s = g.createLinearGradient(0, 200, 0, 500); s.addColorStop(0, '#fff4ac'); s.addColorStop(1, '#ff4f7b'); disco(g, 375, 380, 170, s); g.fillStyle = '#e9587c'; for (let i = 0; i < 7; i++) g.fillRect(190, 390 + i * 22, 370, 3 + i * 2);
  const r = sorteio(88); for (let x = -10; x < L; x += 46) { if (x > 215 && x < 500) continue; const h = 90 + r() * 260; g.fillStyle = '#2f1052'; g.fillRect(x, HOR - h, 44, h + 4); g.fillStyle = '#ffd46b'; for (let y = HOR - h + 12; y < HOR - 10; y += 18) for (let k = 0; k < 3; k++) if (r() > 0.5) g.fillRect(x + 6 + k * 12, y, 6, 9); }
}));
function carro(g, x, y, s, rot, cor, freio, t) {
  g.save(); g.translate(x, y); g.scale(s, s); g.rotate(rot * 0.12); g.transform(1, 0, -rot * 0.35, 1, 0, 0);
  g.fillStyle = 'rgba(0,0,0,.5)'; g.beginPath(); g.ellipse(0, 6, 140, 16, 0, 0, 7); g.fill();
  g.fillStyle = '#0c0418'; g.fillRect(-116, -34, 42, 40); g.fillRect(74, -34, 42, 40);
  if (rot) { g.fillStyle = cor[2]; const m = Math.sign(rot); poli(g, [[m * 120, -28], [m * 170, -44], [m * 165, -78], [m * 104, -86]]); g.fill(); }
  g.fillStyle = cor[0]; poli(g, [[-122, -24], [-116, -70], [-92, -84], [-66, -126], [66, -126], [92, -84], [116, -70], [122, -24]]); g.fill();
  g.fillStyle = '#2b1454'; poli(g, [[-80, -84], [-58, -119], [58, -119], [80, -84]]); g.fill(); g.fillStyle = '#ff9fb4'; poli(g, [[-74, -88], [-55, -117], [-14, -117], [-40, -88]]); g.fill();
  g.fillStyle = cor[1]; poli(g, [[-122, -24], [-119, -46], [119, -46], [122, -24], [112, -12], [-112, -12]]); g.fill();
  g.fillStyle = cor[0]; g.fillRect(-124, -146, 248, 11); g.fillRect(-92, -138, 10, 50); g.fillRect(82, -138, 10, 50);
  g.fillStyle = '#ff2858'; g.fillRect(-108, -68, 66, 14); g.fillRect(42, -68, 66, 14); g.fillStyle = '#fff'; g.font = '800 19px "Saira Extra Condensed"'; g.textAlign = 'center'; g.fillRect(-26, -42, 52, 20); g.fillStyle = '#1b0a33'; g.fillText('88', 0, -25.500);
  if (freio) { brilho(g, -75, -61, 90 * freio, 'rgba(255,40,90,.9)'); brilho(g, 75, -61, 90 * freio, 'rgba(255,40,90,.9)'); }
  g.restore();
}
const asfalto = {
  impacto: 2.66, camera: [[0, [375, 500, 1]], [0.6, [375, 520, 1.05]], [1.2, [350, 540, 1.12]], [1.9, [400, 540, 1.12]], [2.3, [375, 520, 1.02]], [2.66, [375, 541.5, 1.447]]],
  tempo: t => t, tremor: t => (t > 2.05 && t < 2.7 ? 4 : 0) + (t > 2.66 && t < 3 ? 12 * (1 - (t - 2.66) / 0.34) : 0),
  x: t => chave(t, [[0, 375], [0.5, 375], [1.0, 215], [1.35, 230], [1.85, 545], [2.15, 500], [2.66, 400], [3.3, 400], [4.0, 455]]),
  rot: t => chave(t, [[0, 0], [0.45, 0], [0.8, -1], [1.2, -0.8], [1.6, 1.1], [1.95, 0.8], [2.3, 0]]),
  y: t => chave(t, [[0, 1080, 'o'], [0.5, 860], [2.2, 860], [2.66, 770], [3.3, 770], [4, 800]]),
  nitro: t => chave(t, [[2.0, 0], [2.15, 1], [3.2, 1], [3.8, 0.55]]),
  mundo(g, t, amb) {
    const h = amb?.arte ? amb.matiz : null; cenario(g, amb, fundoAsfalto, 0.1); g.fillStyle = h == null ? '#1b0a33' : hsl(h, 0.45, 0.09); g.fillRect(0, HOR, L, A);
    const d = t * 2.6 + (t > 2.05 ? (Math.min(t, 3.4) - 2.05) ** 2 * 2.4 : 0), desvio = this.rot(t) * -46, X = (z, k) => 375 + desvio * (1 - 1 / z) * 0.4 + k * 470 / z * 1.05, Y = z => HOR + 480 / z;
    g.fillStyle = h == null ? '#33185a' : hsl(h, 0.35, 0.19); poli(g, [[X(12, -1), Y(12)], [X(12, 1), Y(12)], [X(0.9, 1), Y(0.9)], [X(0.9, -1), Y(0.9)]]); g.fill();
    for (let i = 0; i < 22; i++) { const z0 = 0.9 + ((i * 0.6 - d * 2) % 13.2 + 13.2) % 13.2, z1 = z0 + 0.28, p = (k, w) => [[X(z1, k - w), Y(z1)], [X(z1, k + w), Y(z1)], [X(z0, k + w), Y(z0)], [X(z0, k - w), Y(z0)]]; if (i % 2) { g.fillStyle = '#ffd46b'; poli(g, p(0, 0.025)); g.fill(); } g.fillStyle = i % 2 ? '#ff4f8e' : '#fff'; for (const k of [-1, 1]) { poli(g, p(k, 0.045)); g.fill(); } }
    // Postes de luz passando
    for (let i = 7; i >= 0; i--) { const z = 0.8 + ((i * 1.6 - d * 2) % 12.8 + 12.8) % 12.8, h = 560 / z; for (const k of [-1, 1]) { const x = X(z, k * 1.35), y = Y(z); g.fillStyle = '#4ad3e4'; g.fillRect(x - 5 / z, y - h, 10 / z, h); brilho(g, x - k * 60 / z, y - h, 130 / z, 'rgba(90,230,255,.9)'); g.fillRect(x - (k > 0 ? 70 / z : 0), y - h, 70 / z, 8 / z); } }
    // Rivais ultrapassados
    for (const [q, k, c] of [[1.0, 0.5, ['#ffb23e', '#b5611c', '#8d4614']], [1.9, -0.45, ['#4ad3e4', '#1e7f96', '#155e70']]]) { const z = 1 / lim((t - q + 0.95) / 0.95, 0.08, 1.4); if (t > q - 0.95 && t < q + 0.25) carro(g, X(z, k), Y(z) - 60 / z, 0.95 / z, 0, c, 0.6, t); }
  },
  ator(g, t) {
    const x = this.x(t), y = this.y(t), rot = this.rot(t), n = this.nitro(t);
    // Fumaça da derrapagem
    for (let i = 0; i < 46; i++) { const q = t - (i / 46) * 0.75, f = Math.abs(this.rot(q)); if (q < 0.5 || q > 2.2 || f < 0.25) continue; const r = sorteio(Math.round(q * 60) + i), idade = t - q, m = i % 2 ? 1 : -1; g.save(); g.globalAlpha = f * (1 - idade / 0.75) * 0.34; g.fillStyle = i % 3 ? '#f7d3e4' : '#ff9cc4'; g.beginPath(); g.arc(this.x(q) + m * 95 + (r() - 0.5) * (60 + idade * 260) - rot * idade * 160, this.y(q) - 4 - r() * 30 - idade * 120 * r() + idade * 90, 18 + idade * 105 * (0.6 + r()), 0, 7); g.fill(); g.restore(); }
    if (n) for (const m of [-46, 46]) { const l = (75 + 40 * Math.sin(t * 65 + m)) * n; brilho(g, x + m, y - 18, 130 * n, 'rgba(80,200,255,.8)'); for (const [c, w, k] of [['#2f7dff', 21, 1], ['#8ff0ff', 13, 0.7], ['#fff', 6, 0.42]]) { g.fillStyle = c; g.beginPath(); g.moveTo(x + m - w, y - 24); g.quadraticCurveTo(x + m, y + l * k * 1.8, x + m + w, y - 24); g.fill(); } }
    carro(g, x, y, 1.05, rot, ['#f2f6ff', '#a9b7dc', '#7d8cba'], Math.abs(rot) > 0.3 ? 1 : 0.45, t);
  },
  frente(g, t) { const v = lim((t - 2.05) / 0.2) * lim((3.4 - t) / 0.5); if (v <= 0) return; const r = sorteio(Math.floor(t * 30)); g.save(); g.translate(375, 560); g.fillStyle = '#fff'; g.globalAlpha = v * 0.7; for (let i = 0; i < 46; i++) { const a = r() * 6.283, d = 330 + r() * 160; g.save(); g.rotate(a); g.beginPath(); g.moveTo(d, 0); g.lineTo(900, -5 - r() * 7); g.lineTo(900, 5); g.fill(); g.restore(); } g.restore(); },
  salta: 0, matiz: 272,
};
export { batalha, espaco, asfalto, P };
/** Tempo padrão: segura o golpe final por alguns quadros. */
export const tempoPadrao = t => chave(t, [[0, 0, 'l'], [2.5, 2.42, 'l'], [2.8, 2.6, 'l'], [2.92, 2.66, 'l'], [3.1, 2.67, 'l'], [9, 8.57]]);
export const FIM = [2.66, [375, 541.5, 1.447]];
export const treme = lista => t => lista.reduce((s, [q, a]) => s + (t > q && t < q + 0.4 ? a * (1 - (t - q) / 0.4) ** 2 : 0), 0);
