// Filme da platina: o personagem joga, o golpe final vira carta e a raridade é carimbada.
import { CW, CH, NIVEIS, tela, faixaRaridade, cobrir, pct } from './carta.js';
import { quadro, MODOS, girar, comBrilho, fundo, faiscas, explosao, clarao, lim, fase, sai } from './anim.js';
import { chave } from './acao.js';
import { ACOES, NATIVAS, acaoDe } from './elenco.js';
import { sorteio } from './cenas.js';
import { fotoViva, climaDe, DURA } from './foto.js';
const VW = 750, VH = 1000, TAU = Math.PI * 2;
const DURACAO = { ultra: 8.4, muito: 7.4, rara: 6.6, comum: 6 };
/** Desenha qualquer animação no instante t, de 0 a 1. */
export const duracao = (c, modo) => modo === 'foto' ? DURA : modo === 'acao' ? DURACAO[c.nivel] : MODOS[modo].s;
export const pintar = (g, W, H, F, c, modo, t) => modo === 'foto' ? fotoViva(g, W, H, F, c, climaDe(c), t) : modo === 'acao' ? filme(g, W, H, F, c, t * DURACAO[c.nivel]) : quadro(g, W, H, F, c, modo, t);
const io = x => x < 0.5 ? 4 * x ** 3 : 1 - (-2 * x + 2) ** 3 / 2;
let palco, solto, inteira;
const limpa = (c, w, h) => { if (!c || c.width !== w || c.height !== h) c = tela(w, h); const g = c.getContext('2d'); g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = 1; g.globalCompositeOperation = 'source-over'; g.clearRect(0, 0, w, h); return c; };
/** Instante, no filme, em que a ação chega ao tempo `a`. */
function quando(R, a) { let x = 0, y = 6; for (let i = 0; i < 30; i++) { const m = (x + y) / 2; R.tempo(m) < a ? x = m : y = m; } return y; }

export function filme(g, W, H, F, c, s) {
  const R = c.clipe || ACOES[acaoDe(c)], nativa = !!c.clipe || (NATIVAS[c.cena] === R && !c.capa), amb = nativa ? null : { arte: F.borrada, matiz: F.cor.h }, n = NIVEIS[c.nivel], forca = n.gemas, corta = forca === 4, imp = quando(R, R.impacto), ta = R.tempo(s), u = W / VW;
  g.save(); g.imageSmoothingQuality = 'high';
  const pausa = forca === 4 ? 0.22 : 0.1, vira = imp + pausa + 0.28, assenta = vira + 0.95, m = io(fase(s, vira, assenta));
  const tremor = R.tremor(ta), sx = Math.sin(s * 131) * tremor * u, sy = Math.cos(s * 113) * tremor * u;
  if (m <= 0) {
    const cam = chave(ta, R.camera.map(([t, v]) => [t, { x: v[0], y: v[1], z: v[2] }]));
    g.save(); g.translate(W / 2 + sx, H / 2 + sy); g.scale(u * cam.z, u * cam.z); g.translate(-cam.x, -cam.y);
    R.mundo(g, ta, amb); R.ator(g, ta, true, amb); R.frente(g, ta); g.restore();
    const f = s - imp;
    if (corta && f >= 0 && f < pausa) quadroDeImpacto(g, W, H, R, ta, u, f / pausa, amb);
    else if (f >= pausa || !corta) clarao(g, W, H, 0.95 * (1 - (f - (corta ? pausa : 0)) / 0.2) * (f >= 0 ? 1 : 0));
    if (corta && f >= pausa) rasgo(g, W, H, fase(f, pausa, pausa + 0.3));
    g.restore(); return;
  }
  // Depois do golpe: a câmera recua e o mundo vira a arte da carta.
  const depois = s - assenta, carimbo = assenta + 0.3 + forca * 0.16, e = s - carimbo, cor = F.cor;
  fundo(g, W, H, F, s * 0.09, 0.35 + 0.12 * forca * lim(e * 4 + 0.3));
  if (e > 0) aura(g, W, H, n, forca, e, cor);
  const kFim = Math.min(H * 0.84 / CH, W * 0.8 / CW), kIni = H / 650, k = Math.exp(Math.log(kIni) + (Math.log(kFim) - Math.log(kIni)) * m), foco = 347 + (525 - 347) * m;
  const soco = e > 0 ? Math.exp(-e * 7) * Math.cos(e * 26) * 0.045 * forca / 2 : 0, balanco = lim(e / 0.7) * Math.sin(Math.max(0, e) * 1.55) * 0.3;
  const alt = CH * k * (1 + soco), cy = H / 2 + (525 - foco) * k;
  // Carta viva
  const res = Math.min(1.45, Math.max(0.6, kFim * 1.05)), pw = Math.round(CW * res), ph = Math.round(CH * res), q = 706 / VW;
  palco = limpa(palco, pw, ph); const p = palco.getContext('2d'); p.scale(res, res);
  p.save(); p.beginPath(); p.roundRect(22, 22, 706, 652, [25, 25, 0, 0]); p.clip(); p.translate(22, 22); p.scale(q, q); p.translate(0, -196);
  const salta = nativa ? R.salta || 0 : 0, fora = salta ? io(fase(s, assenta - 0.35, assenta + 0.35)) : 0;
  R.mundo(p, ta, amb); p.globalAlpha = 1 - lim(fora * 1.5 - 0.5); R.ator(p, ta, true, amb); p.globalAlpha = 1; R.frente(p, ta); p.restore();
  // No fim, a arte do jogo entra em foco no lugar do cenário
  if (amb) { const foco = io(fase(s, vira + 0.35, assenta + 0.15)); if (foco > 0) { p.save(); p.beginPath(); p.roundRect(22, 22, 706, 652, [25, 25, 0, 0]); p.clip(); p.globalAlpha = foco; const z = 1 + 0.12 * (1 - sai(fase(s, vira, assenta + 1))); p.translate(375, 347); p.scale(z, z); p.translate(-375, -347); cobrir(p, F.arte, 22, 22, 706, 650); p.restore(); } }
  p.drawImage(F.vazada, 0, 0, CW, CH);
  const acesas = Math.floor(lim((s - assenta - 0.1) / 0.16, 0, forca));
  if (e >= 0) faixaRaridade(p, c, forca); else { p.fillStyle = 'rgba(255,255,255,.1)'; p.fillRect(22, 758, 706, 106); for (let i = 0; i < 4; i++) { const z = (s - assenta - 0.1) / 0.16 - i, x = 375 + (i - 1.5) * 96, on = i < acesas; p.save(); p.translate(x, 811); const r = on ? 1 + 0.9 * Math.exp(-(z - 1) * 6) : 1; p.scale(r, r); p.fillStyle = on ? n.metal[(i + 1) % n.metal.length] : 'rgba(255,255,255,.16)'; p.beginPath(); p.moveTo(0, -34); p.lineTo(26, 0); p.lineTo(0, 34); p.lineTo(-26, 0); p.fill(); if (on) { p.fillStyle = 'rgba(255,255,255,.8)'; p.beginPath(); p.moveTo(0, -22); p.lineTo(16, 0); p.lineTo(0, 0); p.fill(); } p.restore(); } }
  const b = e > 0 ? comBrilho(palco, n, (e * 0.42) % 1.25, 1) : palco;
  g.save(); g.translate(sx, sy); girar(g, b, W / 2, cy, alt, balanco);
  // O personagem sai da moldura, com paralaxe
  const sai3 = fora;
  if (sai3 > 0) {
    solto = limpa(solto, W, H); const z = solto.getContext('2d'), K = alt / CH, par = Math.sin(balanco) * -95 * K * salta;
    z.translate(W / 2 - CW / 2 * K + par, cy - alt / 2); z.scale(K, K); z.translate(22, 22); z.scale(q, q); z.translate(0, -196);
    R.ator(z, ta, false, amb); z.setTransform(1, 0, 0, 1, 0, 0);
    const y0 = cy - alt / 2 + 600 * K, y1 = cy - alt / 2 + 640 * K, f = z.createLinearGradient(0, y0, 0, y1); f.addColorStop(0, 'rgba(0,0,0,0)'); f.addColorStop(1, '#000');
    z.globalCompositeOperation = 'destination-out'; z.fillStyle = f; z.fillRect(0, y0, W, H);
    g.globalAlpha = lim(sai3 * 1.5); g.drawImage(solto, 0, 0); g.globalAlpha = 1;
  }
  g.restore();
  if (e > -0.16) selo(g, W, H, n, c, forca, e, cy + (811 - 525) * alt / CH, alt / CH);
  if (e > 0) { explosao(g, W, H, lim(e / 1.5), F, 17); if (forca > 2) explosao(g, W, H, lim((e - 0.12) / 1.9), F, 71); faiscas(g, W, H, s * 0.5, 6 + forca * 7, F, 3); clarao(g, W, H, (0.25 + 0.17 * forca) * (1 - e / 0.16)); }
  g.restore();
}
/** Dois tons, como quadro de mangá, no instante do golpe. */
function quadroDeImpacto(g, W, H, R, ta, u, p, amb) {
  if (R.clipe) { g.save(); g.filter = `grayscale(1) contrast(7) invert(${p > 0.5 ? 1 : 0})`; g.translate(W / 2, H / 2); g.scale(u * 1.447, u * 1.447); g.translate(-375, -541.5); R.mundo(g, R.impacto); g.restore(); return; }
  const inv = p > 0.5; inteira = limpa(inteira, W, H); const z = inteira.getContext('2d');
  z.translate(W / 2, H / 2); z.scale(u * 1.447, u * 1.447); z.translate(-375, -541.5); R.heroi ? R.heroi(z, ta) : R.ator(z, Math.min(ta, R.impacto), false, amb); z.setTransform(1, 0, 0, 1, 0, 0); z.globalCompositeOperation = 'source-in'; z.fillStyle = inv ? '#fff' : '#0b0508'; z.fillRect(0, 0, W, H);
  g.fillStyle = inv ? '#0b0508' : '#fff'; g.fillRect(0, 0, W, H);
  const r = sorteio(inv ? 5 : 4); g.save(); g.translate(W * 0.6, H * 0.6); g.fillStyle = inv ? '#7fe3ff' : '#d3202f';
  for (let i = 0; i < 64; i++) { g.save(); g.rotate(r() * TAU); const d = W * (0.3 + r() * 0.35); g.beginPath(); g.moveTo(d, 0); g.lineTo(H * 1.2, -W * 0.012 * (1 + r() * 2)); g.lineTo(H * 1.2, W * 0.012); g.fill(); g.restore(); } g.restore();
  g.save(); g.translate(W * 0.3, 0); rasgo(g, W, H, 0.12, inv ? '#7fe3ff' : '#d3202f'); g.restore(); g.drawImage(inteira, 0, 0);
}
function rasgo(g, W, H, p, cor = '#fff') { if (p >= 1) return; g.save(); g.translate(W / 2, H / 2); g.rotate(-1.13); const w = W * 0.035 * (1 - p); g.fillStyle = cor; g.beginPath(); g.moveTo(-H, 0); g.quadraticCurveTo(0, -w * 2, H, 0); g.quadraticCurveTo(0, w * 2, -H, 0); g.fill(); g.restore(); }
function raio(g, x0, y0, x1, y1, r, larg) {
  const p = [[x0, y0]]; for (let i = 1; i < 11; i++) { const f = i / 11, d = Math.hypot(x1 - x0, y1 - y0) * 0.075; p.push([x0 + (x1 - x0) * f + (r() - 0.5) * d * 2, y0 + (y1 - y0) * f + (r() - 0.5) * d * 2]); } p.push([x1, y1]);
  g.lineJoin = 'round'; for (const [c, w] of [['rgba(150,120,255,.4)', 5], ['#d9f6ff', 1.8], ['#fff', 0.8]]) { g.strokeStyle = c; g.lineWidth = larg * w; g.beginPath(); p.forEach(q => g.lineTo(...q)); g.stroke(); }
}
function aura(g, W, H, n, forca, e, cor) {
  const cx = W / 2, cy = H / 2;
  g.save(); g.translate(cx, cy); g.globalCompositeOperation = 'lighter';
  if (forca >= 3) for (let i = 0; i < 22; i++) { g.save(); g.rotate(i / 22 * TAU + e * 0.16); g.globalAlpha = 0.2 * lim(e * 3) * (0.6 + 0.4 * Math.sin(e * 4 + i * 1.7)); g.fillStyle = n.metal[i % n.metal.length]; g.beginPath(); g.moveTo(0, 0); g.lineTo(H, -W * 0.05); g.lineTo(H, W * 0.05); g.fill(); g.restore(); }
  for (let i = 0; i < forca; i++) { const p = (e - i * 0.13) / 0.9; if (p <= 0 || p >= 1) continue; g.globalAlpha = (1 - p) ** 1.5; g.strokeStyle = n.metal[(i + 1) % n.metal.length]; g.lineWidth = W * 0.045 * (1 - p); g.beginPath(); g.arc(0, 0, H * 0.75 * sai(p), 0, TAU); g.stroke(); }
  g.restore();
  if (forca === 4) {
    // Aura: o contorno da carta em chamas, em quatro cores
    const w = W * 0.405, h = H * 0.424, per = []; g.save();
    const lado = (x0, y0, x1, y1, nx, ny, q) => { for (let i = 0; i < q; i++) per.push([x0 + (x1 - x0) * i / q, y0 + (y1 - y0) * i / q, nx, ny]); };
    lado(-w, h, -w, -h, -1, 0, 220); lado(-w, -h, w, -h, 0, -1, 170); lado(w, -h, w, h, 1, 0, 220); lado(w, h, -w, h, 0, 1, 90);
    const entra = lim(e * 3);
    [['#4b2bb8', 0.125, 0], ['#d63f9a', 0.09, 2.1], ['#ff9d6e', 0.056, 4.4], ['#fff0c4', 0.028, 1.2]].forEach(([c, amp, f], k) => {
      g.globalAlpha = [0.75, 0.85, 0.9, 0.95][k]; g.fillStyle = c; g.beginPath();
      per.forEach(([x, y, nx, ny], i) => {
        const sobe = nx ? y * 6 / h : x * 5 / w, dente = Math.abs(Math.sin(sobe * 1.7 + e * (nx ? 3.4 : 2) + f + nx)) ** 2.4 * 0.8 + Math.abs(Math.sin(sobe * 3.9 + e * 5.5 + f * 2)) ** 3 * 0.45;
        const d = W * amp * entra * (0.22 + dente) * (ny < 0 ? 1.35 : ny > 0 ? 0.35 : 0.75 + 0.35 * -y / h);
        g.lineTo(cx + x + nx * d, cy + y + ny * d - (nx ? d * 0.4 : 0));
      });
      g.closePath(); g.fill();
    });
    g.restore();
    // Relâmpagos em rajadas
    for (let k = 0; k < 9; k++) { const t0 = k < 5 ? k * 0.09 : 0.9 + (k - 5) * 0.55, d = e - t0; if (d < 0 || d > 0.17) continue; const z = sorteio(k * 13 + Math.floor(d * 24)), a = sorteio(k + 50)() * TAU; g.save(); g.globalAlpha = 1 - d / 0.2; raio(g, cx + Math.cos(a) * W * 0.3, cy + Math.sin(a) * H * 0.3, cx + Math.cos(a) * W * 0.95, cy + Math.sin(a) * H * 0.75, z, W * 0.0042); g.restore(); }
  }
}
/** O nome da raridade cai gigante e assenta na faixa da carta. */
function selo(g, W, H, n, c, forca, e, y, k) {
  if (e >= 0) return;
  const p = 1 - e / -0.16, z = 1 + (1 - p) ** 2 * 5; g.save(); g.globalAlpha = lim(p * 1.6); g.translate(W / 2, y); g.scale(z * k, z * k);
  const f = g.createLinearGradient(-350, 0, 350, 0); n.metal.forEach((m, i) => f.addColorStop(i / (n.metal.length - 1), m)); g.fillStyle = f; g.fillRect(-353, -53, 706, 106);
  g.fillStyle = '#10151a'; g.font = '800 84px "Saira Extra Condensed"'; g.textAlign = 'center'; g.fillText(`${n.nome} ${pct(c.platina.taxa)}`, 0, 28); g.restore();
}
