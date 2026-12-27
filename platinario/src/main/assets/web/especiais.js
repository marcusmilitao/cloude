// Filmes feitos à mão, um por jogo: câmera, ritmo, traço e nascimento da carta são próprios de cada um.
// Personagens, veículos e lugares são originais.
import { CW, CH, NIVEIS, tela } from './carta.js';
import { girar, comBrilho } from './anim.js';
import { lim, curva, poli, chave, brilho, facetas, cristal, impacto, boneco } from './acao.js';
import { sorteio } from './cenas.js';
const L = 750, A = 1000, TAU = Math.PI * 2, { sin, cos, PI, max, min, floor, abs, exp, hypot, atan2 } = Math;
const f01 = (t, a, b) => lim((t - a) / (b - a)), mix = (a, b, p) => a + (b - a) * p;
const deg = (g, x0, y0, x1, y1, ...c) => { const f = g.createLinearGradient(x0, y0, x1, y1); c.forEach((k, i) => f.addColorStop(i / (c.length - 1), k)); return f; };
const bola = (g, x, y, r, c) => { g.fillStyle = c; g.beginPath(); g.arc(x, y, max(0, r), 0, 7); g.fill(); };
const linha = (g, c, w, ...p) => { g.strokeStyle = c; g.lineWidth = w; g.lineCap = g.lineJoin = 'round'; g.beginPath(); p.forEach(q => g.lineTo(...q)); g.stroke(); };
const veu = (g, c, a) => { if (a <= 0) return; g.save(); g.globalAlpha = lim(a); g.fillStyle = c; g.fillRect(-L, -A, L * 3, A * 3); g.restore(); };
const camera = (g, x, y, z, rot, f) => { g.save(); g.translate(L / 2, A / 2); g.rotate(rot || 0); g.scale(z, z); g.translate(-x, -y); f(); g.restore(); };
const memo = new Map(), uma = (k, w, h, pinta) => { if (!memo.has(k)) { const c = tela(w, h); pinta(c.getContext('2d'), w, h); memo.set(k, c); } return memo.get(k); };
/** Boneco parado numa pose, preso pelo quadril em (x, y). */
function figura(g, roupa, pose, x, y, esc, rot = 0, t = 0, lado = 1) {
  const b = boneco({ ...roupa, pose: () => pose, x: () => 0, h: () => 0, esc: () => esc }), j = b.juntas(0);
  g.save(); g.translate(x, y); g.rotate(rot); g.scale(lado, 1); g.translate(-j.q[0], -j.q[1]); b.tempo = t; b.desenha(g, t); g.restore();
  const m = k => { const a = (j[k][0] - j.q[0]) * lado, c = j[k][1] - j.q[1]; return [x + a * cos(rot) - c * sin(rot), y + a * sin(rot) + c * cos(rot)]; };
  return { mao: m('mf'), mao2: m('mt'), pe: m('pl'), cab: m('cab') };
}

/* ================= FAR CRY: primeira pessoa, arco, posto em chamas, carta queimada ================= */
const TIRO = 3.0, BUM = 4.15, BARRIL = [452, 655];
function palmeira(g, x, y, h, vento, seed, cor, claro) {
  const r = sorteio(seed), topo = [x + vento * h * 0.5 + (r() - 0.5) * h * 0.2, y - h];
  g.strokeStyle = cor; g.lineCap = 'round'; for (let i = 0; i < 10; i++) { const p = i / 10, q = (i + 1) / 10, X = p => x + (topo[0] - x) * p * p; g.lineWidth = h * 0.05 * (1.25 - p * 0.6); g.beginPath(); g.moveTo(X(p), y - h * p); g.lineTo(X(q), y - h * q); g.stroke(); }
  for (let i = 0; i < 9; i++) {
    const a = -PI * (i + 0.5) / 9 + vento * 1.1, c = h * (0.42 + r() * 0.16), m = [topo[0] + cos(a) * c * 0.55, topo[1] + sin(a) * c * 0.5 - h * 0.3], f = [topo[0] + cos(a) * c + vento * c * 0.5, topo[1] + sin(a) * c * 0.35 + h * 0.2];
g.fillStyle = i % 3 === 1 ? claro : cor; const Q = p => [(1 - p) ** 2 * topo[0] + 2 * p * (1 - p) * m[0] + p * p * f[0], (1 - p) ** 2 * topo[1] + 2 * p * (1 - p) * m[1] + p * p * f[1]]; g.beginPath(); for (let k = 0; k <= 12; k++) { const [X, Y] = Q(k / 12); g.lineTo(X, Y - h * 0.03 * sin(k / 12 * PI)); } for (let k = 12; k >= 0; k--) { const [X, Y] = Q(k / 12); g.lineTo(X, Y + h * (k % 2 ? 0.085 : 0.045) * sin(k / 12 * PI)); } g.fill();
  }
  for (let i = 0; i < 3; i++) bola(g, topo[0] + (i - 1) * h * 0.035, topo[1] + h * 0.03, h * 0.026, '#4a2413');
}
const ceuIlha = () => uma('ilha', 1100, 1200, g => {
  g.fillStyle = deg(g, 0, 0, 0, 760, '#1b2a5c', '#7a3a78', '#f0634a', '#ffb347', '#ffe9a8'); g.fillRect(0, 0, 1100, 1200);
  const r = sorteio(5); brilho(g, 480, 600, 460, 'rgba(255,214,120,.9)'); bola(g, 480, 610, 82, '#fff6d0');
  for (let i = 0; i < 26; i++) { const y = 120 + r() * 420, x = r() * 1100, w = 120 + r() * 300; g.fillStyle = `rgba(${y > 330 ? '255,190,120' : '190,90,130'},${0.18 + r() * 0.2})`; g.beginPath(); g.ellipse(x, y, w, 7 + r() * 17, 0, 0, 7); g.fill(); }
  g.fillStyle = '#6b4a86'; g.beginPath(); g.moveTo(0, 700); [[0, 610], [90, 520], [160, 560], [260, 430], [330, 520], [420, 640], [620, 650], [760, 540], [850, 470], [930, 540], [1100, 500], [1100, 700]].forEach(p => g.lineTo(...p)); g.fill();
  g.fillStyle = '#4a3570'; g.beginPath(); g.moveTo(0, 700); [[0, 640], [120, 590], [240, 650], [700, 672], [880, 600], [1000, 630], [1100, 590], [1100, 700]].forEach(p => g.lineTo(...p)); g.fill();
  g.fillStyle = deg(g, 0, 690, 0, 820, '#ffcf7d', '#d2604f', '#4a2a52'); g.fillRect(0, 690, 1100, 510);
  for (let i = 0; i < 90; i++) { const y = 694 + r() * 110, w = 8 + r() * 50; g.fillStyle = `rgba(255,245,200,${0.25 + r() * 0.5})`; g.fillRect(480 + (r() - 0.5) * (90 + (y - 690) * 5), y, w, 2.2); }
});
/** O posto: torre, cabana, barris e vigias. `d` é o tempo depois da explosão. */
function posto(g, t, d) {
  g.drawImage(ceuIlha(), -130, -60);
  const v = d > 0 ? 0.55 * exp(-d * 1.6) : 0, r = sorteio(9);
  palmeira(g, 90, 720, 260, -0.1 - v + sin(t) * 0.02, 1, '#2b1b3d', '#4a2a4c'); palmeira(g, 655, 730, 300, 0.1 + v + sin(t + 1) * 0.02, 2, '#2b1b3d', '#4a2a4c');
  g.fillStyle = '#33203f'; g.beginPath(); g.moveTo(-200, 715); g.quadraticCurveTo(120, 650, 380, 694); g.quadraticCurveTo(620, 718, 950, 660); g.lineTo(950, 1200); g.lineTo(-200, 1200); g.fill();
  g.fillStyle = deg(g, 0, 700, 0, 900, '#7a3f3b', '#3a1f30'); g.beginPath(); g.moveTo(-200, 760); g.quadraticCurveTo(300, 690, 950, 750); g.lineTo(950, 1200); g.lineTo(-200, 1200); g.fill();
  // Torre de vigia: tomba com a explosão
  g.save(); g.translate(560, 712); g.rotate(d > 0.12 ? curva.i(f01(d, 0.12, 1.3)) * 1.35 : 0); for (const [a, b] of [[-38, -26], [38, 26]]) linha(g, '#23142c', 9, [a, 4], [b, -190]); for (let i = 0; i < 4; i++) linha(g, '#23142c', 5, [-36 + i * 3, -i * 46], [32 - i * 3, -46 - i * 46]); g.fillStyle = '#2c1a35'; g.fillRect(-50, -232, 100, 44); g.fillStyle = '#ffd98a'; g.fillRect(-30, -262, 60, 32); if (d <= 0) { bola(g, -4, -254, 8, '#160d1e'); g.fillRect(-11, -248, 15, 20); g.fillStyle = '#160d1e'; g.fillRect(-12, -247, 16, 18); } g.fillStyle = '#1d1126'; poli(g, [[-64, -260], [0, -302], [64, -260]]); g.fill(); g.restore();
  if (d <= 0) { const a = sin(t * 0.9) * 0.5 + 2.55; g.save(); g.globalCompositeOperation = 'lighter'; g.fillStyle = deg(g, 560, 460, 560 + cos(a) * 520, 460 + sin(a) * 520, 'rgba(255,240,190,.5)', 'rgba(255,240,190,0)'); poli(g, [[556, 462], [560 + cos(a - 0.11) * 560, 460 + sin(a - 0.11) * 560], [560 + cos(a + 0.11) * 560, 460 + sin(a + 0.11) * 560]]); g.fill(); g.restore(); }
  // Cabana
  g.fillStyle = '#3f2436'; g.fillRect(205, 640, 160, 92); g.fillStyle = '#ffbf5e'; g.fillRect(232, 664, 32, 28); g.fillStyle = '#1f1226'; g.fillRect(300, 662, 38, 70); g.fillStyle = '#6b3b2e'; poli(g, [[184, 646], [282, 578], [388, 646]]); g.fill(); for (let i = 0; i < 9; i++) linha(g, '#8a5038', 3, [192 + i * 23, 644], [274 + i * 2, 586]);
  linha(g, '#1d1126', 4, [400, 735], [400, 560]); g.fillStyle = '#e8432f'; g.beginPath(); g.moveTo(400, 562); for (let i = 0; i <= 8; i++) g.lineTo(400 + i * 8, 564 + sin(t * 7 - i * 0.8) * i * 0.7); for (let i = 8; i >= 0; i--) g.lineTo(400 + i * 8, 600 + sin(t * 7 - i * 0.8) * i * 0.7); g.fill();
  // Barris e caixas
  g.fillStyle = '#54342f'; g.fillRect(488, 672, 52, 50); linha(g, '#7a4d3c', 4, [490, 674], [538, 720]); linha(g, '#7a4d3c', 4, [538, 674], [490, 720]);
  if (d <= 0) for (const [x, y, k] of [[425, 690, 1], [478, 692, 1], [BARRIL[0], 655, 1]]) { g.fillStyle = deg(g, x - 17, 0, x + 17, 0, '#8f1d18', '#ef4b33', '#a02319'); g.fillRect(x - 17, y - 24, 34, 48); g.fillStyle = '#ff9a6b'; g.fillRect(x - 17, y - 24, 34, 4); g.fillStyle = '#6b1512'; g.fillRect(x - 18, y - 8, 36, 4); g.fillRect(x - 18, y + 9, 36, 4); g.fillStyle = '#ffd34d'; poli(g, [[x, y - 5], [x + 7, y + 7], [x - 7, y + 7]]); g.fill(); }
  // Vigias: patrulham e depois correm
  [[170, 1], [620, -1]].forEach(([x, s], i) => { const X = d > 0 ? x - s * d * 330 : x + sin(t * 0.8 + i * 2) * 26, f = t * (d > 0 ? 18 : 6), y = 742; g.strokeStyle = '#150c1c'; linha(g, '#150c1c', 8, [X, y], [X + sin(f) * 13, y + 34]); linha(g, '#150c1c', 8, [X, y], [X - sin(f) * 13, y + 34]); linha(g, '#150c1c', 17, [X, y - 4], [X, y - 34]); bola(g, X, y - 53, 10, '#150c1c'); linha(g, '#150c1c', 5, [X - 6, y - 26], [X + 24 * s, y - 20]); });
  g.fillStyle = '#1c1024'; g.beginPath(); g.moveTo(-200, 1200); for (let i = 0; i <= 60; i++) { const x = -200 + i * 19; g.lineTo(x, 812 + sin(i * 0.7) * 12 + (i % 2 ? -26 - r() * 30 : 0)); } g.lineTo(950, 1200); g.fill();
}
function fogo(g, x, y, d, tam, seed, dura = 1.5) {
  if (d < 0 || d > dura) return; const r = sorteio(seed), p = d / dura;
  g.save(); brilho(g, x, y, tam * 2.4 * exp(-d * 2.5), 'rgba(255,170,60,.9)');
  const b = []; for (let i = 0; i < 46; i++) { const a = r() * TAU, v = r() ** 0.5, k = curva.q(lim(d / (0.5 + r() * 0.5))); b.push([x + cos(a) * v * tam * k, y + sin(a) * v * tam * 0.8 * k - tam * 0.75 * p * p * (0.6 + r()), tam * (0.2 + r() * 0.24) * (0.45 + 0.55 * k), r()]); }
  for (const [cor, esc, ini, fim] of [['#2a1522', 1.18, 0.1, 1], ['#7d1f1c', 1.02, 0, 0.78], ['#e8431f', 0.86, 0, 0.62], ['#ff9a2b', 0.64, 0, 0.5], ['#fff0b0', 0.4, 0, 0.34]]) for (const [X, Y, R, q] of b) { const f = lim((p - ini) * 9 + 1) * lim((fim - p + q * 0.18) * 5); if (f > 0) bola(g, X, Y, R * esc * f, cor); }
  g.restore();
}
function folhas(g, abre, t, forca = 1) {
  const r = sorteio(77); for (let i = 0; i < 26; i++) {
    const s = i % 2 ? 1 : -1, y = 1040 - r() * 1120, x = 375 + s * (470 + r() * 90 + abre * (240 + r() * 200)), c = 300 + r() * 230, a = (s > 0 ? PI : 0) + (r() - 0.5) * 1.1 + sin(t * 1.4 + i) * 0.04, w = 32 + r() * 40, k = i / 26;
    g.save(); g.translate(x, y); g.rotate(a); g.scale(forca, forca); g.fillStyle = ['#0d1a1c', '#12282a', '#173a34', '#1f4d3c'][floor(k * 4)]; g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(c * 0.4, -w * 1.5, c, 0); g.quadraticCurveTo(c * 0.4, w * 1.5, 0, 0); g.fill(); linha(g, i % 3 ? '#2b5c48' : '#c96b3f', 3, [0, 0], [c * 0.94, 0]); for (let n = 1; n < 7; n++) for (const m of [-1, 1]) linha(g, 'rgba(255,170,110,.13)', 2, [c * n / 8, 0], [c * n / 8 + 32, m * w * 0.6]); g.restore();
  }
}
function flecha(g, x, y, k, giro) { g.save(); g.translate(x, y); g.scale(k, k); linha(g, '#2a1a18', 9, [0, 0], [-120, 420]); linha(g, '#a9673a', 5, [-1, 0], [-121, 420]); g.fillStyle = '#e9eef0'; poli(g, [[12, -44], [22, 6], [0, 14], [-10, 0]]); g.fill(); g.fillStyle = '#93a5ac'; poli(g, [[12, -44], [22, 6], [8, 8]]); g.fill(); g.translate(-100, 346); g.rotate(0.28); for (let i = 0; i < 3; i++) { const s = cos(giro + i * 2.094); g.fillStyle = i ? '#f2602e' : '#ffe3a1'; poli(g, [[0, -46], [44 * s, -18], [44 * s, 52], [0, 40]]); g.fill(); } g.restore(); }
function arco(g, sobe, puxa, t, solto) {
  const y = (1 - sobe) * 720 + sin(t * 2.2) * 5, tremor = puxa > 0.9 && !solto ? sin(t * 47) * 1.6 : 0; g.save(); g.translate(390 + tremor, 500 + y); g.rotate(0.17);
  const flex = puxa * 34, px = 40, topo = [66 + flex, -430 + flex], base = [66 + flex, 430 - flex], corda = [66 + flex + puxa * 105, 40 + puxa * 95];
  if (solto) { const v = sin(t * 120) * 16 * exp(-(t - TIRO) * 9); linha(g, '#f7e6c4', 3.5, topo, [66 + v, 0], base); } else linha(g, '#f7e6c4', 3.5, topo, corda, base);
  for (const [c, w] of [['#1d1011', 32], ['#6d3a22', 23], ['#b56b38', 8]]) { g.strokeStyle = c; g.lineWidth = w; g.lineCap = 'round'; g.beginPath(); g.moveTo(...topo); g.quadraticCurveTo(-34, -240, -18, -40); g.lineTo(-18, 40); g.quadraticCurveTo(-34, 240, ...base); g.stroke(); }
  for (const s of [-1, 1]) for (let i = 0; i < 4; i++) linha(g, i % 2 ? '#e8432f' : '#ffd9a0', 7, [-38 + i, s * (92 + i * 13)], [-4 + i * 2, s * (90 + i * 13)]);
  if (!solto) { g.save(); g.translate(-6, -52); g.rotate(-0.02); flecha(g, 0, -20, 0.92, 0.6); g.restore(); }
  // Mão que segura o arco
  g.fillStyle = '#5a3327'; poli(g, [[-52, 50], [22, 40], [-60, 700], [-280, 700]]); g.fill(); g.fillStyle = '#7a4a36'; poli(g, [[-50, 60], [-20, 56], [-150, 700], [-270, 700]]); g.fill(); g.fillStyle = '#2f4a3a'; poli(g, [[-92, 236], [14, 210], [-30, 700], [-300, 700]]); g.fill(); g.fillStyle = '#e8432f'; poli(g, [[-90, 206], [10, 184], [16, 218], [-98, 246]]); g.fill();
  for (let i = 0; i < 4; i++) { g.fillStyle = i % 2 ? '#241719' : '#33211f'; g.beginPath(); g.roundRect(-52, -46 + i * 26, 66, 27, 13); g.fill(); g.fillStyle = '#c98a62'; g.beginPath(); g.roundRect(-4, -43 + i * 26, 24, 21, 10); g.fill(); }
  // Mão que puxa
  if (!solto) { const [a, b] = corda; g.fillStyle = '#5a3327'; poli(g, [[a + 6, b + 12], [a + 60, b - 10], [a + 330, b + 560], [a + 130, b + 620]]); g.fill(); g.fillStyle = '#2f4a3a'; poli(g, [[a + 70, b + 150], [a + 140, b + 116], [a + 360, b + 560], [a + 130, b + 620]]); g.fill(); g.fillStyle = '#241719'; g.beginPath(); g.roundRect(a - 14, b - 34, 78, 74, 26); g.fill(); for (let i = 0; i < 3; i++) { g.fillStyle = '#c98a62'; g.beginPath(); g.roundRect(a - 22, b - 32 + i * 23, 34, 20, 10); g.fill(); } }
  g.restore();
}
/** Máscara de papel queimando ao contrário: 0 = cinza, 1 = inteiro. */
const ruido = () => uma('ruido', 150, 210, (g, w, h) => { const r = sorteio(21); g.fillStyle = '#000'; g.fillRect(0, 0, w, h); g.globalCompositeOperation = 'lighter'; for (let i = 0; i < 420; i++) { const x = r() * w, y = r() * h, R = 4 + r() * 24, f = g.createRadialGradient(x, y, 0, x, y, R); f.addColorStop(0, `rgba(255,255,255,${0.05 + r() * 0.1})`); f.addColorStop(1, 'transparent'); g.fillStyle = f; g.fillRect(0, 0, w, h); } });
let papel, mascara;
function queimada(im, p) {
  const n = ruido().getContext('2d').getImageData(0, 0, 150, 210), w = im.width, h = im.height; mascara ||= tela(150, 210); if (!papel || papel.width !== w) papel = tela(w, h);
  const m = mascara.getContext('2d'), g = papel.getContext('2d'), corte = folga => { const d = m.createImageData(150, 210); for (let i = 0; i < 31500; i++) { const x = i % 150 / 150 - 0.5, y = floor(i / 150) / 210 - 0.5, v = n.data[i * 4] / 255 * 0.55 + (1 - hypot(x, y) * 1.4) * 0.6; d.data[i * 4 + 3] = lim((v - (1.25 - p * 1.35) + folga) * 14) * 255; } m.putImageData(d, 0, 0); return mascara; };
  g.setTransform(1, 0, 0, 1, 0, 0); g.globalCompositeOperation = 'source-over'; g.clearRect(0, 0, w, h); g.imageSmoothingQuality = 'high'; g.drawImage(im, 0, 0); g.globalCompositeOperation = 'destination-in'; g.drawImage(corte(0), 0, 0, w, h);
  const b = uma('borda' + w, w, h, () => {}), q = b.getContext('2d'); q.globalCompositeOperation = 'source-over'; q.clearRect(0, 0, w, h); q.drawImage(im, 0, 0); q.globalCompositeOperation = 'source-in'; q.fillStyle = deg(q, 0, 0, 0, h, '#ffe9a0', '#ff8a24', '#ff4a17'); q.fillRect(0, 0, w, h); q.globalCompositeOperation = 'destination-in'; q.drawImage(corte(0.085), 0, 0, w, h);
  g.globalCompositeOperation = 'destination-over'; g.drawImage(b, 0, 0); return papel;
}
const brasas = (g, t, n, seed, forca = 1) => { const r = sorteio(seed); for (let i = 0; i < n; i++) { const v = 90 + r() * 260, y = A + 40 - ((r() * 1100 + t * v) % 1100), x = r() * L + sin(t * (1 + r() * 2) + i) * 34, s = 1.5 + r() * 4.5; g.globalAlpha = forca * (0.4 + 0.6 * abs(sin(t * 5 + i))); bola(g, x, y, s, i % 3 ? '#ff8a2b' : '#ffe08a'); } g.globalAlpha = 1; };
function chamas(g, y, alt, t, forca) { for (const [c, k, s] of [['#7d1f1c', 1.25, 0], ['#e8431f', 1, 2], ['#ff9a2b', 0.7, 4], ['#ffe58a', 0.36, 7]]) { g.fillStyle = c; g.beginPath(); g.moveTo(-20, A + 20); for (let x = -20; x <= 770; x += 9) g.lineTo(x, y + alt - alt * k * forca * (0.42 + 0.34 * abs(sin(x * 0.017 + t * 3.1 + s)) + 0.3 * abs(sin(x * 0.043 - t * 5.3 + s * 2)))); g.lineTo(770, A + 20); g.fill(); } }
const ilha = {
  s: 10, desenha(g, t, F, n) {
    if (t < TIRO + 0.12) {
      const mira = curva.io(f01(t, 1.5, 2.75)), z = 1.08 + mira * 0.85, bx = sin(t * 1.7) * 5 * (1 - mira * 0.7), by = sin(t * 2.6) * 6 * (1 - mira * 0.7);
      camera(g, mix(375, BARRIL[0] - 14, mira) + bx, mix(520, 640, mira) + by, z, sin(t * 1.1) * 0.006, () => posto(g, t, 0));
      if (mira > 0.2) { g.save(); g.globalAlpha = (mira - 0.2) * 0.75; const v = g.createRadialGradient(375, 500, 190, 375, 500, 620); v.addColorStop(0, 'rgba(10,5,15,0)'); v.addColorStop(1, 'rgba(10,5,15,1)'); g.fillStyle = v; g.fillRect(0, 0, L, A); g.restore(); }
      folhas(g, curva.io(f01(t, 0.25, 1.4)) + mira * 0.35, t, 1 + mira * 0.25);
      const solto = t > TIRO; arco(g, curva.o(f01(t, 0.95, 1.55)) - (solto ? 0.05 : 0), solto ? 0 : curva.io(f01(t, 1.7, 2.6)), t, solto); return;
    }
    if (t < BUM) { // câmera voando atrás da flecha
      const p = f01(t, TIRO + 0.12, BUM), q = p < 0.55 ? p * 1.35 : 0.7425 + (p - 0.55) * 0.572, z = 1.93 * (8.5 / 1.93) ** q, rr = sin(p * 9) * 0.05;
      camera(g, mix(438, BARRIL[0], q), mix(640, BARRIL[1], q), z, rr, () => posto(g, t, 0));
      const r = sorteio(floor(t * 30)); g.save(); g.translate(375, 500); g.globalAlpha = 0.6; g.fillStyle = '#ffe9c4'; for (let i = 0; i < 40; i++) { const a = r() * TAU, d = 220 + r() * 260; poli(g, [[cos(a) * d, sin(a) * d], [cos(a - 0.008) * 900, sin(a - 0.008) * 900], [cos(a + 0.008) * 900, sin(a + 0.008) * 900]]); g.fill(); } g.restore();
      const lado = sorteio(13); for (let i = 0; i < 9; i++) { const u = (lado() + p * 3.2) % 1, s = i % 2 ? 1 : -1, d = 120 + u * u * 900; g.save(); g.translate(375 + s * d, 560 + (lado() - 0.5) * d); g.rotate(s * 0.5 + i); g.fillStyle = '#10201f'; const c = 40 + u * 300; g.beginPath(); g.moveTo(-c, 0); g.quadraticCurveTo(0, -c * 0.4, c, 0); g.quadraticCurveTo(0, c * 0.4, -c, 0); g.fill(); g.restore(); }
      flecha(g, 392 - q * 14, 505 + sin(p * 30) * 5, mix(1.5, 0.72, q), t * 24); return;
    }
    const d = t - BUM; if (d < 0.07) { g.fillStyle = '#fffbe8'; g.fillRect(0, 0, L, A); return; }
    if (d < 2.1) { // plano aberto: tudo explode em cadeia
      const tr = 26 * exp(-d * 2.2) + 14 * exp(-abs(d - 0.55) * 6), lento = d < 0.7 ? d : 0.7 + (d - 0.7) * 0.72; camera(g, 385 + sin(t * 97) * tr, 545 + cos(t * 83) * tr, mix(1.55, 1.12, curva.o(lim(d / 1.5))), sin(t * 61) * tr * 0.0008, () => {
        posto(g, t, lento); veu(g, '#ff7a2b', 0.3 * exp(-d * 1.4)); fogo(g, 452, 650, lento, 185, 3); fogo(g, 290, 620, lento - 0.28, 150, 4); fogo(g, 560, 610, lento - 0.5, 170, 5); fogo(g, 130, 700, lento - 0.8, 120, 6);
        const r = sorteio(31); for (let i = 0; i < 46; i++) { const a = -r() * PI, v = 260 + r() * 640, k = lento - (i % 3) * 0.25; if (k < 0) continue; const X = 440 + cos(a) * v * k, Y = 650 + sin(a) * v * k + 620 * k * k; if (Y > 830) continue; g.save(); g.translate(X, Y); g.rotate(k * (4 + r() * 9)); g.fillStyle = i % 4 ? '#1d1126' : '#ef4b33'; const s = 6 + r() * 14; g.fillRect(-s, -s * 0.35, s * 2, s * 0.7); g.restore(); }
      }); folhas(g, 0.75 + 0.8 * exp(-d * 2), t); if (d > 1.1) chamas(g, 1000 - 1500 * curva.i(f01(d, 1.1, 2.1)), 900, t, 1); veu(g, '#fffbe8', 1 - (d - 0.07) * 7); return;
    }
    const e = d - 2.1; g.fillStyle = deg(g, 0, 0, 0, A, '#1a0c14', '#4a1716', '#c23c18'); g.fillRect(0, 0, L, A); brilho(g, 375, 820, 620, 'rgba(255,120,40,.55)');
    const fr = sorteio(8); for (let i = 0; i < 16; i++) { const y = A - ((fr() * 1200 + t * (40 + fr() * 50)) % 1300) + 100; g.globalAlpha = 0.16; bola(g, fr() * L, y, 70 + fr() * 130, '#0e070c'); } g.globalAlpha = 1;
    for (const [x, h, s] of [[40, 420, 3], [720, 470, 4]]) palmeira(g, x, 1010, h * 1.5, (x < 300 ? -0.08 : 0.08) + sin(t * 1.3 + s) * 0.03, s, '#12080e', '#1d0d12');
    brasas(g, t, 60, 12); const q = f01(e, 0.15, 1.5), im = q < 1 ? queimada(F.frente, curva.io(q)) : comBrilho(F.frente, n, ((e - 1.5) * 0.45) % 1.3, 1);
    brilho(g, 375, 500, 560, `rgba(255,140,50,${0.35 + 0.1 * sin(t * 9)})`); girar(g, im, 375, 462 + sin(t * 1.2) * 6, 800, sin((e - 0.8) * 1.1) * 0.24 * f01(e, 0.8, 1.8));
    chamas(g, 895, 150, t, 0.75 + 0.5 * exp(-e * 2)); brasas(g, t + 40, 34, 14); veu(g, '#ffb347', 0.9 - e * 2.4);
  },
  arte(g) { camera(g, 420, 610, 1.35, 0, () => { posto(g, 1, 0); }); g.save(); g.translate(95, 40); g.scale(0.92, 0.92); arco(g, 1, 1, 2, false); g.restore(); folhas(g, 0.7, 1); },
};

/* ================= HOMEM-ARANHA: gibi, queda livre entre prédios, balanço, carta pendurada ================= */
const ACROBATA = { capa: null, arma: null, roupa: { bracoT: '#0b5a63', pernaT: '#1b1a3a', pe2: '#ffb02e', perna: '#28265a', pe: '#ffc24d', joelho: '#4a47a0', tronco: '#12909a', placa: '#5fe0d2', cinto: '#ffb02e', saia: null, gola: '#ff6a3d', braco: '#12909a', ombro: '#5fe0d2', mao: '#ffb02e', rim: '#ff5fa8' },
  cabeca(g, k, rim) { const v = this.tempo * 13; g.fillStyle = k('#ff6a3d'); g.beginPath(); g.moveTo(-6, 6); for (let i = 1; i <= 8; i++) g.lineTo(-6 - i * 11, 8 + sin(v - i * 0.8) * i * 1.3); for (let i = 8; i >= 1; i--) g.lineTo(-6 - i * 11, 20 + sin(v - i * 0.8) * i * 1.3); g.fill(); g.fillStyle = k('#c98a62'); g.beginPath(); g.arc(1, 0, 14.5, 0, 7); g.fill(); g.fillStyle = k('#e9e4ff'); poli(g, [[-13, 8], [-19, -6], [-24, -18], [-12, -18], [-10, -28], [2, -21], [10, -27], [15, -10], [2, -9], [-8, -2]]); g.fill(); if (!rim) { g.fillStyle = '#1b1a3a'; g.beginPath(); g.roundRect(0, -8, 17, 11, 4); g.fill(); g.fillStyle = '#ffd23e'; g.beginPath(); g.roundRect(4, -6, 12, 7, 3); g.fill(); } } };
const M = {
  cai: { tr: 8, aS: 128, aE: 18, bS: -122, bE: -20, lH: 34, lK: 46, rH: -30, rK: 60 }, lanca: { tr: 14, aS: 158, aE: 4, bS: -60, bE: 30, lH: 62, lK: 90, rH: -20, rK: 50 },
  balanca: { tr: 12, aS: 172, aE: 4, bS: -70, bE: 20, lH: 74, lK: 40, rH: 26, rK: 78 }, estica: { tr: -30, aS: 176, aE: 2, bS: -100, bE: 10, lH: 96, lK: 6, rH: 62, rK: 60 },
  mortal: { tr: 44, aS: 74, aE: 60, bS: 60, bE: 70, lH: 116, lK: 126, rH: 104, rK: 128 }, pose: { tr: -18, aS: 118, aE: 10, bS: -118, bE: 10, lH: 66, lK: 96, rH: -34, rK: 40 }, agacha: { tr: 40, aS: 58, aE: 10, bS: -86, bE: 30, lH: 96, lK: 132, rH: 26, rK: 118 },
};
const entre = (k, t) => chave(t, k);
const reticula = (g, cor, passo, f) => { g.fillStyle = cor; for (let y = 0; y < A + passo; y += passo * 0.866) for (let x = (floor(y / (passo * 0.866)) % 2) * passo / 2; x < L + passo; x += passo) { const r = f(x, y) * passo * 0.6; if (r > 0.6) { g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); } } };
/** Olhando para baixo: as quatro paredes do desfiladeiro de prédios passam pela câmera. */
function queda(g, t) {
  const cx = 375 + sin(t * 1.3) * 26, cy = 520, fundo = max(1.15, 9 - t * 4.7), em = (x, y, z) => [cx + x * 420 / z, cy + y * 420 / z], X = 1, Y = 1.35;
  g.fillStyle = '#120a2e'; g.fillRect(0, 0, L, A);
  const paredes = [[[-X, -Y], [X, -Y], '#3a1a78', '#ff5fa8'], [[X, -Y], [X, Y], '#1d1257', '#ffd23e'], [[X, Y], [-X, Y], '#2a1668', '#5fe0d2'], [[-X, Y], [-X, -Y], '#170f47', '#ffd23e']];
  paredes.forEach(([a, b, cor, luz], n) => {
    g.fillStyle = cor; poli(g, [em(...a, 0.2), em(...b, 0.2), em(...b, fundo), em(...a, fundo)]); g.fill();
    const r = sorteio(n + 3), cel = Array.from({ length: 160 }, () => r()), desl = t * 4.7;
    for (let k = 40; k >= 0; k--) { const z = k * 0.24 - (desl % 0.24) + 0.2, z2 = z + 0.13; if (z < 0.22 || z2 > fundo) continue; const id = k + floor(desl / 0.24); for (let c = 0; c < 6; c++) { const v = cel[(id * 7 + c * 3) % 160]; const u = (c + 0.2) / 6, w = (c + 0.8) / 6, P = q => [a[0] + (b[0] - a[0]) * q, a[1] + (b[1] - a[1]) * q]; g.fillStyle = v > 0.62 ? luz : v > 0.45 ? '#7a4fd0' : '#0d0828'; g.globalAlpha = lim(1.3 - z / 9); poli(g, [em(...P(u), z), em(...P(w), z), em(...P(w), z2), em(...P(u), z2)]); g.fill(); } g.globalAlpha = 1; if (id % 9 === 0) { g.strokeStyle = luz; g.lineWidth = 9 / z; g.beginPath(); g.moveTo(...em(...a, z)); g.lineTo(...em(...b, z)); g.stroke(); } }
  });
  const [x0, y0] = em(-X, -Y, fundo), [x1, y1] = em(X, Y, fundo), w = x1 - x0, h = y1 - y0; g.fillStyle = '#1a1238'; g.fillRect(x0, y0, w, h); g.save(); g.beginPath(); g.rect(x0, y0, w, h); g.clip(); g.fillStyle = '#e9e4ff'; for (let i = 0; i < 9; i++) g.fillRect(cx - w * 0.006, y0 + ((i / 9 + t * 0.3) % 1) * h, w * 0.012, h * 0.05); for (let i = 0; i < 16; i++) { const s = i % 2 ? 1 : -1, y = (i * 0.137 + s * t * 0.35 + 9) % 1, X0 = cx + s * w * (0.12 + (i % 4 > 1 ? 0.14 : 0)); g.fillStyle = ['#ffd23e', '#ff5fa8', '#5fe0d2'][i % 3]; g.beginPath(); g.roundRect(X0 - w * 0.035, y0 + y * h, w * 0.07, h * 0.075, w * 0.015); g.fill(); g.fillStyle = s > 0 ? '#ff4a3d' : '#fffbe0'; g.fillRect(X0 - w * 0.03, y0 + y * h, w * 0.06, h * 0.012); } g.restore();
  const r = sorteio(floor(t * 24)); g.fillStyle = 'rgba(255,255,255,.7)'; for (let i = 0; i < 34; i++) { const a = r() * TAU, d = 330 + r() * 120; poli(g, [[cx + cos(a) * d, cy + sin(a) * d], [cx + cos(a - 0.006) * 900, cy + sin(a - 0.006) * 900], [cx + cos(a + 0.006) * 900, cy + sin(a + 0.006) * 900]]); g.fill(); }
}
function cidade(g, anda, t) {
  g.fillStyle = deg(g, 0, 0, 0, 900, '#2a1668', '#a2267f', '#ff6a5e', '#ffc27a'); g.fillRect(-300, -300, 1400, 1500); reticula(g, 'rgba(255,220,140,.35)', 22, (x, y) => lim((y - 250) / 700)); bola(g, 520, 330, 170, '#fff0c9'); g.save(); g.beginPath(); g.arc(520, 330, 170, 0, 7); g.clip(); reticula(g, 'rgba(255,140,120,.5)', 16, (x, y) => lim((x - 430) / 300)); g.restore();
  for (const [vel, seed, larg, alt, cor, luz, topo] of [[0.12, 5, 110, 420, '#7d2486', '#ffb0a0', '#b03a96'], [0.4, 9, 165, 250, '#3d1a78', '#ffd23e', '#ff5fa8'], [1.1, 14, 270, 60, '#150c3a', '#5fe0d2', '#5fe0d2']]) { const r = sorteio(seed), q = Array.from({ length: 10 }, () => [r(), r(), r()]), c = 10 * larg; q.forEach(([a, b, e], i) => { const x = ((i * larg - anda * vel) % c + c) % c - larg * 1.5, y = A - alt - a * 330, w = larg * (0.68 + b * 0.25); if (x > 1000) return; g.fillStyle = cor; g.fillRect(x, y, w, 1200); g.fillStyle = topo; g.fillRect(x, y, w, 7); if (e > 0.55) { g.fillStyle = cor; g.fillRect(x + w * 0.4, y - 60, 6, 60); g.fillRect(x + w * 0.2, y - 26, w * 0.4, 26); } g.fillStyle = luz; for (let k = 0; k < 5; k++) for (let n = 0; n < 16; n++) if ((i * 5 + k * 7 + n * 3 + seed) % 5 < 2) g.fillRect(x + w * (0.1 + k * 0.17), y + 26 + n * larg * 0.2, w * 0.09, larg * 0.09); }); }
}
function corda(g, de, ate) { linha(g, '#150c3a', 12, de, ate); linha(g, '#ffd23e', 6, de, ate); }
function moldado(g, pontos, p, cor, pinta) { // quadrinho que entra deslizando
  if (p <= 0) return; g.save(); const k = 1 - curva.q(p); g.translate(k * 800 * (pontos.lado || 1), 0); poli(g, pontos); g.fillStyle = cor; g.fill(); g.save(); g.clip(); pinta(); g.restore(); g.strokeStyle = '#fff'; g.lineWidth = 16; g.lineJoin = 'miter'; poli(g, pontos); g.stroke(); g.restore();
}
const quadro1 = Object.assign([[-20, -20], [770, -20], [770, 290], [-20, 380]], { lado: 1 }), quadro2 = Object.assign([[-20, 380], [770, 290], [770, 660], [-20, 610]], { lado: -1 }), quadro3 = Object.assign([[-20, 610], [770, 660], [770, 1020], [-20, 1020]], { lado: 1 });
const teto = {
  s: 10.2, desenha(g, t, F, n) {
    if (t < 1.75) { queda(g, t); const p = f01(t, 0, 1.75), z = mix(3.6, 1.45, curva.o(lim(t / 0.7))) - p * 0.25; figura(g, ACROBATA, { ...M.cai, bS: -122 + sin(t * 9) * 10, aS: 128 + sin(t * 8) * 10 }, 375 + sin(t * 2.4) * 50, mix(330, 520, curva.o(lim(t / 0.8))), z, 2.6 + t * 0.9, t); veu(g, '#fff', 1 - t * 6); return; }
    if (t < 3.0) { // três quadrinhos
      const u = t - 1.75; g.fillStyle = '#fff'; g.fillRect(0, 0, L, A); if (u < 0.3) queda(g, 1.75);
      moldado(g, quadro1, lim(u / 0.2), '#ff5fa8', () => { reticula(g, 'rgba(255,210,62,.8)', 20, (x, y) => lim(1 - x / 700)); g.fillStyle = '#c98a62'; g.beginPath(); g.ellipse(395, 190, 330, 260, 0, 0, 7); g.fill(); g.fillStyle = '#a86a48'; poli(g, [[640, 170], [770, 250], [660, 270]]); g.fill(); g.fillStyle = '#e9e4ff'; poli(g, [[-20, 90], [120, 40], [180, -40], [800, -40], [740, 40], [600, 30], [470, 66], [330, 40], [180, 110], [100, 260], [-20, 330]]); g.fill(); g.fillStyle = '#1b1a3a'; g.beginPath(); g.roundRect(170, 96, 520, 140, 50); g.fill(); g.fillStyle = deg(g, 200, 100, 680, 230, '#ffd23e', '#ff8a3d'); g.beginPath(); g.roundRect(196, 114, 468, 104, 40); g.fill(); g.save(); g.clip(); for (let i = 0; i < 7; i++) { g.fillStyle = 'rgba(27,26,58,.55)'; g.fillRect(210 + i * 70, 220 - 25 - (i * 37 % 60), 44, 90); } g.fillStyle = 'rgba(255,255,255,.8)'; const b = u * 700 - 100; poli(g, [[200 + b, 100], [250 + b, 100], [210 + b, 230], [160 + b, 230]]); g.fill(); g.restore(); });
      moldado(g, quadro2, lim((u - 0.28) / 0.2), '#ffd23e', () => { reticula(g, 'rgba(255,106,61,.75)', 20, x => lim(x / 750)); const k = lim((u - 0.42) / 0.3); g.save(); g.translate(300, 475); g.rotate(-0.12); g.fillStyle = '#12909a'; poli(g, [[-400, -70], [-110, -62], [-110, 66], [-400, 90]]); g.fill(); g.fillStyle = '#5fe0d2'; poli(g, [[-400, -70], [-110, -62], [-110, -30], [-400, -30]]); g.fill(); g.fillStyle = '#1b1a3a'; g.beginPath(); g.roundRect(-150, -78, 150, 140, 22); g.fill(); g.fillStyle = '#ff5fa8'; g.beginPath(); g.roundRect(-128, -56, 90, 34, 10); g.fill(); g.fillStyle = '#ffb02e'; g.beginPath(); g.roundRect(-20, -52, 120, 104, 40); g.fill(); for (let i = 0; i < 4; i++) { g.fillStyle = i % 2 ? '#ffc24d' : '#ff9a1e'; g.beginPath(); g.roundRect(62, -56 + i * 27, 66, 29, 14); g.fill(); } if (k > 0) { corda(g, [120, -66], [120 + 460 * k, -66 - 40 * k]); g.translate(130 + 460 * k, -68 - 40 * k); for (const m of [-1, 0, 1]) { g.strokeStyle = '#1b1a3a'; g.lineWidth = 13; g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(60, m * 60, 24, m * 74 + (m ? 0 : -2)); g.stroke(); } } g.restore(); if (k > 0 && k < 1) brilho(g, 420, 420, 170, 'rgba(255,255,255,.9)'); });
      moldado(g, quadro3, lim((u - 0.56) / 0.2), '#2a1668', () => { reticula(g, 'rgba(95,224,210,.55)', 20, (x, y) => lim((y - 640) / 400)); g.fillStyle = '#7d2486'; g.fillRect(420, 760, 400, 300); g.fillStyle = '#ff5fa8'; g.fillRect(400, 742, 400, 32); const k = lim((u - 0.76) / 0.12), x = 470; for (let i = 0; i < 7; i++) { g.fillStyle = '#ffd23e'; g.fillRect(450 + (i % 4) * 78, 810 + floor(i / 4) * 80, 40, 48); } if (k > 0) { const o = (1 - k) * -300; corda(g, [-60 + o, 990], [x + o, 742]); g.strokeStyle = '#fff'; g.lineWidth = 15; g.beginPath(); g.moveTo(x + o - 8, 742); g.quadraticCurveTo(x + o + 40, 690, x + o + 56, 760); g.stroke(); } if (k >= 1) impacto(g, x + 40, 742, u - 0.88, 190, '#ffd23e', 4); });
      return;
    }
    if (t < 6.0) { // balanço rasante e subida
      const u = t - 3, voo = u > 1.75, a = mix(-1.05, 1.0, curva.io(f01(u, 0, 1.75))), R = 690, py = -230, x = voo ? 375 : 375 + sin(a) * 120, y = voo ? 0 : py + cos(a) * R + 150, anda = chave(u, [[0, 0], [1.75, 2300, 'o'], [3, 3000]]);
      if (!voo) { camera(g, x + 40, mix(640, 560, abs(a)), 1.12, a * -0.16, () => { cidade(g, anda, t); const P = figura(g, ACROBATA, entre([[0, M.lanca], [0.6, M.balanca], [1.15, M.balanca], [1.7, M.estica]], u), x, y, 1.55, -a * 0.75, t); corda(g, P.mao, [P.mao[0] - sin(a) * 1200, P.mao[1] - cos(a) * 1200]); g.save(); g.globalCompositeOperation = 'destination-over'; g.restore();
          // trem passa por baixo
          const tx = 1500 - u * 1500; for (let i = 0; i < 4; i++) { const X = tx + i * 330; g.fillStyle = '#e9e4ff'; g.beginPath(); g.roundRect(X, 832, 320, 128, 20); g.fill(); g.fillStyle = '#ff5fa8'; g.fillRect(X, 916, 320, 14); for (let k = 0; k < 5; k++) { g.fillStyle = '#ffd23e'; g.fillRect(X + 18 + k * 60, 850, 44, 48); } } g.fillStyle = '#150c3a'; g.fillRect(-200, 958, 1300, 26); });
        const r = sorteio(floor(t * 24)); g.fillStyle = 'rgba(255,255,255,.75)'; for (let i = 0; i < 20; i++) g.fillRect(r() * L - 150, r() * A, 120 + r() * 260, 2 + r() * 4); veu(g, '#fff', 1 - u * 7); return; }
      const w = u - 1.75, s = w < 0.55 ? w : 0.55 + (w - 0.55) * 0.35, gir = curva.o(lim(w / 0.75)) * TAU;
      g.fillStyle = deg(g, 0, 0, 0, A, '#1a1050', '#5a1f86', '#ff5fa8'); g.fillRect(0, 0, L, A); reticula(g, 'rgba(255,210,62,.55)', 26, (x, y) => lim((y - 420) / 700)); bola(g, 375, 455, 330 + s * 30, '#ffd23e'); g.save(); g.beginPath(); g.arc(375, 455, 330 + s * 30, 0, 7); g.clip(); reticula(g, 'rgba(255,106,61,.7)', 20, (x, y) => lim((y - 380) / 480)); g.restore();
      const cy = 1050 - curva.o(lim(w / 0.6)) * 590 - s * 20; g.save(); g.translate(16, 16); g.globalAlpha = 0.35; g.restore(); figura(g, ACROBATA, entre([[0, M.estica], [0.22, M.mortal], [0.62, M.mortal], [0.85, M.pose]], w), 375, cy, 2.35, gir, t);
      const r = sorteio(6); for (let i = 0; i < 14; i++) { const a = r() * TAU, d = 390 + r() * 60; g.fillStyle = '#fff'; poli(g, [[375 + cos(a) * d, 455 + sin(a) * d], [375 + cos(a - 0.02) * 800, 455 + sin(a - 0.02) * 800], [375 + cos(a + 0.02) * 800, 455 + sin(a + 0.02) * 800]]); g.fill(); } veu(g, '#fff', 1 - w * 8); return;
    }
    // A carta desce pendurada em duas cordas, com a acrobata em cima
    const e = t - 6, a = 0.3 * exp(-e * 0.85) * cos(e * 3.1), desce = curva.q(lim(e / 0.6)), alt = 700; camera(g, 375, 500, 1.02, 0, () => cidade(g, 500 + e * 30, t));
    g.save(); g.translate(375, -520); g.rotate(a); g.translate(0, 520 - (1 - desce) * 1100); const topo = 600 - alt / 2; corda(g, [-190, -700], [-190, topo + 20]); corda(g, [190, -700], [190, topo + 20]);
    const lava = f01(e, 0.9, 1.6); const plana = uma('plana', 1100, 1400, () => {}), o = plana.getContext('2d'); o.clearRect(0, 0, 1100, 1400); girar(o, lava > 0 ? comBrilho(F.frente, n, ((e - 0.9) * 0.42) % 1.3, 1) : F.frente, 550, 700, alt * 1.6, a * 0.7 + sin(e * 1.5) * 0.1 * lava); g.drawImage(plana, -550 / 1.6, 600 - 700 / 1.6, 1100 / 1.6, 1400 / 1.6); for (const s of [-1, 1]) { bola(g, s * 190, topo + 12, 19, '#150c3a'); bola(g, s * 190, topo + 12, 11, '#ffd23e'); }
    const chega = f01(e, 0.55, 0.85); if (chega > 0) { const im = max(0, 1 - (e - 0.85) * 5); figura(g, ACROBATA, entre([[0.55, M.mortal], [0.85, M.agacha]], e), -20, topo - 78 - (1 - curva.i(chega)) * 460 + (e > 0.85 ? im * 8 : 0), 1.5, (1 - chega) * -5, t); if (e > 0.85) impacto(g, 0, topo, e - 0.85, 210, '#ffd23e', 9); } g.restore();
    const r = sorteio(19); for (let i = 0; i < 40; i++) { const y = ((r() * 1100 + e * (120 + r() * 160)) % 1100) - 50, x = r() * L + sin(e * 2 + i) * 30; g.save(); g.translate(x, y); g.rotate(e * 3 + i); g.scale(1, cos(e * 5 + i)); g.fillStyle = ['#ffd23e', '#ff5fa8', '#5fe0d2', '#fff'][i % 4]; g.fillRect(-7, -5, 14, 10); g.restore(); } veu(g, '#fff', 1 - e * 7);
  },
  arte(g) { camera(g, 385, 520, 1.12, 0.12, () => { cidade(g, 700, 1); const P = figura(g, ACROBATA, M.balanca, 330, 600, 2, -0.3, 1); corda(g, P.mao, [P.mao[0] + 420, P.mao[1] - 1100]); }); },
};

/* ================= STAR WARS: cinema de espaço, frota, telecinese, carta montada por fragmentos ================= */
const NOVA = { capa: ['#7a3416', '#d9692b'], arma: null, roupa: { bracoT: '#23303d', pernaT: '#1c2733', pe2: '#121a22', perna: '#2c3b49', pe: '#1a242e', joelho: '#c98f4a', tronco: '#3b4c5c', placa: '#e0a45a', cinto: '#7fffd0', saia: '#8a3f1c', gola: '#d9692b', braco: '#e0a45a', ombro: '#ffd08a', mao: '#7fffd0', rim: '#a8ffe4' },
  cabeca(g, k, rim) { g.fillStyle = k('#8a5636'); g.beginPath(); g.arc(1, 0, 14, 0, 7); g.fill(); g.fillStyle = k('#20141c'); poli(g, [[-12, 10], [-18, -6], [-10, -19], [6, -20], [15, -11], [3, -9], [-5, -3]]); g.fill(); g.beginPath(); g.moveTo(-12, -6); for (let i = 1; i < 8; i++) g.lineTo(-12 - i * 6, -6 + i * 8 + sin(this.tempo * 5 - i * 0.6) * i); for (let i = 7; i > 0; i--) g.lineTo(-20 - i * 6, -2 + i * 8 + sin(this.tempo * 5 - i * 0.6) * i); g.fill(); if (!rim) { g.fillStyle = '#7fffd0'; g.fillRect(3, -5, 12, 3.5); } } };
const N = { firme: { tr: 8, aS: 46, aE: 40, bS: -28, bE: 40, lH: 34, lK: 26, rH: -34, rK: 14 }, escudo: { tr: 16, aS: 92, aE: 12, bS: -40, bE: 40, lH: 52, lK: 52, rH: -44, rK: 22 }, ergue: { tr: -12, aS: 142, aE: 14, bS: -128, bE: -14, lH: 28, lK: 14, rH: -30, rK: 12 }, lanca: { tr: 34, aS: 96, aE: 2, bS: 84, bE: 8, lH: 66, lK: 56, rH: -54, rK: 14 } };
const cosmo = () => uma('cosmo', 1100, 1300, g => { g.fillStyle = deg(g, 0, 0, 500, 1300, '#04111c', '#08263a', '#0b4a4e'); g.fillRect(0, 0, 1100, 1300); const r = sorteio(3); for (let i = 0; i < 26; i++) brilho(g, 120 + i * 36 + r() * 120, 200 + i * 30 + (r() - 0.5) * 340, 110 + r() * 200, `rgba(${i % 3 ? '30,170,150' : '240,120,60'},${0.08 + r() * 0.14})`); for (let i = 0; i < 520; i++) bola(g, r() * 1100, r() * 1300, 0.5 + r() ** 5 * 3.2, i % 6 ? '#dff' : '#ffc890'); });
function planeta(g, x, y, R) { brilho(g, x, y, R * 1.5, 'rgba(90,255,210,.35)'); g.save(); g.beginPath(); g.arc(x, y, R, 0, 7); g.clip(); g.fillStyle = deg(g, x - R, y - R, x + R, y + R, '#d6fff0', '#3fbf9e', '#0c4a52', '#041620'); g.fillRect(x - R, y - R, 2 * R, 2 * R); const r = sorteio(17); for (let i = 0; i < 20; i++) { g.fillStyle = `rgba(${i % 2 ? '10,70,80' : '220,255,240'},${0.1 + r() * 0.14})`; g.beginPath(); g.ellipse(x + (r() - 0.5) * R, y - R + i * R * 0.1, R * (0.5 + r()), R * (0.015 + r() * 0.04), 0.18, 0, 7); g.fill(); } g.fillStyle = deg(g, x - R * 0.2, y, x + R, y + R * 0.6, 'rgba(2,12,20,0)', 'rgba(2,12,20,.9)'); g.fillRect(x - R, y - R, 2 * R, 2 * R); g.restore();
  const q = sorteio(23); for (let i = 0; i < 130; i++) { const a = q() * TAU, d = R * (1.5 + q() * 0.35), X = cos(a) * d, Y = sin(a) * d * 0.2; if (Y < 0 && hypot(X, Y * 1) < R) continue; g.save(); g.translate(x, y); g.rotate(-0.25); g.fillStyle = i % 3 ? '#b8e8da' : '#f0a868'; g.translate(X, Y); g.rotate(q() * 6); const s = R * (0.006 + q() * 0.03); poli(g, [[-s, 0], [0, -s * 0.8], [s, s * 0.2], [0, s * 0.7]]); g.fill(); g.restore(); } }
/** Caça original: anel aberto com cabine suspensa. */
function caca(g, x, y, k, rot, cor, motor) { g.save(); g.translate(x, y); g.rotate(rot); g.scale(k, k); if (motor) { g.save(); g.globalCompositeOperation = 'lighter'; g.fillStyle = deg(g, -30, 0, -210, 0, motor, 'transparent'); for (const s of [-34, 34]) { poli(g, [[-20, s - 7], [-220, s], [-20, s + 7]]); g.fill(); } g.restore(); } g.strokeStyle = '#16232c'; g.lineWidth = 20; g.beginPath(); g.ellipse(0, 0, 34, 52, 0, 0.75, TAU - 0.75); g.stroke(); g.strokeStyle = cor; g.lineWidth = 11; g.beginPath(); g.ellipse(0, 0, 34, 52, 0, 0.75, TAU - 0.75); g.stroke(); g.fillStyle = '#d7e4e6'; poli(g, [[-46, -8], [30, -13], [86, 0], [30, 13], [-46, 8]]); g.fill(); g.fillStyle = '#7f979d'; poli(g, [[-46, 0], [86, 0], [30, 13], [-46, 8]]); g.fill(); g.fillStyle = '#0b1c26'; g.beginPath(); g.ellipse(26, -3, 20, 6, 0, 0, 7); g.fill(); g.fillStyle = '#7fffd0'; g.fillRect(18, -7, 15, 3); g.restore(); }
/** Cargueiro original: espinha com discos. */
function nau(g, x, y, k) { g.save(); g.translate(x, y); g.scale(k, k); g.fillStyle = '#1b2b36'; g.fillRect(-250, -13, 520, 26); [[-190, 78], [-105, 100], [-10, 118], [90, 96], [170, 64]].forEach(([X, h], i) => { g.fillStyle = '#2b3f4c'; g.beginPath(); g.ellipse(X, 0, 26, h, 0, 0, 7); g.fill(); g.fillStyle = '#4b6472'; g.beginPath(); g.ellipse(X - 7, -4, 17, h * 0.88, 0, 0, 7); g.fill(); g.fillStyle = '#f0a868'; for (let n = -3; n <= 3; n++) if ((n + i) % 2) g.fillRect(X - 9, n * h * 0.24, 7, 4); }); g.fillStyle = '#c4572a'; poli(g, [[270, -22], [350, 0], [270, 22]]); g.fill(); g.restore(); }
const canion = () => uma('canion', 1200, 1100, g => { const r = sorteio(41); g.fillStyle = deg(g, 0, 0, 0, 800, '#04111c', '#0b3a48', '#1f8f86', '#ffc58a'); g.fillRect(0, 0, 1200, 1100); for (let i = 0; i < 160; i++) bola(g, r() * 1200, r() * 420, 0.6 + r() * 1.7, '#dff'); planeta(g, 300, 250, 120); for (const [y, h, c, l, passo] of [[720, 300, '#1b6c70', '#4fc2ae', 90], [780, 380, '#0e4250', '#2a8f8c', 130]]) for (let x = -60; x < 1260; x += passo * (0.6 + r() * 0.5)) { const H = h * (0.25 + r() ** 1.6 * 0.95) * (0.35 + abs(x - 600) / 600), w = passo * (0.35 + r() * 0.45), i = (r() - 0.5) * 70; g.fillStyle = c; poli(g, [[x - w, y + 80], [x + i, y - H], [x + w, y + 80]]); g.fill(); g.fillStyle = l; poli(g, [[x - w, y + 80], [x + i, y - H], [x - w * 0.1, y + 80]]); g.fill(); } g.fillStyle = '#0a2c38'; g.fillRect(0, 790, 1200, 400); g.fillStyle = deg(g, 0, 790, 0, 1100, '#23746f', '#0b3440', '#051a24'); g.beginPath(); g.moveTo(0, 812); for (let i = 0; i <= 24; i++) g.lineTo(i * 50, 802 + r() * 14); g.lineTo(1200, 1100); g.lineTo(0, 1100); g.fill(); });
const aneis = [0, 1, 2];
function colosso(g, x, y, t, dor, d) { // máquina original: três anéis e um núcleo
  if (d > 1.6) return; const suga = d > 0 ? curva.i(lim(d / 0.5)) : 0, k = (1 - suga * 0.93) * (1 + dor * 0.03);
  g.save(); g.translate(x + dor * 14, y); g.scale(k, k); g.rotate(suga * 5); for (const [a, b] of [[-150, 330], [0, 345], [150, 330]]) { linha(g, '#0a1a22', 26, [a * 0.35, 90], [a * 0.95, 200], [a, b]); linha(g, '#5f4a3f', 13, [a * 0.35, 90], [a * 0.95, 200], [a, b]); bola(g, a * 0.95, 200, 18, '#c4572a'); }
  aneis.forEach(i => { const w = abs(cos(t * (0.7 + i * 0.3) + i)) * (175 - i * 34) + 16, h = 175 - i * 34; for (const [c, l] of [['#0a1a22', 30], [['#c4572a', '#8f7a68', '#e0a45a'][i], 17]]) { g.strokeStyle = c; g.lineWidth = l; g.beginPath(); g.ellipse(0, 0, w, h, i * 0.6 + t * 0.2, 0, 7); g.stroke(); } }); brilho(g, 0, 0, 170, 'rgba(210,90,255,.8)'); bola(g, 0, 0, 48, '#12071f'); bola(g, 0, 0, 36, dor > 0.2 ? '#fff' : '#c25cff'); bola(g, -10, -10, 13, '#fbe9ff'); g.restore();
}
const pedras = () => { if (!memo.has('pd')) { const r = sorteio(51); memo.set('pd', Array.from({ length: 24 }, () => { const n = 6, s = 16 + r() * 34; return { tri: facetas([{ p: Array.from({ length: n }, (_, i) => [cos(i / n * TAU) * s * (0.7 + r() * 0.5), sin(i / n * TAU) * s * (0.7 + r() * 0.5)]) }], ['#0d3b45', '#2f9b92', '#d9fff2']), a: r() * TAU, d: 190 + r() * 130, v: 0.8 + r() * 0.7, x: 40 + r() * 660 }; })); } return memo.get('pd'); };
function hexa(g, x, y, R, a, t) { if (a <= 0) return; g.save(); g.translate(x, y); g.scale(0.5, 1); g.globalAlpha = lim(a); brilho(g, 0, 0, R * 1.5, 'rgba(110,255,210,.45)'); const h = (X, Y, s) => { g.beginPath(); for (let i = 0; i < 6; i++) g.lineTo(X + cos(i * PI / 3) * s, Y + sin(i * PI / 3) * s); g.closePath(); }; g.lineWidth = 4; for (let q = -3; q <= 3; q++) for (let s = -3; s <= 3; s++) { const X = q * R * 0.36, Y = (s + q / 2) * R * 0.415; if (hypot(X, Y) > R) continue; h(X, Y, R * 0.225); g.fillStyle = `rgba(110,255,210,${0.1 + 0.16 * abs(sin(t * 6 + q + s * 2))})`; g.fill(); g.strokeStyle = 'rgba(200,255,238,.85)'; g.stroke(); } g.restore(); }
const PASSO = [2.6, 5.0]; // chegada ao planeta, arremesso
const galaxia = {
  s: 10.8, desenha(g, t, F, n) {
    if (t < PASSO[0]) { // batalha no espaço, câmera segue o caça
      const p = t / PASSO[0], q = curva.i(f01(t, 1.55, 2.6)); g.drawImage(cosmo(), -170 - p * 90, -120 - p * 60); planeta(g, mix(560, 375, q), mix(790, 560, q), mix(250, 1500, q)); nau(g, 130 + p * 130, 250 - q * 500, 0.92); nau(g, 640 - p * 60, 120 - q * 500, 0.42);
      const r = sorteio(61); g.save(); g.globalCompositeOperation = 'lighter'; for (let i = 0; i < 30; i++) { const z = (t - r() * 2) / 0.45, a = r() * 0.8 - 0.4 + (i % 2 ? PI : 0), x = r() * L, y = 100 + r() * 480; if (z < 0 || z > 1) continue; linha(g, i % 2 ? '#c25cff' : '#ffb35c', 5, [x + cos(a) * z * 700, y + sin(a) * z * 700], [x + cos(a) * (z * 700 + 60), y + sin(a) * (z * 700 + 60)]); } g.restore();
      for (const [q0, x, y] of [[0.5, 250, 300], [1.15, 610, 160], [1.5, 160, 480]]) { const d = t - q0; if (d > 0 && d < 0.6) { brilho(g, x, y, 170 * (1 - d / 0.6), 'rgba(255,190,110,.95)'); g.strokeStyle = `rgba(255,230,190,${1 - d / 0.6})`; g.lineWidth = 6 * (1 - d / 0.6); g.beginPath(); g.ellipse(x, y, d * 300, d * 110, 0.3, 0, 7); g.stroke(); } }
      const X = chave(t, [[0, -160], [1.0, 330], [1.7, 440], [2.6, 380, 'i']]), Y = chave(t, [[0, 820], [1.0, 560], [1.7, 500], [2.6, 560]]), z = chave(t, [[0, 2.7], [1.1, 1.5], [1.7, 1.25], [2.6, 0.12]]), rot = chave(t, [[0, -0.7], [1.1, -0.25], [1.7, 0.7], [2.6, 1.3]]); for (const [dx, dy, s] of [[230, -130, 0.45], [310, 40, 0.38]]) caca(g, X + dx * z * 0.7, Y + dy * z * 0.7, z * s, rot + 0.1, '#8a4fc2', '#c25cff'); caca(g, X, Y, z, rot + sin(t * 3) * 0.08, '#d9692b', '#7fffd0');
      if (q > 0.5) { const a = (q - 0.5) * 2, s = sorteio(floor(t * 24)); g.globalAlpha = a; g.fillStyle = '#eafff7'; for (let i = 0; i < 50; i++) { const k = s() * TAU, d = 200 + s() * 200; poli(g, [[375 + cos(k) * d, 540 + sin(k) * d], [375 + cos(k - 0.02) * 900, 540 + sin(k - 0.02) * 900], [375 + cos(k + 0.02) * 900, 540 + sin(k + 0.02) * 900]]); g.fill(); } g.globalAlpha = 1; veu(g, '#eafff7', (a - 0.4) * 1.8); } faixas(g, 1); return;
    }
    if (t < 6.3) {
      const u = t - PASSO[0], d = t - PASSO[1] - 0.28, forca = f01(u, 1.35, 2.3), tr = (d > 0 && d < 0.6 ? 20 * (1 - d / 0.6) : 0) + forca * (d < 0 ? 3 : 0), zoom = chave(u, [[0, 1.5], [0.5, 1.02], [1.3, 1.12], [2.3, 1.0], [2.5, 1.18], [3.6, 1.05]]);
      camera(g, chave(u, [[0, 260], [0.5, 390], [1.3, 340], [2.4, 390]]) + sin(t * 91) * tr, 560 + cos(t * 77) * tr, zoom, forca * -0.02, () => {
        g.drawImage(canion(), -225 - u * 8, -20); const acertos = [0.62, 0.86, 1.1]; colosso(g, 560, 480, t, d > -0.05 && d < 0.25 ? 1 : 0, d); if (d > 0.45) { const k = d - 0.45; brilho(g, 560, 480, 460 * exp(-k * 2), 'rgba(190,255,235,.95)'); g.strokeStyle = `rgba(200,255,240,${lim(1 - k * 1.6)})`; g.lineWidth = 16 * lim(1 - k); g.beginPath(); g.ellipse(560, 480, k * 900, k * 300, 0, 0, 7); g.stroke(); }
        const P = figura(g, NOVA, entre([[0, N.firme], [0.35, N.escudo], [1.25, N.escudo], [1.6, N.ergue], [2.3, N.ergue, 'i'], [2.45, N.lanca], [3.6, N.lanca]], u), 190, 735 - forca * 34 * (d < 0 ? 1 : max(0, 1 - d * 2)), 1.55, 0, t);
        acertos.forEach((q, i) => { const k = (u - q + 0.26) / 0.26; if (k > 0 && k < 1) { const a = [540, 480], b = [285, 625 + i * 26], X = mix(a[0], b[0], k), Y = mix(a[1], b[1], k); g.save(); g.globalCompositeOperation = 'lighter'; linha(g, '#c25cff', 20, [X, Y], [X + 60, Y - 36]); linha(g, '#fff', 8, [X, Y], [X + 60, Y - 36]); g.restore(); } impacto(g, 285, 625 + i * 26, u - q, 170, '#c9a0ff', i + 3); }); hexa(g, 290, 645, 135, f01(u, 0.3, 0.45) * (1 - f01(u, 1.3, 1.5)), t);
        if (u > 1.3) { const joga = curva.i(f01(t, PASSO[1] - 0.12, PASSO[1] + 0.3)); if (forca > 0 && joga < 1) { for (const m of [P.mao, P.mao2]) brilho(g, ...m, 90, 'rgba(110,255,210,.8)'); g.strokeStyle = 'rgba(127,255,208,.5)'; g.lineWidth = 4; for (let i = 0; i < 3; i++) { g.beginPath(); g.ellipse(190, 690, 130 + ((t * 0.9 + i / 3) % 1) * 250, 36 + ((t * 0.9 + i / 3) % 1) * 70, 0, 0, 7); g.globalAlpha = forca * (1 - (t * 0.9 + i / 3) % 1); g.stroke(); } g.globalAlpha = 1; }
          if (d < 0.55) pedras().forEach((o, i) => { const s = curva.io(f01(u, 1.35 + i * 0.012, 2.1 + i * 0.012)), a = o.a + t * o.v * 2, X0 = mix(o.x, 210 + cos(a) * o.d, s), Y0 = mix(850, 590 + sin(a) * o.d * 0.5 - 60, s), k = curva.i(f01(t, PASSO[1] - 0.12 + i * 0.008, PASSO[1] + 0.22 + i * 0.008)), X = mix(X0, 560, k), Y = mix(Y0, 480, k); if (k > 0 && k < 1) { g.save(); g.globalCompositeOperation = 'lighter'; linha(g, 'rgba(110,255,210,.6)', 9, [X, Y], [X - 130 * k, Y + 60 * k]); g.restore(); } g.save(); g.translate(X, Y); g.rotate(t * o.v * 3 * s); cristal(g, o.tri, 0, 0, max(0.02, k >= 1 ? 1 - f01(d, 0.1, 0.5) : 1), 0, 0); g.restore(); }); }
      }); veu(g, '#eafff7', 1 - u * 3.2); veu(g, '#eafff7', f01(t, 6.05, 6.3)); faixas(g, 1); return;
    }
    // A carta se monta com os fragmentos em órbita
    const e = t - 6.3; g.drawImage(cosmo(), -120 - e * 8, -100); planeta(g, 620, 900, 330); const alt = 800, larg = alt * CW / CH, cx = 375, cy = 495, C = 6, R = 8, monta = i => curva.io(f01(e, 0.15 + ((i * 7) % 48) * 0.02, 1.05 + ((i * 7) % 48) * 0.02)), pronto = e > 2.05;
    const orb = frente => { const r = sorteio(71); for (let i = 0; i < 34; i++) { const a = r() * TAU + e * (0.35 + r() * 0.3), d = 400 + r() * 110, z = sin(a), s = (7 + r() * 22) * (1 + z * 0.4), giro = r() * 6; if ((z > 0) !== frente) continue; g.save(); g.translate(cx + cos(a) * d, cy + z * d * 0.3 + cos(a) * 70); g.rotate(e * 1.3 + giro); g.fillStyle = z > 0 ? '#2f9b92' : '#12434c'; poli(g, [[-s, 0], [-s * 0.2, -s * 0.8], [s, -s * 0.2], [s * 0.4, s * 0.8]]); g.fill(); g.fillStyle = z > 0 ? '#c8fff0' : '#2a7a78'; poli(g, [[-s, 0], [-s * 0.2, -s * 0.8], [s * 0.1, 0]]); g.fill(); g.restore(); } };
    orb(false); brilho(g, cx, cy, 560, `rgba(90,255,210,${0.3 + 0.12 * sin(e * 3)})`);
    if (pronto) girar(g, comBrilho(F.frente, n, ((e - 2.05) * 0.42) % 1.3, 1), cx, cy + sin(e * 1.3) * 7, alt * (1 + 0.04 * exp(-(e - 2.05) * 6)), sin((e - 2.05) * 1.25) * 0.3);
    else for (let i = 0; i < 48; i++) { const c = i % C, l = floor(i / C), r = sorteio(i + 80), a = r() * TAU + e * 2.4, d = 330 + r() * 260, k = monta(i), w = larg / C, h = alt / R, X = cx - larg / 2 + (c + 0.5) * w, Y = cy - alt / 2 + (l + 0.5) * h, im = F.frente; g.save(); g.translate(mix(cx + cos(a) * d, X, k), mix(cy + sin(a) * d * 0.8, Y, k)); g.rotate((1 - k) * (r() - 0.5) * 9); g.scale(mix(cos(e * 6 + i) * 0.7, 1, k), mix(0.7, 1, k)); g.globalAlpha = lim(e * 5); g.drawImage(im, c * im.width / C, l * im.height / R, im.width / C, im.height / R, -w / 2 - 0.4, -h / 2 - 0.4, w + 0.8, h + 0.8); const b = f01(e, 1.0 + ((i * 7) % 48) * 0.02, 1.25 + ((i * 7) % 48) * 0.02); g.globalAlpha = k >= 1 ? (1 - b) * 0.9 : 0.35 * (1 - k); g.fillStyle = '#c8fff0'; g.fillRect(-w / 2, -h / 2, w, h); g.restore(); }
    orb(true); if (pronto) { const k = e - 2.05; g.strokeStyle = `rgba(200,255,240,${lim(1 - k * 1.3)})`; g.lineWidth = 12 * lim(1 - k); g.beginPath(); g.ellipse(cx, cy, 330 + k * 620, 110 + k * 220, 0.18, 0, 7); g.stroke(); } faixas(g, 1 - f01(e, 0, 0.6)); veu(g, '#eafff7', 1 - e * 3.5);
  },
  arte(g) { camera(g, 380, 560, 1.05, 0, () => { g.drawImage(canion(), -225, -20); colosso(g, 575, 430, 1.1, 0, -1); pedras().slice(0, 15).forEach((o, i) => { g.save(); g.translate(230 + cos(o.a) * o.d, 560 + sin(o.a) * o.d * 0.6); g.rotate(o.a); cristal(g, o.tri, 0, 0, 0.9, 0, 0); g.restore(); }); const P = figura(g, NOVA, N.ergue, 235, 660, 1.75, 0, 1); for (const m of [P.mao, P.mao2]) brilho(g, ...m, 90, 'rgba(110,255,210,.8)'); }); },
};
function faixas(g, k) { if (k <= 0) return; g.fillStyle = '#000'; g.fillRect(-5, -5, 760, 95 * k + 5); g.fillRect(-5, A - 95 * k, 760, 95 * k + 5); }

export const ESPECIAIS = { ilha, teto, galaxia };
export function arteEspecial(nome) { const c = tela(1100, 1100), g = c.getContext('2d'); g.scale(1100 / L, 1100 / L); g.translate(0, -190); ESPECIAIS[nome].arte(g); return c; }
export function filmeEspecial(g, W, H, F, c, nome, t) { g.save(); g.imageSmoothingQuality = 'high'; g.scale(W / L, H / A); g.beginPath(); g.rect(0, 0, L, A); g.clip(); g.globalAlpha = 1; ESPECIAIS[nome].desenha(g, t, F, NIVEIS[c.nivel]); g.restore(); }
/** Paisagens de teste, no lugar da arte oficial que vem da conta. */
export function paisagem(nome) {
  const c = tela(1100, 1100), g = c.getContext('2d'); g.scale(1100 / L, 1100 / L); g.translate(0, -190);
  if (nome === 'ilha') { camera(g, 400, 590, 1.12, 0, () => posto(g, 1, 0)); folhas(g, 0.85, 1); }
  else if (nome === 'teto') camera(g, 400, 520, 1.1, 0, () => cidade(g, 700, 1));
  else { g.drawImage(cosmo(), -150, -60); planeta(g, 520, 760, 260); nau(g, 250, 330, 0.8); caca(g, 300, 600, 1.7, -0.35, '#d9692b', '#7fffd0'); }
  return c;
}
