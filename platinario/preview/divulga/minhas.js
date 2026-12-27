// Vídeo de divulgação com cartas reais, 1080 x 1920. Tudo é função do tempo.
import { faces, tela, pct } from './carta.js';
import { fotoViva } from './foto.js';
import { girar } from './anim.js';
import { arrumar, areaDe, pintarVitrine } from './vitrine.js';
import { colecao } from './colecao.js';
import { W, H, T, B, TAU, f, sai, entra, vai, mola, abre, fundo, linha, chamada, telefone, final } from './filme.js';
export const DURACAO = 37.5;
const NUMEROS = [[256, '', 'platinas'], [5653, ' h', 'de jogo'], [0.1, '%', 'a mais rara']]; // painel da conta
const VIVAS = [['Ghost of Yōtei', 'poeira', 'Suas cartas'], ['Darksiders III', 'brasas', 'ganham vida'], ['Blasphemous 2', 'chuva', 'com a capa do jogo']];
const TELAS = [['enquadre', 10.1, 14.3, 126, ['Use a sua foto', 'e ajuste com o dedo']], ['album', 19, 23.4, 132, ['Folheie o seu', 'álbum de platinas']], ['escolher', 26.2, 30, 114, ['Escolha as cartas', 'que quer mostrar']]];
const D = {}, imagens = new Map(), CORTES = [4.7, 6.5, 8.3, 14.3, 23.4, 30, 34];
export async function preparar() {
  D.cartas = colecao(); D.marca = await abre('marca.png'); const jogo = n => D.cartas.find(c => c.jogo === n);
  D.heroi = await faces(jogo('STREET FIGHTER V'), 1000); D.vivas = []; for (const [n, clima] of VIVAS) { const c = { ...jogo(n), capa: 'viva' }; D.vivas.push([c, await faces(c, 1000), clima]); }
  const l = [...D.cartas].sort((a, b) => a.platina.taxa - b.platina.taxa); D.desce = []; for (const c of [...l].reverse()) D.desce.push([c, (await faces(c, 900)).frente]);
  D.frentes = []; for (const c of D.cartas) D.frentes.push((await faces(c, 480)).frente);
  const tres = ['Diablo IV', 'STREET FIGHTER V', 'Darksiders III'], o = [...tres.map(jogo), ...l.filter(c => !tres.includes(c.jogo))], v = { cartas: [], lugares: arrumar(o.length, areaDe(H, true)), titulo: 'Minhas platinas favoritas', sub: `${o.length} de 256 platinas`, numeros: [['256', 'platinas'], ['5.653 h', 'nos jogos platinados'], ['0,1%', 'a mais rara']], marca: D.marca };
  for (let i = 0; i < o.length; i++) v.cartas.push({ nivel: o[i].nivel, img: (await faces(o[i], i < 3 ? 640 : 360)).frente }); D.vitrine = v; D.tela = tela(W, H);
}
const arquivo = ([n, a, , q], t) => `quadros/${n}/${String(Math.min(q - 1, Math.max(0, Math.floor((t - a) * 30 + 0.01)))).padStart(3, '0')}.jpg`, ativa = t => TELAS.find(x => t >= x[1] - 0.05 && t < x[2] + 0.05);
export async function carregar(t) { const x = ativa(t), u = x && arquivo(x, t); for (const k of imagens.keys()) if (k !== u) imagens.delete(k); if (u && !imagens.has(u)) imagens.set(u, await abre(u)); }
function abertura(g, t) {
  fundo(g, t); const foge = entra(f(t, 2.55, 2.85)); g.save(); g.translate(0, -foge * 700); g.globalAlpha = 1 - foge;
  [['206 horas.', 0.1], ['1.794 dias.', 0.75], ['Só 0,1% conseguiu.', 1.4]].forEach(([s, a], i) => linha(g, s, W / 2, 790 + i * 190, i === 2 ? 172 : 195, f(t, a, a + 0.9) * (1 - foge), i === 2 ? '#8ff0e6' : '#fff')); g.restore();
  if (t <= 2.7) return; const p = f(t, 2.7, 3.5), q = mola(p), a = (1 - q) * 3.6 + Math.sin((t - 3.4) * 2) * 0.16 * f(t, 3.4, 4), r = g.createRadialGradient(W / 2, 830, 200, W / 2, 830, 900); r.addColorStop(0, `rgba(184,167,255,${0.55 * p})`); r.addColorStop(1, 'rgba(184,167,255,0)'); g.fillStyle = r; g.fillRect(0, 0, W, H);
  girar(g, Math.cos(a) >= 0 ? D.heroi.frente : D.heroi.verso, W / 2, 830, 1130 * (0.35 + 0.65 * q), Math.cos(a) >= 0 ? a : a - Math.PI); linha(g, 'Isso merece uma carta.', W / 2, 1610, 132, f(t, 3.3, 4.2));
  const c = f(t, 2.7, 2.95); if (c < 1) { g.fillStyle = `rgba(255,255,255,${0.7 * (1 - c)})`; g.fillRect(0, 0, W, H); }
}
function viva(g, i, t) {
  const [c, F, clima] = D.vivas[i], x = D.tela, y = x.getContext('2d'); x.width = W; fotoViva(y, 1080, 1440, F, c, clima, (0.12 + t / 3.6) % 1);
  // O fundo repete a arte, bem aberta, para a carta não ficar solta.
  g.imageSmoothingQuality = 'high'; g.drawImage(F.borrada, -200, 0, 1480, 1920); g.fillStyle = 'rgba(2,14,14,.45)'; g.fillRect(0, 0, W, H);
  const p = 1.12 - 0.12 * sai(f(t, 0, 0.5)) + 0.02 * t; g.save(); g.translate(W / 2, 1120); g.scale(p, p); g.beginPath(); g.roundRect(-510, -680, 1020, 1360, 44); g.clip(); g.drawImage(x, 0, 0, 1080, 1440, -510, -680, 1020, 1360); g.restore();
  const b = g.createLinearGradient(0, 0, 0, 520); b.addColorStop(0, 'rgba(2,14,14,.8)'); b.addColorStop(1, 'rgba(2,14,14,0)'); g.fillStyle = b; g.fillRect(0, 0, W, 520); linha(g, VIVAS[i][2], W / 2, 290, 150, f(t, 0, 0.7), i === 2 ? '#8ff0e6' : '#fff');
}
function fone(g, t) { const x = ativa(t), [, a, b, , l] = x, im = imagens.get(arquivo(x, t)); fundo(g, t, W / 2, 1150); telefone(g, im, W / 2, 470 + (1 - mola(f(t, a - 0.05, a + 0.75))) * 900 - 1500 * entra(f(t, b - 0.22, b)) * (a > 25 ? 0 : 1), Math.sin(t * 1.1) * 0.008); const v = g.createLinearGradient(0, 0, 0, 470); v.addColorStop(0, 'rgba(2,28,28,.7)'); v.addColorStop(1, 'rgba(2,28,28,0)'); g.fillStyle = v; g.fillRect(0, 0, W, 470); chamada(g, l, t, a, b + 9, 215); }
function raridade(g, t) { // da mais comum para a mais rara, cada vez mais devagar
  fundo(g, t, W / 2, 1010); const n = D.desce.length, ini = i => 0.25 + 2.45 * (i / (n - 1)) ** 1.25; let i = 0; while (i < n - 1 && t >= ini(i + 1)) i++; const fim = i === n - 1, q = t - ini(i);
  if (fim) { const r = g.createRadialGradient(W / 2, 1010, 150, W / 2, 1010, 900); r.addColorStop(0, `rgba(184,167,255,${0.6 * f(q, 0, 0.2)})`); r.addColorStop(1, 'rgba(184,167,255,0)'); g.fillStyle = r; g.fillRect(0, 0, W, H); }
  for (let j = Math.max(0, i - 4); j <= i; j++) { const d = t - ini(j), p = sai(f(d, 0, 0.26)), ang = (j === n - 1 ? 0 : ((j * 37) % 11 - 5) * 0.022) + (1 - p) * 0.5, esc = j === n - 1 ? 0.9 + 0.35 * (1 - p) : 0.86; g.save(); g.translate(W / 2 + (1 - p) * (j % 2 ? -900 : 900), 1010 + (1 - p) * 200); g.rotate(j % 2 ? -ang : ang); g.scale(esc, esc); g.shadowColor = 'rgba(0,0,0,.45)'; g.shadowBlur = 40; g.drawImage(D.desce[j][1], -450, -630); g.restore(); }
  chamada(g, ['Descubra quais são', 'raras de verdade'], t, 0, 99, 190); const c = D.desce[i][0]; g.save(); g.textAlign = 'center'; g.translate(W / 2, fim ? 1762 : 1790); const k = 1 + (fim ? 0.35 : 0.12) * (1 - f(q, 0, 0.2)); g.scale(k, k); g.fillStyle = fim ? '#8ff0e6' : '#fff'; g.font = `800 ${fim ? 210 : 180}px ${T}`; g.fillText(pct(c.platina.taxa), 0, 30); g.restore();
  if (fim && q > 0.2) { g.globalAlpha = f(q, 0.2, 0.5); g.textAlign = 'center'; g.fillStyle = '#d7efec'; g.font = `600 40px ${B}`; g.fillText('dos jogadores têm esta platina', W / 2, 1872); g.globalAlpha = 1; }
}
function numeros(g, t) { fundo(g, t, W / 2, 1000); chamada(g, ['Seus números', 'em um só lugar'], t, 0, 99, 250); NUMEROS.forEach(([n, un, r], i) => { const a = 0.3 + i * 0.28, p = f(t, a, a + 0.9); if (p <= 0) return; const y = 760 + i * 390, v = n * sai(p); linha(g, (n < 1 ? (100 - (100 - n) * sai(p)) : Math.round(v)).toLocaleString('pt-BR', { maximumFractionDigits: n < 1 ? 1 : 0, minimumFractionDigits: n < 1 ? 1 : 0 }) + un, W / 2, y, 290, 0.35 + p * 0.65); g.textAlign = 'center'; g.globalAlpha = p; g.fillStyle = '#8ff0e6'; g.font = `600 52px ${B}`; g.fillText(r, W / 2, y + 78); g.globalAlpha = 1; }); }
function partilha(g, t) {
  const x = D.tela; x.width = W; pintarVitrine(x.getContext('2d'), W, H, D.vitrine, 0.6 + t * 1.75); fundo(g, t, W / 2, 1150); const k = 0.75 * (0.8 + 0.2 * mola(f(t, 0, 0.8)));
  g.save(); g.translate(W / 2, 1165); g.scale(k, k); g.shadowColor = 'rgba(0,0,0,.6)'; g.shadowBlur = 80; g.shadowOffsetY = 30; g.fillStyle = '#021a19'; g.beginPath(); g.roundRect(-540, -960, 1080, 1920, 60); g.fill(); g.shadowColor = 'transparent'; g.clip(); g.drawImage(x, -540, -960); g.restore(); chamada(g, ['E compartilhe', 'com todo mundo'], t, 0.05, 9, 200);
}
export function desenhar(g, t) {
  g.setTransform(1, 0, 0, 1, 0, 0); g.globalAlpha = 1; g.globalCompositeOperation = 'source-over'; g.imageSmoothingQuality = 'high'; g.textBaseline = 'alphabetic';
  if (t < 4.7) abertura(g, t); else if (t < 10.1) { const i = Math.min(2, Math.floor((t - 4.7) / 1.8 + 1e-6)); viva(g, i, t - 4.7 - i * 1.8); } else if (t < 14.3) fone(g, t); else if (t < 19) raridade(g, t - 14.3); else if (t < 23.4) fone(g, t); else if (t < 26.2) numeros(g, t - 23.4); else if (t < 30) fone(g, t); else if (t < 34) partilha(g, t - 30); else final(g, t - 34, D, 'Marcas e capas pertencem às respectivas empresas.');
  for (const c of CORTES) { const p = f(t, c, c + 0.22); if (t >= c && p < 1) { g.fillStyle = `rgba(235,255,252,${0.6 * (1 - p)})`; g.fillRect(0, 0, W, H); } }
}
