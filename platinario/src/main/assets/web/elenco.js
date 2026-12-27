// Uma ação para cada tipo de jogo, sobre a arte do próprio jogo. Todas dão o golpe final em t = 2,66 s.
import { L, A, CHAO, RAD, lim, curva, poli, chave, facetas, cristal, brilho, impacto, corrida, boneco, porTom, hsl, cristais, cenario, chao, tempoPadrao, treme, FIM, P, batalha, espaco, asfalto } from './acao.js';
import { sorteio } from './cenas.js';
const camera = (...k) => [[0, [375, 500, 1]], ...k, FIM];
const ate = (a, b, p) => [a[0] + (b[0] - a[0]) * p, a[1] + (b[1] - a[1]) * p];
const feixe = (g, a, b, cores, alfa = 1) => { g.save(); g.globalCompositeOperation = 'lighter'; g.globalAlpha = lim(alfa); g.lineCap = 'round'; for (const [c, w] of cores) { g.strokeStyle = c; g.lineWidth = w; g.beginPath(); g.moveTo(...a); g.lineTo(...b); g.stroke(); } g.restore(); };
const bola = (g, x, y, r, c) => { g.fillStyle = c; g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); };
const poeira = (g, x, y, dt, seed, cor = '#fff') => { if (dt < 0 || dt > 0.6) return; const r = sorteio(seed), p = dt / 0.6; g.save(); g.fillStyle = cor; for (let i = 0; i < 16; i++) { const a = -r() * Math.PI, v = 40 + r() * 170; g.globalAlpha = 0.6 * (1 - p); g.beginPath(); g.arc(x + Math.cos(a) * v * curva.o(p), y + Math.sin(a) * v * 0.5 * curva.o(p), (4 + r() * 13) * (0.5 + p), 0, 7); g.fill(); } g.restore(); };
/** Pedaços do inimigo depois do golpe, com o clarão. */
function explode(g, tri, x, y, esc, d, cor, seed = 60) { if (d > 1.4) return; cristal(g, tri, x, y, esc, d, seed); g.save(); g.globalAlpha = Math.exp(-d * 5); brilho(g, x, y - 60, 560, cor); g.restore(); }
const tomDe = amb => amb?.matiz ?? 200;

/* Tiro */
const S = {
  mira: { tr: 6, aS: 60, aE: 28, bS: 74, bE: 22, lH: 32, lK: 34, rH: -28, rK: 22, sw: 90 },
  desliza: { tr: -34, aS: 62, aE: 24, bS: 74, bE: 20, lH: 86, lK: 8, rH: 60, rK: 116, sw: 84 },
  joelho: { tr: 8, aS: 70, aE: 32, bS: 84, bE: 22, lH: 88, lK: 92, rH: 2, rK: 88, sw: 101 },
  salto: { tr: -14, aS: 58, aE: 22, bS: 70, bE: 20, lH: 68, lK: 96, rH: 6, rK: 72, sw: 82 },
  coice: { tr: -16, aS: 76, aE: 30, bS: 88, bE: 24, lH: 62, lK: 84, rH: -8, rK: 58, sw: 98 },
};
const soldado = boneco({
  pose: t => t < 0.55 ? { ...corrida(t * 17, 80), aS: 44, aE: 46, bS: 62, bE: 30 } : chave(t, [[0.55, S.mira], [0.78, S.desliza], [1.05, S.desliza], [1.22, S.joelho], [1.95, S.joelho, 'o'], [2.2, S.salto], [2.56, S.salto, 'q'], [2.64, S.coice], [3.2, S.mira]]),
  x: t => chave(t, [[0, -110, 'l'], [0.55, 150], [0.78, 215, 'o'], [1.05, 285], [1.95, 285], [2.4, 235], [2.6, 238, 'q'], [3, 205]]),
  h: t => t < 0.55 ? Math.abs(Math.cos(t * 17)) * 12 : chave(t, [[1.95, 0, 'q'], [2.3, 190], [2.62, 175, 'i'], [3.05, 0]]), esc: () => 1.5,
  roupa: { bracoT: '#23302f', pernaT: '#1c2526', pe2: '#0f1516', perna: '#34464a', pe: '#151d1f', joelho: '#8ea0a0', tronco: '#3c5254', placa: '#8fa6a4', cinto: '#e08a3c', saia: null, gola: null, braco: '#4c6669', ombro: '#b8c8c4', mao: '#1a2223', rim: '#fff0d0' }, capa: null,
  cabeca(g, k, rim) { g.fillStyle = k('#4c6669'); g.beginPath(); g.arc(0, -1, 17, 0, 7); g.fill(); if (!rim) { g.fillStyle = '#8fa6a4'; g.beginPath(); g.arc(0, -1, 17, 3.2, 5.2); g.fill(); g.fillStyle = '#ffb14d'; g.beginPath(); g.roundRect(2, -8, 16, 10, 4); g.fill(); g.fillStyle = '#fff3cf'; g.fillRect(9, -6, 7, 3); } },
  arma(g, k, rim) { g.fillStyle = k('#20292c'); poli(g, [[-20, -4], [-34, 10], [-34, -6], [-10, -11], [52, -11], [52, 3], [26, 4], [20, 20], [10, 20], [10, 4]]); g.fill(); g.fillRect(50, -7, 34, 6); if (!rim) { g.fillStyle = '#e08a3c'; g.fillRect(0, -9, 26, 4); g.fillStyle = '#9fb2b1'; g.fillRect(18, -17, 20, 5); } },
});
const cano = t => { const j = soldado.juntas(t), n = Math.hypot(j.ponta[0] - j.base[0], j.ponta[1] - j.base[1]); return ate(j.base, j.ponta, 88 * j.S / n); };
const pecasRobo = [{ p: [[-60, 60], [-95, 150], [-60, 165], [-20, 70]] }, { p: [[20, 70], [60, 165], [95, 150], [70, 55]] }, { p: [[-100, -40], [-210, -95], [-190, 10], [-95, 25]] }, { p: [[100, -40], [205, -100], [190, 10], [95, 25]] }, { p: [[-110, -20], [-70, -105], [40, -120], [115, -50], [105, 45], [30, 95], [-65, 80]] }, { p: [[-215, -60], [-300, -45], [-300, -20], [-200, -10]] }, { p: [[-60, -95], [-30, -160], [30, -165], [45, -110]] }];
const roboXY = t => [570 + Math.sin(t * 2.3) * 12, 470 + Math.sin(t * 3.1) * 16];
const rajada = [0.48, 0.58, 1.3, 1.39, 1.48, 1.57, 1.66, 1.75, 1.84];
const tiro = {
  impacto: 2.66, camera: camera([0.7, [375, 520, 1.05]], [1.3, [385, 580, 1.25]], [1.85, [385, 580, 1.25]], [2.35, [385, 520, 1.12]], [2.55, [385, 520, 1.12]]), tempo: tempoPadrao, tremor: treme([[0.85, 9], [1.3, 4], [1.48, 5], [1.66, 6], [1.84, 7], [2.66, 28]]),
  mundo(g, t, amb) {
    cenario(g, amb); const h = tomDe(amb), tri = porTom('robo', h, () => facetas(pecasRobo, [hsl(h, 0.3, 0.14), hsl(h, 0.22, 0.42), hsl(h, 0.4, 0.84)])), [x, y] = roboXY(t), d = t - 2.67, dor = rajada.reduce((s, q) => Math.max(s, t > q ? 1 - (t - q) / 0.09 : 0), 0);
    if (d > 0) explode(g, tri, x, y, 1, d, 'rgba(255,190,110,.95)');
    else { cristal(g, tri, x + dor * 9, y, 1, 0, 0); brilho(g, x - 25, y - 20, 95, 'rgba(255,60,50,.95)'); bola(g, x - 25, y - 20, 24, '#2a0508'); bola(g, x - 27, y - 21, 15, dor > 0.3 ? '#fff' : '#ff4a3d'); bola(g, x - 32, y - 26, 5, '#fff');
      for (const m of [-78, 78]) brilho(g, x + m, y + 165, 60, 'rgba(120,200,255,.7)'); }
    chao(g, amb);
    if (t > 0.62 && t < 0.82) brilho(g, x - 25, y - 20, 170 * (t - 0.62) / 0.2, 'rgba(255,80,60,.9)');
    if (t > 0.82 && t < 1.04) feixe(g, [x - 25, y - 20], [170 - (t - 0.82) * 260, 800], [['#ff2d2d', 34], ['#ffb09a', 16], ['#fff', 7]], 1.4 - (t - 0.82) / 0.2);
    poeira(g, 150, 800, t - 0.86, 4, '#ffd9b8');
  },
  ator(g, t) {
    soldado.desenha(g, t); poeira(g, 260, 800, t - 0.8, 7);
    rajada.forEach((q, i) => { const d = t - q; if (d >= 0 && d < 0.05) { const [x, y] = cano(q); brilho(g, x, y, 80, 'rgba(255,200,110,.95)'); g.fillStyle = '#fff7d8'; poli(g, [[x - 6, y - 9], [x + 52, y - 4], [x + 22, y + 2], [x + 44, y + 14], [x - 6, y + 9]]); g.fill(); } if (d >= 0 && d < 0.09) { const a = cano(q), b = roboXY(q); feixe(g, ate(a, b, lim(d / 0.07 - 0.35)), ate(a, b, lim(d / 0.07)), [['#ff9a3d', 11], ['#fff', 4]]); } impacto(g, roboXY(q)[0] - 60 + i % 3 * 25, roboXY(q)[1] - 20 + i % 4 * 18, d - 0.06, 75, '#ffc27a', i + 2); });
    const c = lim((t - 2.2) / 0.36), [x, y] = cano(t); if (c && t < 2.58) brilho(g, x, y, 30 + 110 * c, 'rgba(255,190,90,.95)');
    if (t >= 2.58 && t < 2.95) { const a = cano(2.6), b = roboXY(2.66); feixe(g, a, ate(a, b, lim((t - 2.58) / 0.07)), [['#ff6a1f', 66], ['#ffd27a', 38], ['#fff', 18]], 1 - lim((t - 2.68) / 0.27)); }
  }, frente() {},
};

/* Luta */
const F = {
  guarda: { tr: 9, aS: 48, aE: 104, bS: 28, bE: 112, lH: 26, lK: 30, rH: -28, rK: 26, sw: 0 },
  esquiva: { tr: 44, aS: 40, aE: 112, bS: 30, bE: 112, lH: 66, lK: 88, rH: -20, rK: 62, sw: 0 },
  jab: { tr: 18, aS: 86, aE: 4, bS: 20, bE: 122, lH: 44, lK: 32, rH: -40, rK: 10, sw: 0 },
  cruzado: { tr: 26, aS: 26, aE: 116, bS: 90, bE: 3, lH: 48, lK: 36, rH: -44, rK: 10, sw: 0 },
  chute: { tr: -36, aS: 14, aE: 92, bS: -44, bE: 62, lH: 108, lK: 4, rH: -6, rK: 8, sw: 0 },
  carga: { tr: 12, aS: -48, aE: 74, bS: -60, bE: 80, lH: 48, lK: 54, rH: -42, rK: 38, sw: 0 },
  palma: { tr: 26, aS: 84, aE: 4, bS: 78, bE: 8, lH: 58, lK: 48, rH: -52, rK: 12, sw: 0 },
  leva: { tr: -24, aS: 20, aE: 60, bS: -30, bE: 40, lH: 26, lK: 20, rH: -12, rK: 34, sw: 0 },
};
const lutaRoupa = (a, b, c, pele) => ({ bracoT: pele[1], pernaT: b, pe2: pele[1], perna: a, pe: pele[0], joelho: a, tronco: a, placa: c, cinto: '#1a1420', saia: b, gola: null, braco: pele[0], ombro: c, mao: '#f4efe4', rim: '#fff0d8' });
const lutador = boneco({
  pose: t => t < 0.5 ? { ...corrida(t * 17), aS: 40, aE: 95 } : chave(t, [[0.5, F.guarda], [0.68, F.esquiva], [0.85, F.esquiva, 'i'], [0.98, F.jab], [1.06, F.jab], [1.18, F.cruzado], [1.28, F.cruzado], [1.4, F.guarda, 'i'], [1.55, F.chute], [1.68, F.chute], [1.92, F.carga], [2.54, F.carga, 'i'], [2.64, F.palma], [3.2, F.palma], [3.7, F.guarda]]),
  x: t => chave(t, [[0, -110, 'l'], [0.5, 235], [0.68, 262], [0.98, 312], [1.18, 335], [1.55, 345], [1.9, 285], [2.54, 270, 'i'], [2.64, 335]]), h: t => t < 0.5 ? Math.abs(Math.cos(t * 17)) * 12 : 0, esc: () => 1.62,
  roupa: lutaRoupa('#1f7a78', '#134f55', '#f28a2e', ['#8a5636', '#5f3822']), capa: null, arma: null,
  cabeca(g, k, rim) { g.fillStyle = k('#8a5636'); g.beginPath(); g.arc(1, 0, 15, 0, 7); g.fill(); g.fillStyle = k('#ffd23e'); poli(g, [[-15, 4], [-26, -8], [-17, -12], [-20, -27], [-7, -23], [-3, -36], [6, -24], [16, -28], [13, -12], [0, -14], [-10, -6]]); g.fill(); if (!rim) { g.fillStyle = '#1c1422'; g.fillRect(8, -3, 5, 4); g.fillStyle = '#f28a2e'; g.fillRect(4, 1, 7, 2.5); } },
});
const rival = boneco({
  pose: t => chave(t, [[0, F.guarda], [0.6, F.guarda, 'i'], [0.74, F.jab], [0.86, F.guarda, 'l'], [1.0, F.leva], [1.12, F.guarda, 'l'], [1.21, F.leva], [1.4, F.guarda, 'l'], [1.58, F.leva], [1.9, F.guarda], [2.5, F.esquiva], [2.68, F.leva]]),
  x: () => 0, h: t => chave(t, [[1.55, 0, 'o'], [1.7, 46, 'i'], [1.86, 0]]), esc: () => 1.72, capa: null, arma: null, roupa: lutaRoupa('#2b2438', '#1b1626', '#6d5a8c', ['#8d97a8', '#5c6474']),
  cabeca(g, k, rim) { g.fillStyle = k('#8d97a8'); g.beginPath(); g.arc(1, 0, 15, 0, 7); g.fill(); g.fillStyle = k('#2b2438'); poli(g, [[-15, 12], [-18, -8], [-8, -20], [10, -19], [17, -6], [2, -6], [-2, 14]]); g.fill(); poli(g, [[-10, -16], [-26, -36], [-2, -22]]); g.fill(); poli(g, [[4, -19], [6, -40], [15, -17]]); g.fill(); if (!rim) { g.fillStyle = '#ff5147'; poli(g, [[5, -3], [15, -5], [13, 1]]); g.fill(); } },
});
const luta = {
  impacto: 2.66, camera: camera([0.5, [400, 540, 1.1]], [1.0, [410, 610, 1.4]], [1.7, [420, 610, 1.4]], [2.2, [360, 580, 1.2]], [2.5, [360, 580, 1.3]]), tempo: t => chave(t, [[0, 0, 'l'], [1.0, 1.0, 'l'], [1.05, 1.01, 'l'], [1.24, 1.2, 'l'], [1.3, 1.21, 'l'], [1.66, 1.57, 'l'], [1.76, 1.58, 'l'], [2.72, 2.54, 'l'], [2.85, 2.66, 'l'], [3.03, 2.67, 'l'], [9, 8.64]]), tremor: treme([[1.0, 8], [1.2, 9], [1.57, 13], [2.67, 30]]),
  rivalX: t => chave(t, [[0, 640], [0.5, 520], [0.74, 470], [0.98, 480], [1.06, 498], [1.2, 520], [1.55, 528, 'o'], [1.9, 590], [2.5, 575]]),
  mundo(g, t, amb) {
    cenario(g, amb); chao(g, amb); const c = lim((t - 1.9) / 0.6);
    if (t > 1.9 && t < 2.7) { const r = sorteio(6); g.save(); g.globalCompositeOperation = 'lighter'; g.strokeStyle = 'rgba(255,190,90,.75)'; for (let i = 0; i < 34; i++) { const a = r() * 6.283, p = (t * 1.7 + r()) % 1, d = 330 * (1 - p) + 30; g.globalAlpha = p * c; g.lineWidth = 5; g.beginPath(); g.moveTo(240 + Math.cos(a) * d, 660 + Math.sin(a) * d); g.lineTo(240 + Math.cos(a) * (d + 38), 660 + Math.sin(a) * (d + 38)); g.stroke(); } g.restore(); }
    const d = t - 2.67, voa = Math.max(0, d); if (d < 1.1) { g.save(); g.translate(this.rivalX(t) + voa * 1150, -voa * 420 + voa * voa * 300); if (d > 0) { g.translate(0, 680); g.rotate(voa * 9); g.translate(0, -680); } g.scale(-1, 1); rival.desenha(g, Math.min(t, 2.7)); g.restore(); }
  },
  ator(g, t) {
    lutador.desenha(g, t); poeira(g, 300, 800, t - 0.95, 3); poeira(g, 330, 800, t - 1.5, 5); poeira(g, 280, 800, t - 2.6, 9);
    const j = lutador.juntas(t), c = lim((t - 1.92) / 0.6), m = t < 2.56 ? [j.mt[0] - 10, j.mt[1]] : [j.mf[0] + 30, j.mf[1]];
    if (t > 1.92 && t < 2.68) { brilho(g, ...m, 60 + 170 * c, 'rgba(255,170,50,.95)'); bola(g, ...m, (16 + 26 * c) * (1 + 0.1 * Math.sin(t * 60)), '#fffbe6'); }
    if (t >= 2.62 && t < 3) feixe(g, m, [m[0] + 900 * lim((t - 2.62) / 0.06), m[1] - 12], [['#e8590c', 150], ['#ffc94a', 96], ['#fff', 50]], 1 - lim((t - 2.7) / 0.25));
    impacto(g, 445, 590, t - 1.0, 120, '#ffd27a', 2); impacto(g, 465, 580, t - 1.2, 150, '#ffd27a', 4); impacto(g, 480, 560, t - 1.57, 210, '#ffd27a', 7); impacto(g, 560, 600, t - 2.66, 300, '#ffd98a', 9);
  }, heroi(g, t) { lutador.desenha(g, t); }, frente() {},
};

/* Futebol */
const G = {
  arma: { tr: -16, aS: -50, aE: 40, bS: 70, bE: 40, lH: 22, lK: 16, rH: -72, rK: 88, sw: 0 },
  chuta: { tr: -26, aS: 74, aE: 24, bS: -70, bE: 24, lH: -8, lK: 8, rH: 104, rK: 4, sw: 0 },
  festa: { tr: -8, aS: 156, aE: 12, bS: 148, bE: 14, lH: 20, lK: 10, rH: -20, rK: 10, sw: 0 },
  voo: { tr: 60, aS: 172, aE: 4, bS: 164, bE: 4, lH: -18, lK: 14, rH: -34, rK: 22, sw: 0 },
};
const camisa = (a, b, c) => ({ bracoT: '#7d4f36', pernaT: '#7d4f36', pe2: '#15151c', perna: '#b67a52', pe: '#f4f4f4', joelho: '#b67a52', tronco: a, placa: b, cinto: c, saia: c, gola: null, braco: '#b67a52', ombro: a, mao: '#b67a52', rim: '#fffbe8' });
const cabelo = (g, k, rim) => { g.fillStyle = k('#b67a52'); g.beginPath(); g.arc(1, 0, 15, 0, 7); g.fill(); g.fillStyle = k('#1d1412'); poli(g, [[-15, 5], [-18, -10], [-8, -20], [8, -21], [17, -11], [6, -8], [-7, -7], [-9, 5]]); g.fill(); if (!rim) { g.fillStyle = '#1d1412'; g.fillRect(8, -3, 5, 4); } };
const craque = boneco({
  pose: t => t < 1.86 ? { ...corrida(t * 14), tr: 20 } : chave(t, [[1.86, { ...corrida(1.86 * 14), tr: 20 }], [2.14, G.arma, 'i'], [2.36, G.chuta], [2.75, G.chuta], [3.1, G.festa]]),
  x: t => chave(t, [[0, -110, 'l'], [0.9, 120, 'l'], [1.86, 235, 'o'], [2.3, 285], [2.8, 300]]), h: t => t > 0.98 && t < 1.42 ? Math.sin((t - 0.98) / 0.44 * Math.PI) * 105 : t < 1.86 ? Math.abs(Math.cos(t * 14)) * 10 : 0, esc: () => 1.55,
  roupa: camisa('#f5c518', '#ffe66b', '#1f58c7'), capa: null, arma: null, cabeca: cabelo,
});
const marcador = boneco({ pose: () => ({ tr: -46, aS: -40, aE: 20, bS: -60, bE: 20, lH: 92, lK: 4, rH: 66, rK: 104, sw: 0 }), x: () => 0, h: () => 0, esc: () => 1.5, roupa: camisa('#c22a35', '#f06068', '#f2f2f2'), capa: null, arma: null, cabeca: cabelo });
const goleiro = boneco({ pose: t => chave(t, [[2.3, F.guarda, 'o'], [2.62, G.voo]]), x: () => 0, h: t => chave(t, [[2.36, 0, 'o'], [2.7, 120, 'i'], [3.05, 10]]), esc: () => 1.35, roupa: camisa('#25b38a', '#83e8c6', '#12241f'), capa: null, arma: null, cabeca: cabelo });
const GOL = [628, 545];
const bolaXY = t => { if (t < 2.36) { const x = craque.x(t) + 62 + Math.sin(t * 14) * 12; return [x, 784 - (t > 0.98 && t < 1.42 ? Math.sin((t - 0.98) / 0.44 * Math.PI) * 190 : Math.abs(Math.sin(t * 14)) * 7)]; } const p = (t - 2.36) / 0.3; return p < 1 ? [355 + (GOL[0] - 355) * p, 780 + (GOL[1] - 780) * p - Math.sin(p * Math.PI) * 34] : [GOL[0] + 26 * Math.exp(-(p - 1) * 2), Math.min(782, GOL[1] + Math.max(0, p - 1.4) ** 2 * 70)]; };
const futebol = {
  impacto: 2.66, camera: camera([0.8, [340, 560, 1.15]], [1.4, [340, 580, 1.2]], [2.1, [350, 590, 1.3]], [2.36, [370, 580, 1.25]]), tempo: t => chave(t, [[0, 0, 'l'], [2.3, 2.3, 'l'], [2.55, 2.37, 'l'], [2.9, 2.66, 'l'], [3.05, 2.67, 'l'], [9, 8.62]]), tremor: treme([[2.36, 9], [2.66, 24]]),
  mundo(g, t, amb) {
    cenario(g, amb, null, 0.25); g.save(); g.globalCompositeOperation = 'lighter'; for (const x of [70, 250, 500, 690]) { brilho(g, x, 250, 150, 'rgba(255,250,220,.5)'); } g.restore();
    const r = sorteio(3); for (let i = 0; i < 260; i++) { const x = r() * L, y = 600 + r() * 120, f = Math.max(0, Math.sin(t * 9 + r() * 6)) * (t > 2.66 ? 16 : 4); g.fillStyle = hsl(tomDe(amb) + r() * 60, 0.35, 0.12 + r() * 0.3); g.beginPath(); g.arc(x, y - f, 8, 0, 7); g.fill(); if (r() > 0.985 && Math.sin(t * 20 + i) > 0.6) brilho(g, x, y - f, 34, 'rgba(255,255,255,.9)'); }
    for (let i = 0; i < 7; i++) { g.fillStyle = i % 2 ? '#2f8a3e' : '#389c49'; poli(g, [[-300 + i * 200, A], [-100 + i * 200, A], [140 + i * 86, 722], [54 + i * 86, 722]]); g.fill(); } g.fillStyle = 'rgba(255,255,255,.8)'; g.fillRect(0, 720, L, 4);
    // Gol e rede
    const b = t > 2.66 ? 62 * Math.exp(-(t - 2.66) * 2.2) * (0.7 + 0.3 * Math.cos((t - 2.66) * 16)) : 0; g.strokeStyle = 'rgba(255,255,255,.55)'; g.lineWidth = 2;
    for (let i = 0; i <= 9; i++) { g.beginPath(); for (let k = 0; k <= 8; k++) { const x = 505 + i * 26, y = 455 + k * 36, d = Math.exp(-((x - GOL[0]) ** 2 + (y - GOL[1]) ** 2) / 6500) * b; g.lineTo(x + d * 0.7 + 20, y - d * 0.5); } g.stroke(); }
    for (let k = 0; k <= 8; k++) { g.beginPath(); for (let i = 0; i <= 9; i++) { const x = 505 + i * 26, y = 455 + k * 36, d = Math.exp(-((x - GOL[0]) ** 2 + (y - GOL[1]) ** 2) / 6500) * b; g.lineTo(x + d * 0.7 + 20, y - d * 0.5); } g.stroke(); }
    g.strokeStyle = '#fff'; g.lineWidth = 13; g.lineJoin = 'round'; g.beginPath(); g.moveTo(500, 755); g.lineTo(500, 440); g.lineTo(765, 440); g.lineTo(765, 755); g.stroke();
    g.save(); g.translate(chave(t, [[2.36, 575], [2.7, 560]]), -40); g.scale(-1, 1); goleiro.desenha(g, t); g.restore();
    if (t > 0.6 && t < 1.9) { g.save(); g.translate(chave(t, [[0.6, 820, 'l'], [1.9, -260]]), 0); g.scale(-1, 1); marcador.desenha(g, t); g.restore(); poeira(g, 300, 800, t - 1.05, 4, '#9ed08a'); }
  },
  ator(g, t) {
    const [x, y] = bolaXY(t); if (t > 2.36 && t < 2.75) for (let i = 14; i > 0; i--) { const q = t - i * 0.011; if (q < 2.36) continue; const [a, b] = bolaXY(q); brilho(g, a, b, 62 * (1 - i / 16), i > 6 ? 'rgba(255,90,30,.5)' : 'rgba(255,200,90,.6)'); }
    craque.desenha(g, t); g.save(); g.translate(x, y); g.rotate(t * 11); bola(g, 0, 0, 19, '#fff'); g.fillStyle = '#1b1b24'; for (let i = 0; i < 5; i++) { const a = i * 1.2566; bola(g, Math.cos(a) * 13, Math.sin(a) * 13, 4.6, '#1b1b24'); } bola(g, 0, 0, 5.5, '#1b1b24'); g.restore();
    impacto(g, 350, 775, t - 2.36, 130, '#ffe08a', 3); impacto(g, ...GOL, t - 2.66, 300, '#ffe08a', 6);
    if (t > 2.7) { const r = sorteio(44), d = t - 2.7; for (let i = 0; i < 70; i++) { const X = r() * L, Y = -120 - r() * 700 + d * (330 + r() * 160); if (Y > 800) continue; g.save(); g.translate(X + Math.sin(d * 3 + i) * 18, Y); g.rotate(d * 5 + i); g.fillStyle = ['#ffd84a', '#fff', '#3d83ff', '#37d07a'][i % 4]; g.fillRect(-7, -3, 14, 7); g.restore(); } }
  }, heroi(g, t) { craque.desenha(g, t); }, frente() {},
};

/* Terror */
const H = {
  anda: f => ({ tr: 10, aS: 66 + Math.sin(f) * 3, aE: 20, bS: -14, bE: 30, lH: 26 * Math.sin(f), lK: 18 + 16 * Math.cos(f), rH: -26 * Math.sin(f), rK: 18 - 16 * Math.cos(f), sw: 92 }),
  susto: { tr: -24, aS: 84, aE: 16, bS: 60, bE: 70, lH: 34, lK: 20, rH: -34, rK: 34, sw: 108 },
  recua: { tr: -14, aS: 70, aE: 26, bS: 40, bE: 90, lH: 20, lK: 12, rH: -40, rK: 26, sw: 104 },
  firme: { tr: 14, aS: 92, aE: 6, bS: 86, bE: 10, lH: 46, lK: 40, rH: -40, rK: 14, sw: 104 },
};
const vitima = boneco({
  pose: t => t < 0.95 ? H.anda(t * 7) : chave(t, [[0.95, H.anda(6.65)], [1.3, H.recua, 'o'], [1.4, H.susto], [1.75, H.susto], [2.1, H.recua], [2.35, H.firme]]),
  x: t => chave(t, [[0, 60, 'l'], [0.95, 235], [1.3, 240, 'o'], [1.75, 165], [2.35, 200]]), h: () => 0, esc: () => 1.5,
  roupa: { bracoT: '#2b2f36', pernaT: '#1d2027', pe2: '#0d0e12', perna: '#2c313b', pe: '#14161b', joelho: '#2c313b', tronco: '#6b3a32', placa: '#8c5145', cinto: '#2a1c1a', saia: '#5a3029', gola: '#3d2420', braco: '#7a4439', ombro: '#8c5145', mao: '#c99a7a', rim: '#ffeec2' }, capa: null,
  cabeca(g, k, rim) { g.fillStyle = k('#c99a7a'); g.beginPath(); g.arc(1, 0, 14, 0, 7); g.fill(); g.fillStyle = k('#2a1a16'); poli(g, [[-14, 13], [-18, -8], [-9, -19], [7, -20], [16, -10], [5, -7], [-6, -5], [-7, 13]]); g.fill(); if (!rim) { bola(g, 10, -1, 2.6, '#1a1010'); } },
  arma(g, k) { g.fillStyle = k('#20242b'); g.fillRect(4, -5, 30, 10); poli(g, [[34, -6], [46, -11], [46, 11], [34, 6]]); g.fill(); g.fillStyle = k('#fff6cf'); g.fillRect(45, -10, 4, 20); },
});
const pecasMonstro = [{ p: [[-40, 0], [-62, -150], [-10, -170], [0, 0]] }, { p: [[40, 0], [30, -160], [85, -150], [80, 0]] }, { p: [[-75, -150], [-105, -330], [-20, -420], [95, -390], [120, -260], [90, -140]] }, { p: [[-60, -330], [-130, -395], [-150, -470], [-95, -520], [-20, -500], [0, -410]] }, { p: [[-95, -330], [-190, -260], [-235, -150], [-215, -140], [-160, -220], [-85, -270]] }, { p: [[-235, -150], [-290, -95], [-262, -105], [-255, -65], [-236, -100], [-215, -60], [-212, -140]] }, { p: [[100, -330], [170, -230], [150, -90], [130, -95], [135, -215], [90, -270]] }];
let noite;
const terror = {
  impacto: 2.66, camera: camera([0.9, [340, 580, 1.2]], [1.35, [390, 540, 1.1]], [1.45, [400, 560, 1.3]], [2.2, [380, 560, 1.15]], [2.5, [375, 550, 1.25]]), tempo: tempoPadrao, tremor: treme([[1.4, 20], [1.75, 8], [2.66, 26]]),
  bicho: t => chave(t, [[0, 700], [1.2, 640, 'i'], [1.42, 540], [2.0, 565], [2.5, 525]]),
  luz: t => t < 1.0 ? 1 : t < 1.36 ? (Math.sin(t * 90) > 0.2 ? 0.85 : 0.08) : 1,
  facho(t) { const j = vitima.juntas(t), a = Math.atan2(j.ponta[1] - j.base[1], j.ponta[0] - j.base[0]); return [ate(j.base, j.ponta, 0.36), a + (t < 0.95 ? Math.sin(t * 3.4) * 0.12 : 0)]; },
  mundo(g, t, amb) {
    cenario(g, amb, null, 0.15); chao(g, amb); const h = tomDe(amb), tri = porTom('monstro', h, () => facetas(pecasMonstro, [hsl(h, 0.45, 0.06), hsl(h, 0.35, 0.2), hsl(h, 0.45, 0.5)])), x = this.bicho(t), d = t - 2.67;
    if (d <= 0) cristal(g, tri, x, 806 + Math.sin(t * 3) * 5, 1.08 + (t > 1.36 && t < 1.8 ? 0.1 * Math.sin((t - 1.36) / 0.44 * Math.PI) : 0), 0, 0);
    // Escuridão com o facho recortado
    noite ||= Object.assign(document.createElement('canvas'), { width: 375, height: 500 }); const n = noite.getContext('2d'), [[lx, ly], a] = this.facho(t), forca = this.luz(t), carga = lim((t - 2.3) / 0.36);
    n.setTransform(1, 0, 0, 1, 0, 0); n.globalCompositeOperation = 'source-over'; n.clearRect(0, 0, 375, 500); n.fillStyle = `rgba(3,4,9,${d > 0 ? 0.88 * Math.max(0, 1 - d * 5) : 0.9 - carga * 0.3})`; n.fillRect(0, 0, 375, 500); n.scale(0.5, 0.5); n.globalCompositeOperation = 'destination-out';
    n.save(); n.translate(lx, ly); n.rotate(a); for (const w of [0.42, 0.34, 0.25]) { const f = n.createRadialGradient(0, 0, 10, 0, 0, 720); f.addColorStop(0, `rgba(0,0,0,${0.75 * forca})`); f.addColorStop(0.7, `rgba(0,0,0,${0.5 * forca})`); f.addColorStop(1, 'rgba(0,0,0,0)'); n.fillStyle = f; n.beginPath(); n.moveTo(0, 0); n.arc(0, 0, 720, -w * (1 + carga), w * (1 + carga)); n.fill(); } n.restore();
    const v = n.createRadialGradient(lx - 40, ly, 0, lx - 40, ly, 210); v.addColorStop(0, 'rgba(0,0,0,.55)'); v.addColorStop(1, 'transparent'); n.fillStyle = v; n.fillRect(0, 0, L, A); g.drawImage(noite, 0, 0, L, A);
    if (d <= 0) for (const [ex, ey] of [[-108, -462], [-66, -470]]) { const abre = t > 0.35 ? lim((t - 0.35) * 5) : 0; if (Math.sin(t * 2.7) > 0.985) continue; g.save(); g.globalAlpha = abre; brilho(g, x + ex * 1.08, 806 + ey * 1.08, 44, 'rgba(255,40,40,.95)'); g.fillStyle = '#ffe9e0'; g.beginPath(); g.ellipse(x + ex * 1.08, 806 + ey * 1.08, 10, 5.5, 0.3, 0, 7); g.fill(); g.restore(); }
    if (d > 0) explode(g, tri, x, 806, 1.08, d, 'rgba(255,250,215,.95)');
  },
  ator(g, t) { vitima.desenha(g, t); const [p, a] = this.facho(t), c = lim((t - 2.3) / 0.36), f = this.luz(t); if (t < 2.95) { g.save(); g.translate(...p); g.rotate(a); g.globalCompositeOperation = 'lighter'; const q = g.createLinearGradient(0, 0, 620, 0); q.addColorStop(0, `rgba(255,246,205,${(0.32 + c * 0.6) * f})`); q.addColorStop(1, 'transparent'); g.fillStyle = q; g.beginPath(); g.moveTo(0, -8); g.lineTo(640, -190 - c * 120); g.lineTo(640, 190 + c * 120); g.lineTo(0, 8); g.fill(); g.restore(); brilho(g, ...p, (50 + 190 * c) * f, 'rgba(255,248,215,.95)'); } },
  heroi(g, t) { vitima.desenha(g, t); }, frente() {},
};

/* Aventura */
const explorador = boneco({
  pose: t => t < 0.55 ? { ...corrida(t * 17, -70) } : chave(t, [[0.55, P.agacha, 'o'], [0.72, P.ar], [0.95, P.guarda], [1.12, P.agacha, 'o'], [1.34, P.ar], [1.6, P.guarda], [1.78, P.agacha, 'o'], [2.05, P.ar], [2.5, P.ar, 'i'], [2.66, P.crava], [3.1, P.crava], [3.6, P.vence]]),
  x: t => chave(t, [[0, -110, 'l'], [0.55, 150, 'l'], [0.95, 285], [1.12, 292, 'l'], [1.6, 405], [1.78, 412, 'l'], [2.35, 440], [2.66, 462], [3.1, 480]]),
  h: t => t < 0.55 ? Math.abs(Math.cos(t * 17)) * 12 : chave(t, [[0.55, 0, 'o'], [0.76, 190, 'i'], [0.95, 90], [1.12, 90, 'o'], [1.38, 310, 'i'], [1.6, 200], [1.78, 200, 'o'], [2.3, 400], [2.5, 400, 'i'], [2.66, 290, 'i'], [3.0, 0]]), esc: () => 1.4,
  roupa: { bracoT: '#a88f66', pernaT: '#4a3a2c', pe2: '#221812', perna: '#5d4936', pe: '#33241a', joelho: '#7a614a', tronco: '#d9c08f', placa: '#efdcb2', cinto: '#6b3d22', saia: null, gola: '#d14b36', braco: '#d9c08f', ombro: '#efdcb2', mao: '#b67a52', rim: '#fff3cf' }, capa: null,
  cabeca(g, k, rim) { g.fillStyle = k('#b67a52'); g.beginPath(); g.arc(1, 0, 14, 0, 7); g.fill(); g.fillStyle = k('#6b4427'); poli(g, [[-14, -6], [-11, -26], [12, -27], [15, -7]]); g.fill(); g.beginPath(); g.ellipse(1, -7, 27, 5, 0.05, 0, 7); g.fill(); if (!rim) { g.fillStyle = '#d14b36'; g.fillRect(-13, -14, 28, 5); g.fillStyle = '#231712'; g.fillRect(8, -2, 5, 4); } },
  arma(g, k) { g.fillStyle = k('#6e4a2d'); g.fillRect(-6, -4, 92, 8); g.fillStyle = k('#c8d3d8'); g.beginPath(); g.moveTo(80, -46); g.quadraticCurveTo(104, 0, 80, 46); g.quadraticCurveTo(88, 0, 80, -46); g.fill(); g.fillRect(78, -9, 13, 18); },
});
const anel = (R, n, k = 1) => Array.from({ length: n }, (_, i) => [Math.cos(i / n * 6.283 - 1.571) * R * k, Math.sin(i / n * 6.283 - 1.571) * R]);
const aventura = {
  impacto: 2.66, camera: camera([0.55, [340, 540, 1.12]], [1.2, [360, 520, 1.15]], [1.8, [385, 480, 1.12]], [2.4, [400, 430, 1.2]]), tempo: tempoPadrao, tremor: treme([[0.95, 5], [1.6, 6], [2.66, 26]]),
  mundo(g, t, amb) {
    cenario(g, amb); const h = tomDe(amb), tri = porTom('reliquia', h, () => facetas([{ p: anel(120, 6, 0.8) }, { p: anel(66, 6, 0.8) }], ['#8a4a10', '#f2a52e', '#fff6c4'])), y = 505 + Math.sin(t * 2.5) * 10, d = t - 2.67;
    g.save(); g.translate(575, y); g.globalCompositeOperation = 'lighter'; if (d < 0) for (let i = 0; i < 12; i++) { g.rotate(0.5236); g.fillStyle = `rgba(255,215,110,${i % 2 ? 0.13 : 0.2})`; poli(g, [[0, 0], [430, -34], [430, 34]]); g.save(); g.rotate(t * 0.3); g.fill(); g.restore(); } g.restore();
    if (d > 0) explode(g, tri, 575, y, 1, d, 'rgba(255,215,110,.95)'); else { brilho(g, 575, y, 210, 'rgba(255,205,90,.75)'); cristal(g, tri, 575, y, 1, 0, 0); }
    chao(g, amb); [[285, 90, 62], [408, 200, 56]].forEach(([x, al, w], i) => { const b = t - [0.95, 1.6][i], af = b > 0 && b < 0.3 ? Math.sin(b / 0.3 * Math.PI) * 9 : 0, T = CHAO - al + af; g.fillStyle = hsl(h, 0.28, 0.17); g.fillRect(x - w + 8, T, w * 2 - 16, 1000); g.fillStyle = hsl(h, 0.3, 0.27); g.fillRect(x - w + 8, T, w * 0.8, 1000); g.fillStyle = hsl(h, 0.36, 0.42); g.fillRect(x - w, T, w * 2, 24); g.fillStyle = hsl(h, 0.45, 0.68); g.fillRect(x - w, T, w * 2, 7); g.strokeStyle = hsl(h, 0.3, 0.12); g.lineWidth = 3; for (let k = 1; k < 8; k++) { g.beginPath(); g.moveTo(x - w + 8, T + 24 + k * 46); g.lineTo(x + w - 8, T + 24 + k * 46); g.stroke(); } });
  },
  ator(g, t) {
    // Moedas no caminho
    [[190, 640], [235, 590], [285, 575], [345, 480], [385, 445], [440, 380]].forEach(([x, y], i) => { const q = [0.68, 0.76, 0.86, 1.3, 1.42, 2.1][i], d = t - q; if (d < 0) { const w = Math.abs(Math.cos(t * 6 + i)); g.fillStyle = '#b8700f'; g.beginPath(); g.ellipse(x + 2, y + 2, 15 * w + 2, 17, 0, 0, 7); g.fill(); g.fillStyle = '#ffd04a'; g.beginPath(); g.ellipse(x, y, 15 * w + 1, 17, 0, 0, 7); g.fill(); } else impacto(g, x, y - d * 90, d, 45, '#ffe07a', i); });
    poeira(g, 160, 800, t - 0.55, 2); poeira(g, 285, 710, t - 0.95, 3); poeira(g, 408, 600, t - 1.6, 4); poeira(g, 480, 800, t - 3, 8);
    explorador.desenha(g, t); impacto(g, 570, 500, t - 2.66, 320, '#ffe07a', 5);
    if (t > 2.67) { const r = sorteio(15), d = t - 2.67; for (let i = 0; i < 34; i++) { const a = -r() * Math.PI, v = 250 + r() * 620, x = 575 + Math.cos(a) * v * d, y = 505 + Math.sin(a) * v * d + 900 * d * d; if (y > 815) continue; g.fillStyle = i % 3 ? '#ffd04a' : '#fff1a8'; g.beginPath(); g.ellipse(x, y, 11 * Math.abs(Math.cos(d * 11 + i)) + 2, 12, 0, 0, 7); g.fill(); } }
  }, heroi(g, t) { explorador.desenha(g, t); }, frente() {},
};

/* Acrobacia: gancho e corda entre os prédios */
const K = {
  corda: { tr: 24, aS: 168, aE: 6, bS: 150, bE: 24, lH: 40, lK: 66, rH: -18, rK: 50, sw: 0 },
  sobe: { tr: -26, aS: 172, aE: 4, bS: 40, bE: 30, lH: 84, lK: 34, rH: 52, rK: 70, sw: 0 },
  grupo: { tr: 40, aS: 60, aE: 70, bS: 50, bE: 80, lH: 112, lK: 128, rH: 104, rK: 126, sw: 0 },
  mergulho: { tr: -58, aS: -50, aE: 20, bS: 120, bE: 20, lH: 78, lK: 2, rH: 58, rK: 96, sw: 0 },
  pousa: { tr: 34, aS: 30, aE: 10, bS: -80, bE: 10, lH: 84, lK: 100, rH: -34, rK: 58, sw: 0 },
};
const acrobata = boneco({
  pose: t => chave(t, [[0, K.corda], [0.45, K.corda], [1.05, K.sobe], [1.2, K.grupo], [1.42, K.grupo], [1.56, K.corda], [1.8, K.corda], [2.12, K.sobe], [2.3, K.grupo], [2.5, K.mergulho, 'i'], [2.85, K.mergulho], [3.3, K.pousa]]),
  x: t => chave(t, [[0, -90, 'l'], [0.5, 200, 'l'], [1.05, 385], [1.5, 235], [1.85, 270, 'l'], [2.2, 340], [2.45, 330, 'i'], [2.66, 470], [3.3, 400]]),
  h: t => chave(t, [[0, 380], [0.55, 120], [1.05, 360, 'o'], [1.25, 420, 'i'], [1.52, 330], [1.85, 130], [2.2, 400, 'o'], [2.4, 450, 'i'], [2.66, 300, 'i'], [3.3, 0]]), esc: () => 1.45,
  roupa: { bracoT: '#4a2b6b', pernaT: '#241a38', pe2: '#e6e1f2', perna: '#33264f', pe: '#f4f0ff', joelho: '#33264f', tronco: '#6b3fa0', placa: '#8c5cc7', cinto: '#ffd23e', saia: '#4a2b6b', gola: '#ffd23e', braco: '#6b3fa0', ombro: '#8c5cc7', mao: '#2a1c3d', rim: '#fff3c9' }, capa: null, arma: null,
  cabeca(g, k, rim) { const v = [[-10, 8], [-58, 0], [-50, 10], [-66, 18], [-10, 15]]; g.fillStyle = k('#ffd23e'); poli(g, v); g.fill(); g.fillStyle = k('#c98a62'); g.beginPath(); g.arc(1, 0, 14, 0, 7); g.fill(); g.fillStyle = k('#4a2b6b'); poli(g, [[-13, 13], [-20, -6], [-11, -20], [6, -21], [15, -10], [4, -9], [-4, 12]]); g.fill(); if (!rim) { g.fillStyle = '#1c1230'; g.fillRect(1, -7, 15, 8); g.fillStyle = '#7ff0d0'; g.fillRect(5, -5, 10, 4); } },
});
const pecasDrone = [{ p: [[-70, -20], [-190, -70], [-235, -40], [-80, 30]] }, { p: [[70, -20], [190, -70], [235, -40], [80, 30]] }, { p: [[-90, 0], [-60, -70], [55, -75], [95, 0], [50, 80], [-50, 78]] }, { p: [[-30, 70], [0, 150], [30, 70]] }];
const corda = (g, t) => {
  const [de, ate2, a0, a1] = t < 1.12 ? [0, 1.05, 42, -38] : t > 1.5 && t < 2.2 ? [1.5, 2.12, 40, -34] : [0]; if (!ate2) return;
  const m = acrobata.juntas(t).mf, a = (a0 + (a1 - a0) * lim((t - de) / (ate2 - de))) * RAD, l = 1100 * curva.o(lim((t - de + (de ? 0 : 1)) / 0.14)), solta = t > ate2 ? 1 - (t - ate2) / 0.08 : 1, p = [m[0] + Math.sin(a) * l, m[1] - Math.cos(a) * l];
  g.save(); g.globalAlpha = lim(solta); g.lineCap = 'round'; for (const [c, w] of [['#2a1c3d', 9], ['#ffd23e', 5]]) { g.strokeStyle = c; g.lineWidth = w; g.beginPath(); g.moveTo(...m); g.lineTo(...p); g.stroke(); } g.restore();
};
const acrobacia = {
  impacto: 2.66, camera: camera([0.55, [340, 560, 1.08]], [1.25, [370, 440, 1.12]], [1.85, [350, 560, 1.12]], [2.3, [385, 430, 1.16]]), tempo: tempoPadrao, tremor: treme([[2.66, 28]]),
  dy: t => 420 + Math.sin(t * 2.6) * 14,
  mundo(g, t, amb) {
    cenario(g, amb, null, 0.2); const h = tomDe(amb), anda = chave(t, [[0, 0, 'l'], [2.5, 1500], [3.2, 1640], [9, 1700]]), d = t - 2.67;
    for (const [vel, seed, larg, alt, s, l] of [[0.35, 3, 120, 470, 0.35, 0.2], [0.8, 8, 170, 330, 0.4, 0.11]]) { const r = sorteio(seed), q = Array.from({ length: 9 }, () => [r(), r()]), ciclo = 9 * larg; q.forEach(([a, b], i) => { const x = ((i * larg - anda * vel) % ciclo + ciclo) % ciclo - larg, y = A - alt - a * 260, w = larg * (0.72 + b * 0.2); g.fillStyle = hsl(h, s, l); g.fillRect(x, y, w, A); g.fillStyle = hsl(h, s, l * 1.7); g.fillRect(x, y, w, 7); for (let c = 0; c < 4; c++) for (let f = 0; f < 11; f++) if ((i * 7 + c * 5 + f * 3 + seed) % 4 === 0) { g.fillStyle = 'rgba(255,222,140,.75)'; g.fillRect(x + 14 + c * w * 0.23, y + 26 + f * 36, w * 0.1, 15); } }); }
    const tri = porTom('drone', h, () => facetas(pecasDrone, [hsl(h, 0.3, 0.14), hsl(h, 0.2, 0.42), hsl(h, 0.4, 0.86)])), x = chave(t, [[0.9, 1050], [1.7, 590], [2.66, 585]]), y = this.dy(t);
    if (d > 0) explode(g, tri, x, y, 1, d, 'rgba(255,215,120,.95)'); else { cristal(g, tri, x, y, 1, 0, 0); brilho(g, x - 15, y - 5, 80, 'rgba(255,70,60,.95)'); bola(g, x - 15, y - 5, 20, '#2a0508'); bola(g, x - 17, y - 6, 12, '#ff4a3d'); for (const m of [-190, 190]) { g.fillStyle = 'rgba(255,255,255,.4)'; g.beginPath(); g.ellipse(x + m, y - 78, 70, 7 + 4 * Math.sin(t * 90), 0, 0, 7); g.fill(); } }
    if (t > 2.9) chaoTeto(g, h, lim((t - 2.9) / 0.35));
  },
  ator(g, t, vivo) {
    const giro = t > 1.12 && t < 1.52 ? curva.io((t - 1.12) / 0.4) : t > 2.18 && t < 2.46 ? curva.io((t - 2.18) / 0.28) : 0, j = acrobata.juntas(t);
    if (vivo) corda(g, t); g.save(); if (giro) { const y = j.q[1] - 45; g.translate(j.q[0], y); g.rotate(giro * Math.PI * 2); g.translate(-j.q[0], -y); } acrobata.desenha(g, t); g.restore();
    if (vivo) { impacto(g, 560, 450, t - 2.66, 320, '#ffe07a', 5); poeira(g, 420, 800, t - 3.25, 4); }
  }, frente(g, t) { const v = chave(t, [[0, 1], [2.4, 1], [2.8, 0]]); if (v <= 0) return; const r = sorteio(31); g.fillStyle = `rgba(255,255,255,${0.35 * v})`; for (let i = 0; i < 26; i++) { const y = r() * A, l = 60 + r() * 170, x = ((r() * 1100 - t * (900 + r() * 700)) % 1100 + 1100) % 1100 - 200; g.fillRect(x, y, l, 2 + r() * 2); } },
};
function chaoTeto(g, h, p) { const y = 1000 - 196 * curva.o(p); g.fillStyle = hsl(h, 0.3, 0.16); g.fillRect(0, y, L, 300); g.fillStyle = hsl(h, 0.35, 0.36); g.fillRect(0, y, L, 14); }

/* Enigma */
const pecasGema = [{ p: anel(190, 8, 0.86) }, { p: anel(128, 8, 0.86) }, { p: anel(66, 8, 0.86) }];
const enigma = {
  impacto: 2.66, camera: camera([0.8, [375, 500, 1]], [2.0, [375, 510, 1.1]], [2.5, [375, 530, 1.25]]), tempo: tempoPadrao, tremor: treme([[0.9, 3], [1.4, 4], [2.0, 6], [2.66, 24]]),
  mundo(g, t, amb) {
    cenario(g, amb, null, 0.4); const h = tomDe(amb), c = lim((t - 1.9) / 0.7), d = t - 2.67; g.save(); g.translate(375, 530); g.globalCompositeOperation = 'lighter';
    for (let i = 0; i < 3; i++) { g.save(); g.rotate(t * (0.5 - i * 0.45) + i); g.strokeStyle = hsl(h, 0.8, 0.7); g.globalAlpha = 0.5 * lim(t * 1.5 - i * 0.4) * (d > 0 ? Math.max(0, 1 - d * 2) : 1); g.lineWidth = 5 - i; g.setLineDash([[46, 22], [12, 26], [120, 40]][i]); g.beginPath(); g.arc(0, 0, 245 + i * 42 - c * 24, 0, 7); g.stroke(); g.restore(); }
    if (d < 0) for (let i = 0; i < 16; i++) { g.rotate(0.3927); g.fillStyle = `rgba(255,255,255,${0.13 * c})`; poli(g, [[0, 0], [640, -30], [640, 30]]); g.fill(); } g.restore();
  },
  ator(g, t, vivo, amb) {
    const h = tomDe(amb), tri = porTom('gema', h, () => facetas(pecasGema, [hsl(h, 0.65, 0.24), hsl(h, 0.65, 0.56), hsl(h, 0.95, 0.92)])), d = t - 2.67, c = lim((t - 1.9) / 0.7);
    if (d > 0) { explode(g, tri, 375, 530, 1, d, 'rgba(255,255,255,.95)', 12); return; }
    brilho(g, 375, 530, 90 + 270 * c, 'rgba(255,255,255,.6)');
    tri.forEach((f, i) => { const r = sorteio(i + 5), chega = 0.35 + Math.floor(i / 2) * 0.135 + r() * 0.06, p = curva.io(lim((t - chega + 0.55) / 0.55)), a = r() * 6.283, D = 520 + r() * 260, m = f.v.reduce((s, q) => [s[0] + q[0] / 3, s[1] + q[1] / 3], [0, 0]), ang = a + (1 - p) * 2.6; if (p <= 0) return; g.save(); g.translate(375 + m[0] + Math.cos(ang) * D * (1 - p), 530 + m[1] + Math.sin(ang) * D * (1 - p)); g.rotate((1 - p) * 9 * (r() - 0.5)); g.fillStyle = f.cor; g.strokeStyle = f.cor; poli(g, f.v.map(q => [q[0] - m[0], q[1] - m[1]])); g.fill(); g.stroke(); const b = t - chega; if (b > 0 && b < 0.2) { g.globalAlpha = 1 - b / 0.2; g.fillStyle = '#fff'; g.fill(); } g.restore(); });
  }, frente() {},
};

export const ACOES = { espada: batalha, tiro, luta, corrida: asfalto, nave: espaco, futebol, terror, aventura, acrobacia, enigma };
export const NOMES = { espada: 'Espada', tiro: 'Tiro', luta: 'Luta', corrida: 'Corrida', nave: 'Nave', futebol: 'Futebol', terror: 'Terror', aventura: 'Aventura', acrobacia: 'Acrobacia', enigma: 'Enigma' };
export const NATIVAS = { gelo: batalha, orbita: espaco, asfalto };
const TITULOS = [
  [/spider man|miles morales|infamous|gravity rush|sunset overdrive|just cause|mirror s edge|prototype|batman/, 'acrobacia'],
  [/resident evil|silent hill|outlast|dead space|until dawn|last of us|amnesia|alien isolation|evil within|dying light|little nightmares|dead by daylight/, 'terror'],
  [/call of duty|battlefield|\bdoom\b|borderlands|destiny|far cry|killzone|resistance|wolfenstein|bioshock|metro |sniper|overwatch|returnal|helldivers|titanfall|rainbow six|max payne/, 'tiro'],
  [/\bfifa\b|\bfc ?2\d\b|\bpes\b|efootball|pro evolution|rocket league/, 'futebol'],
  [/gran turismo|need for speed|\bf1\b|\bdirt\b|\bwrc\b|crash team racing|wipeout|the crew|driveclub|burnout|assetto|motogp/, 'corrida'],
  [/street fighter|tekken|mortal kombat|injustice|dragon ball|guilty gear|soulcalibur|king of fighters|\bufc\b|\bwwe\b|\bsifu\b|yakuza|like a dragon/, 'luta'],
  [/star wars|no man s sky|squadrons|everspace|gradius|r type|resogun|elite dangerous|chorus/, 'nave'],
  [/uncharted|tomb raider|crash bandicoot|ratchet|astro |sackboy|little ?big ?planet|spyro|rayman|sonic|indiana jones|\blego\b|kena|\bstray\b/, 'aventura'],
  [/tetris|puzzle|portal|witness|talos principle|beat saber|guitar hero|rock band/, 'enigma'],
];
const GENEROS = [[/HORROR|TERROR/, 'terror'], [/SHOOTER|TIRO/, 'tiro'], [/FIGHT|LUTA|BEAT/, 'luta'], [/RACING|DRIVING|CORRIDA/, 'corrida'], [/SPORT|ESPORT/, 'futebol'], [/SPACE|FLIGHT/, 'nave'], [/PLATFORM|PLATAFORMA/, 'aventura'], [/ROLE|RPG|ACTION|ACAO/, 'espada'], [/ADVENTURE|AVENTURA|ARCADE/, 'aventura'], [/PUZZLE|QUEBRA|MUSIC|RHYTHM|STRATEG|ESTRATEG|SIMUL|EDUCA|FAMIL|PARTY|FESTA|BOARD|CASUAL|CASUAIS|UNIQUE/, 'enigma']];
/** Escolha da pessoa, depois o título conhecido, depois o gênero que a Sony informa. */
export function acaoDe(c) {
  if (ACOES[c.acao]) return c.acao;
  const n = Object.keys(ACOES).find(k => NATIVAS[c.cena] === ACOES[k]); if (n) return n;
  const sem = s => (s || '').normalize('NFKD').replace(/[\u0300-\u036f]/g, ''), t = sem(c.jogo).toLowerCase().replace(/[^a-z0-9]+/g, ' ') + ' ', g = sem(c.genero).toUpperCase();
  return (TITULOS.find(([r]) => r.test(t)) || GENEROS.find(([r]) => r.test(g)) || [0, 'aventura'])[1];
}
export function pintarAcao(cena) {
  const R = NATIVAS[cena], c = document.createElement('canvas'); c.width = 1412; c.height = 1300;
  const g = c.getContext('2d'); g.scale(1412 / L, 1412 / L); g.translate(0, -196); R.mundo(g, 8); R.ator(g, 8, true); R.frente(g, 8); return c;
}
