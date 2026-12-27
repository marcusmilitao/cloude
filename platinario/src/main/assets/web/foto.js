// Foto viva: a arte do jogo ganha profundidade, luz e clima, sem trocar a imagem. Ciclo perfeito de 6 s.
import { NIVEIS, CW, CH, tela, cobrir, faixaRaridade } from './carta.js';
import { girar, comBrilho, fundo, lim } from './anim.js';
import { sorteio } from './cenas.js';
import { acaoDe } from './elenco.js';
export const DURA = 6;
const AW = 706, AH = 652, M = 40, TAU = Math.PI * 2, preparo = new WeakMap();
/** Lê a foto uma vez: pixels, profundidade estimada e só as partes claras. */
function preparar(arte) {
  if (preparo.has(arte)) return preparo.get(arte);
  const w = AW + 2 * M, h = AH + 2 * M, c = tela(w, h), g = c.getContext('2d', { willReadFrequently: true }); g.imageSmoothingQuality = 'high'; cobrir(g, arte, 0, 0, w, h);
  const px = g.getImageData(0, 0, w, h).data, n = 48, p = tela(n, n), q = p.getContext('2d', { willReadFrequently: true }); q.imageSmoothingQuality = 'high'; q.drawImage(c, 0, 0, n, n);
  const d = q.getImageData(0, 0, n, n).data, borda = [0, 0, 0]; let k = 0; for (let i = 0; i < n * n; i++) { const x = i % n, y = (i / n) | 0; if (y < 5 || x < 3 || x > n - 4) { k++; for (let j = 0; j < 3; j++) borda[j] += d[i * 4 + j]; } }
  // Perto = o que difere do fundo, no meio e embaixo. Bem desfocado, para nada rasgar.
  let z = Float32Array.from({ length: n * n }, (_, i) => { const x = i % n / n - 0.5, y = ((i / n) | 0) / n, dif = Math.hypot(...[0, 1, 2].map(j => d[i * 4 + j] - borda[j] / k)) / 260; return 0.5 * Math.exp(-x * x * 9) * lim(0.35 + y) + 0.3 * lim(dif) + 0.25 * y; });
  for (let v = 0; v < 7; v++) z = z.map((_, i) => { const x = i % n, y = (i / n) | 0; let s = 0, q = 0; for (let a = -1; a <= 1; a++) for (let b = -1; b <= 1; b++) { const X = x + a, Y = y + b; if (X >= 0 && Y >= 0 && X < n && Y < n) { s += z[Y * n + X]; q++; } } return s / q; });
  const prof = new Float32Array(AW * AH); for (let y = 0; y < AH; y++) for (let x = 0; x < AW; x++) { const u = x / AW * (n - 1.01), v = y / AH * (n - 1.01), a = u | 0, b = v | 0, f = u - a, e = v - b, i = b * n + a; prof[y * AW + x] = (z[i] * (1 - f) + z[i + 1] * f) * (1 - e) + (z[i + n] * (1 - f) + z[i + n + 1] * f) * e; }
  const luz = tela(176, 163), l = luz.getContext('2d', { willReadFrequently: true }); l.drawImage(c, M, M, AW, AH, 0, 0, 176, 163); const o = l.getImageData(0, 0, 176, 163); for (let i = 0; i < o.data.length; i += 4) { const m = Math.max(o.data[i], o.data[i + 1], o.data[i + 2]) / 255; o.data[i + 3] = 255 * lim((m - 0.72) * 3.2); } l.putImageData(o, 0, 0);
  const halo = tela(176, 163), a = halo.getContext('2d'); a.filter = 'blur(5px)'; a.drawImage(luz, 0, 0);
  const r = { px, w, h, prof, halo, saida: tela(AW, AH), dados: new ImageData(AW, AH) }; preparo.set(arte, r); return r;
}
function mover(P, a, calor) {
  const { px, w, prof, dados } = P, o = dados.data, cx = Math.cos(a) * 26, sy = Math.sin(a) * 12, zoom = 0.035 * (1 - Math.cos(a)) / 2;
  for (let y = 0, i = 0; y < AH; y++) {
    const onda = calor ? Math.sin(y * 0.09 + a * 6) * calor * (y / AH) : 0;
    for (let x = 0; x < AW; x++, i++) {
      const d = prof[i] - 0.4, k = 1 - zoom * (1 + d * 2); let X = M + AW / 2 + (x - AW / 2) * k + cx * d + onda, Y = M + AH / 2 + (y - AH / 2) * k + sy * d;
      const u = X | 0, v = Y | 0; X -= u; Y -= v; const p = (v * w + u) * 4, q = p + w * 4, A = (1 - X) * (1 - Y), B = X * (1 - Y), C = (1 - X) * Y, D = X * Y, j = i * 4;
      o[j] = px[p] * A + px[p + 4] * B + px[q] * C + px[q + 4] * D; o[j + 1] = px[p + 1] * A + px[p + 5] * B + px[q + 1] * C + px[q + 5] * D; o[j + 2] = px[p + 2] * A + px[p + 6] * B + px[q + 2] * C + px[q + 6] * D; o[j + 3] = 255;
    }
  }
  P.saida.getContext('2d').putImageData(dados, 0, 0); return P.saida;
}
// Cada clima usa voltas inteiras no ciclo, para o fim emendar no começo.
const CLIMAS = {
  brasas: { calor: 1.3, pulso: 3, pinta(g, t, W, H, n) { const r = sorteio(5); g.globalCompositeOperation = 'lighter'; for (let i = 0; i < n; i++) { const v = 1 + Math.floor(r() * 2), p = (t * v + r()) % 1, x = r() * W + Math.sin(TAU * (t * v + r())) * W * 0.05, s = W * (0.002 + r() ** 3 * 0.008); g.globalAlpha = Math.sin(p * Math.PI) * (0.55 + 0.45 * Math.sin(TAU * (t * 9 + r()))); g.fillStyle = i % 3 ? '#ff8a2b' : '#ffe08a'; g.beginPath(); g.ellipse(x, H * (1.05 - p * 1.1), s, s * 1.7, 0.3, 0, 7); g.fill(); } } },
  chuva: { calor: 0, pulso: 4, raio: true, pinta(g, t, W, H, n) { const r = sorteio(8); g.globalCompositeOperation = 'lighter'; g.lineCap = 'round'; for (let i = 0; i < n * 2; i++) { const z = 0.4 + r() * 0.6, v = 5 + Math.floor(z * 5), p = (t * v + r()) % 1, x = r() * W * 1.2, y = H * (p * 1.3 - 0.15), l = H * 0.075 * z; g.globalAlpha = 0.16 + z * 0.3; g.strokeStyle = '#cfe6ff'; g.lineWidth = W * 0.0032 * z; g.beginPath(); g.moveTo(x - y * 0.16, y); g.lineTo(x - (y + l) * 0.16, y + l); g.stroke(); } } },
  estrelas: { calor: 0, pulso: 2, pinta(g, t, W, H, n) { const r = sorteio(3); g.globalCompositeOperation = 'lighter'; g.lineCap = 'round'; for (let i = 0; i < n * 1.4; i++) { const a = r() * TAU, v = 1 + Math.floor(r() * 2), p = (t * v + r()) % 1, d = W * (0.14 + p * p * 0.95), l = W * 0.16 * p * p, x = W / 2 + Math.cos(a) * d, y = H * 0.42 + Math.sin(a) * d; g.globalAlpha = 0.85 * Math.sin(p * Math.PI); g.strokeStyle = i % 4 ? '#e6f4ff' : '#8fc4ff'; g.lineWidth = W * (0.0012 + p * 0.0045); g.beginPath(); g.moveTo(x, y); g.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l); g.stroke(); } } },
  poeira: { calor: 0, pulso: 2, pinta(g, t, W, H, n) { const r = sorteio(12); g.globalCompositeOperation = 'lighter'; for (let i = 0; i < n; i++) { const p = (t + r()) % 1, z = r(), x = r() * W + Math.sin(TAU * (t + r())) * W * 0.06, s = W * (0.002 + z ** 4 * 0.016); g.globalAlpha = Math.sin(p * Math.PI) * (0.75 - z * 0.5); g.fillStyle = i % 3 ? '#fff3cf' : '#ffd98a'; g.beginPath(); g.arc(x, r() * H + (0.5 - p) * H * 0.22, s, 0, 7); g.fill(); } } },
};
const POR_ACAO = { espada: 'brasas', tiro: 'brasas', luta: 'brasas', corrida: 'chuva', acrobacia: 'chuva', terror: 'chuva', nave: 'estrelas' };
/** Clima que combina com o jogo. */
export const climaDe = c => POR_ACAO[acaoDe({ ...c, acao: null })] || 'poeira';
let carta;
/** `t` vai de 0 a 1. */
export function fotoViva(g, W, H, F, c, clima, t) {
  const K = CLIMAS[clima], P = preparar(F.arte), a = TAU * t, n = NIVEIS[c.nivel], alt = H * 0.9, res = Math.min(1.35, alt / CH * 1.05);
  g.save(); g.imageSmoothingQuality = 'high'; fundo(g, W, H, F, t, 0.5); g.save(); K.pinta(g, (t + 0.37) % 1, W, H, 26); g.restore();
  if (!carta || carta.width !== Math.round(CW * res)) carta = tela(CW * res, CH * res); const p = carta.getContext('2d'); p.setTransform(res, 0, 0, res, 0, 0); p.clearRect(0, 0, CW, CH); p.imageSmoothingQuality = 'high';
  p.save(); p.beginPath(); p.roundRect(22, 22, AW, AH, [25, 25, 0, 0]); p.clip(); p.drawImage(mover(P, a, K.calor), 22, 22);
  p.globalCompositeOperation = 'lighter'; p.globalAlpha = 0.3 + 0.25 * Math.sin(a * K.pulso); p.drawImage(P.halo, 22, 22, AW, AH);
  if (K.raio) { const f = Math.max(0, 1 - Math.abs(t - 0.62) * 45) + 0.6 * Math.max(0, 1 - Math.abs(t - 0.66) * 60); p.globalAlpha = f * 0.22; p.fillStyle = '#cfe0ff'; p.fillRect(22, 22, AW, AH); }
  p.save(); p.translate(22, 22); K.pinta(p, t, AW, AH, 70); p.restore(); p.restore();
  p.globalAlpha = 1; p.drawImage(F.vazada, 0, 0, CW, CH); faixaRaridade(p, c, n.gemas);
  girar(g, comBrilho(carta, n, (t * 1.6) % 1.6, 0.8), W / 2, H / 2 + Math.sin(a) * H * 0.005, alt, Math.sin(a) * 0.2);
  g.restore();
}
