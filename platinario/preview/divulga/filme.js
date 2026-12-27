// Vídeo de divulgação, 1080 x 1920. Tudo é função do tempo.
import { faces, tela, NIVEIS } from './carta.js';
import { filme } from './epico.js';
import { fotoViva } from './foto.js';
import { girar } from './anim.js';
import { arrumar, areaDe, pintarVitrine } from './vitrine.js';
import { colecao } from './colecao.js';
export const W = 1080, H = 1920, T = '"Saira Extra Condensed"', B = 'Saira', TAU = Math.PI * 2;
export const DURACAO = 32.5;
export const f = (t, a, b) => Math.min(1, Math.max(0, (t - a) / (b - a))), sai = p => 1 - (1 - p) ** 3, entra = p => p ** 3, vai = p => p < 0.5 ? 4 * p ** 3 : 1 - (2 - 2 * p) ** 3 / 2, mola = p => p <= 0 ? 0 : 1 - Math.exp(-6.5 * p) * Math.cos(9 * p);
const TELAS = [ // nome, começo, fim, chamada
  ['enquadre', 9.5, 13.7, ['Use a sua foto', 'e ajuste com o dedo']], ['raridade', 13.7, 17.9, ['Descubra quais são', 'raras de verdade']], ['album', 17.9, 22.7, ['Folheie o seu', 'álbum de platinas']], ['numeros', 22.7, 25.1, ['Seus números', 'em um toque']],
];
const D = {}, imagens = new Map();
export const abre = u => new Promise((ok, nao) => { const i = new Image(); i.onload = () => i.decode().then(() => ok(i), nao); i.onerror = nao; i.src = u; });
export async function preparar() {
  D.cartas = colecao(); D.marca = await abre('marca.png'); D.heroi = D.cartas.find(c => c.id === 'ex-gelo'); D.F = await faces(D.heroi, 1000);
  const viva = D.cartas.find(c => c.jogo === 'Ilha Sem Lei'); D.viva = [viva, await faces(viva, 1000)];
  D.frentes = []; for (const c of D.cartas) D.frentes.push((await faces(c, 480)).frente);
  const l = [...D.cartas].sort((a, b) => a.platina.taxa - b.platina.taxa), n = 9; const v = { cartas: [], lugares: arrumar(n, areaDe(H, true)), titulo: 'Minhas platinas mais raras', sub: `${n} de ${l.length} platinas`, numeros: [[String(l.length), 'platinas'], ['798 h', 'nos jogos platinados'], ['0,9%', 'a mais rara']], marca: D.marca };
  for (let i = 0; i < n; i++) v.cartas.push({ nivel: l[i].nivel, img: (await faces(l[i], i < 3 ? 640 : 300)).frente }); D.vitrine = v; D.tela = tela(W, H);
}
const quadroDe = t => { const c = TELAS.find(c => t >= c[1] - 0.45 && t < c[2] + 0.3); if (!c) return []; return TELAS.filter(c => t >= c[1] - 0.45 && t < c[2] + 0.3).map(([n, a, b]) => { const tot = { enquadre: 126, raridade: 126, album: 150, numeros: 90 }[n]; return `quadros/${n}/${String(Math.min(tot - 1, Math.max(0, Math.floor((t - a) * 30)))).padStart(3, '0')}.jpg`; }); };
/** Carrega as telas gravadas que o instante `t` usa. */
export async function carregar(t) { const q = quadroDe(t); for (const k of imagens.keys()) if (!q.includes(k)) imagens.delete(k); await Promise.all(q.map(async u => { if (!imagens.has(u)) imagens.set(u, await abre(u)); })); }
export function fundo(g, t, cx = W / 2, cy = 900) {
  const b = g.createRadialGradient(cx, cy, 60, cx, cy, 1300); b.addColorStop(0, '#15757a'); b.addColorStop(0.45, '#073f43'); b.addColorStop(1, '#021715'); g.fillStyle = b; g.fillRect(0, 0, W, H);
  g.fillStyle = 'rgba(160,235,230,.055)'; for (let i = 0; i < 16; i++) { const a = i / 16 * TAU + t * 0.09; g.beginPath(); g.moveTo(cx, cy); g.arc(cx, cy, 2200, a, a + 0.2); g.fill(); }
}
export function linha(g, s, x, y, tam, p, cor = '#fff', max = 960) { if (p <= 0) return; g.save(); g.textAlign = 'center'; g.textBaseline = 'alphabetic'; let k = tam; do { g.font = `800 ${k}px ${T}`; k -= 4; } while (g.measureText(s).width > max && k > 40); g.globalAlpha = Math.min(1, p * 3); g.fillStyle = cor; g.translate(x, y + (1 - mola(p)) * 90); g.fillText(s, 0, 0); g.restore(); }
export function chamada(g, l, t, a, b, y = 250) { const s = 1 - entra(f(t, b - 0.25, b)); g.save(); g.globalAlpha = s; l.forEach((x, i) => { const p = f(t, a + i * 0.12, a + 0.9 + i * 0.12); g.save(); if (p > 0) linha(g, x, W / 2, y + i * 122, 128, p * (s < 1 ? s : 1), i ? '#8ff0e6' : '#fff'); g.restore(); }); g.restore(); }
export function telefone(g, im, x, y, giro, k = 1) {
  const w = 700, h = 1400; g.save(); g.translate(x, y); g.rotate(giro); g.scale(k, k); g.shadowColor = 'rgba(0,0,0,.55)'; g.shadowBlur = 70; g.shadowOffsetY = 30; g.fillStyle = '#0b0f12'; g.beginPath(); g.roundRect(-w / 2 - 18, -18, w + 36, h + 36, 78); g.fill(); g.shadowColor = 'transparent';
  g.strokeStyle = '#46565b'; g.lineWidth = 3; g.stroke(); g.beginPath(); g.roundRect(-w / 2, 0, w, h, 62); g.clip(); g.fillStyle = '#052f33'; g.fillRect(-w / 2, 0, w, h); g.imageSmoothingQuality = 'high'; if (im) g.drawImage(im, -w / 2, 42, w, w * im.height / im.width); g.fillStyle = '#0b0f12'; g.beginPath(); g.arc(0, 22, 11, 0, TAU); g.fill(); g.restore();
}
function abertura(g, t) {
  fundo(g, t); const l = [['118 horas.', 0.1], ['51 troféus.', 0.75], ['Só 2,1% conseguiram.', 1.4]], foge = entra(f(t, 2.55, 2.85));
  g.save(); g.translate(0, -foge * 700); g.globalAlpha = 1 - foge; l.forEach(([s, a], i) => linha(g, s, W / 2, 790 + i * 190, i === 2 ? 170 : 190, f(t, a, a + 0.9) * (1 - foge), i === 2 ? '#8ff0e6' : '#fff')); g.restore();
  if (t > 2.7) { const p = f(t, 2.7, 3.5), q = mola(p), a = (1 - q) * 3.6 + Math.sin((t - 3.4) * 2) * 0.16 * f(t, 3.4, 4); const r = g.createRadialGradient(W / 2, 830, 200, W / 2, 830, 900); r.addColorStop(0, `rgba(184,167,255,${0.55 * p})`); r.addColorStop(1, 'rgba(184,167,255,0)'); g.fillStyle = r; g.fillRect(0, 0, W, H); girar(g, Math.cos(a) >= 0 ? D.F.frente : D.F.verso, W / 2, 830, 1130 * (0.35 + 0.65 * q), Math.cos(a) >= 0 ? a : a - Math.PI); linha(g, 'Isso merece uma carta.', W / 2, 1610, 132, f(t, 3.3, 4.2)); }
  const c = f(t, 2.7, 2.95); if (t > 2.7 && c < 1) { g.fillStyle = `rgba(255,255,255,${0.7 * (1 - c)})`; g.fillRect(0, 0, W, H); }
}
function acao(g, t) { // o filme de ação preenche a tela até o golpe
  const c = D.tela, x = c.getContext('2d'), s = 0.35 + t * 1.13; c.width = 1440; filme(x, 1440, 1920, D.F, D.heroi, s); g.drawImage(c, -180, 0);
  const b = g.createLinearGradient(0, 0, 0, 640); b.addColorStop(0, 'rgba(10,2,12,.85)'); b.addColorStop(1, 'rgba(10,2,12,0)'); g.fillStyle = b; g.fillRect(0, 0, W, 640); chamada(g, ['Ela ganha vida'], t, 0.1, 2.7, 300);
}
function viva(g, t) { const [c, F] = D.viva, x = D.tela, y = x.getContext('2d'); x.width = W; fotoViva(y, 1080, 1440, F, c, 'brasas', (t * 1.2 / 6) % 1); fundo(g, t, W / 2, 1100); g.save(); const p = mola(f(t, 0, 0.8)); g.translate(W / 2, 1140); g.scale(0.7 + 0.3 * p, 0.7 + 0.3 * p); g.beginPath(); g.roundRect(-500, -690, 1000, 1333, 40); g.clip(); g.drawImage(x, 0, 0, 1080, 1440, -500, -690, 1000, 1333); g.restore(); chamada(g, ['A capa do jogo', 'se mexe'], t, 0.1, 9, 230); }
function telas(g, t) {
  fundo(g, t, W / 2, 1150); TELAS.forEach(([n, a, b, l], i) => { if (t < a - 0.45 || t > b + 0.3) return; const im = [...imagens].find(([k]) => k.includes(`/${n}/`))?.[1], e = i ? vai(f(t, a - 0.3, a + 0.3)) : mola(f(t, a - 0.1, a + 0.9)), s = i < TELAS.length - 1 ? vai(f(t, b - 0.3, b + 0.3)) : 0; telefone(g, im, W / 2 + (i ? (1 - e) * 1150 : 0) - s * 1150, 470 + (i ? 0 : (1 - e) * 1400), (i ? (1 - e) * 0.12 : 0) - s * 0.12 + Math.sin(t * 1.1) * 0.008); });
  const b = g.createLinearGradient(0, 0, 0, 470); b.addColorStop(0, 'rgba(2,28,28,.7)'); b.addColorStop(1, 'rgba(2,28,28,0)'); g.fillStyle = b; g.fillRect(0, 0, W, 470); for (const [, a, b2, l] of TELAS) if (t >= a - 0.05 && t < b2) chamada(g, l, t, a, b2, 215);
}
function partilha(g, t) {
  const x = D.tela; x.width = W; pintarVitrine(x.getContext('2d'), W, H, D.vitrine, 0.35 + t * 1.75); fundo(g, t, W / 2, 1150); const p = mola(f(t, 0, 0.8)), k = 0.75 * (0.8 + 0.2 * p);
  g.save(); g.translate(W / 2, 1165); g.scale(k, k); g.shadowColor = 'rgba(0,0,0,.6)'; g.shadowBlur = 80; g.shadowOffsetY = 30; g.fillStyle = '#021a19'; g.beginPath(); g.roundRect(-540, -960, 1080, 1920, 60); g.fill(); g.shadowColor = 'transparent'; g.clip(); g.drawImage(x, -540, -960); g.restore();
  chamada(g, ['Mostre sua coleção', 'para todo mundo'], t, 0.05, 9, 200);
}
/** Encerramento: cartas em roda, ícone, nome e avisos. */
export function final(g, t, D, aviso) {
  fundo(g, t, W / 2, 800); const n = D.frentes.length;
  for (let i = 0; i < n; i++) { const a = i / n * TAU + t * 0.22, p = sai(f(t, i * 0.03, 0.7 + i * 0.03)), r = 1500 - 860 * p, x = W / 2 + Math.cos(a) * r * 0.86, y = 800 + Math.sin(a) * r * 1.12; g.save(); g.globalAlpha = p * 0.92; g.translate(x, y); g.rotate(Math.cos(a) * 0.22); g.shadowColor = 'rgba(0,0,0,.5)'; g.shadowBlur = 30; g.drawImage(D.frentes[i], -115, -161, 230, 322); g.restore(); }
  const v = g.createRadialGradient(W / 2, 800, 260, W / 2, 800, 640); v.addColorStop(0, 'rgba(4,48,51,.96)'); v.addColorStop(1, 'rgba(4,48,51,0)'); g.fillStyle = v; g.fillRect(0, 0, W, H);
  const p = mola(f(t, 0.35, 1.25)), k = 270 * p; g.save(); g.shadowColor = 'rgba(0,0,0,.5)'; g.shadowBlur = 50; if (p > 0) g.drawImage(D.marca, W / 2 - k / 2, 610 - k / 2, k, k); g.restore();
  linha(g, 'Platideck', W / 2, 950, 210, f(t, 0.6, 1.5)); g.textAlign = 'center'; g.globalAlpha = f(t, 1, 1.4); g.fillStyle = '#d7efec'; g.font = `600 47px ${B}`; g.fillText('Suas platinas viram cartas', W / 2, 1035); g.globalAlpha = 1;
  const b = g.createLinearGradient(0, 1380, 0, H); b.addColorStop(0, 'rgba(2,23,21,0)'); b.addColorStop(0.35, 'rgba(2,23,21,.94)'); b.addColorStop(1, 'rgba(2,23,21,.98)'); g.fillStyle = b; g.fillRect(0, 1380, W, 540);
  const q = mola(f(t, 1.3, 2.1)); if (q > 0) { g.save(); g.translate(W / 2, 1590); g.scale(q, q); g.fillStyle = '#ff6a4d'; g.beginPath(); g.roundRect(-300, -62, 600, 124, 34); g.fill(); g.fillStyle = '#2a0a03'; g.font = `800 74px ${T}`; g.fillText('Para celular Android', 0, 25); g.restore(); }
  g.globalAlpha = f(t, 1.7, 2.1); g.fillStyle = '#9fc3c1'; g.font = `400 27px ${B}`; g.fillText('App independente, sem vínculo com a Sony ou a PlayStation.', W / 2, 1715); g.fillText(aviso, W / 2, 1755); g.globalAlpha = 1;
}
export function desenhar(g, t) {
  g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = 1; g.globalCompositeOperation = 'source-over'; g.imageSmoothingQuality = 'high';
  if (t < 4.7) abertura(g, t); else if (t < 7.4) acao(g, t - 4.7); else if (t < 9.4) viva(g, t - 7.4); else if (t < 25.1) telas(g, t); else if (t < 29) partilha(g, t - 25.1); else final(g, t - 29, D, 'Jogos e números deste vídeo são fictícios.');
  // Um clarão curto marca os cortes secos.
  for (const c of [4.7, 7.4, 25.1, 29]) { const p = f(t, c, c + 0.22); if (t >= c && p < 1) { g.fillStyle = `rgba(235,255,252,${0.75 * (1 - p)})`; g.fillRect(0, 0, W, H); } }
}
