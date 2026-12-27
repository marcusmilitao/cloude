// Desenha a frente, o verso e a capa de uma carta em 750 x 1050 unidades.
import { pintarCena, semente, sorteio } from './cenas.js';
import { NATIVAS, pintarAcao } from './elenco.js';
export const CW = 750, CH = 1050;
const T = 'Saira Extra Condensed, Arial Narrow, sans-serif', B = 'Saira, Arial, sans-serif';
export const NIVEIS = {
  ultra: { gemas: 4, nome: 'Ultrarrara', metal: ['#fff', '#b8a7ff', '#6fe3e1', '#ffe08a', '#ff8fb1', '#fff'], foil: 1 },
  muito: { gemas: 3, nome: 'Muito rara', metal: ['#fff3c4', '#d79a35', '#fff0b5', '#9c6420', '#f6cf73'], foil: 0.75 },
  rara: { gemas: 2, nome: 'Rara', metal: ['#f4fbff', '#8fb3c4', '#e7f3f8', '#567b8d', '#c6dce5'], foil: 0.55 },
  comum: { gemas: 1, nome: 'Comum', metal: ['#e3e6e6', '#8b9496', '#d3d9da', '#5d6769', '#aab3b5'], foil: 0.4 },
};
export const CORES_TROFEU = { platinum: '#d9ecf2', gold: '#f3c04b', silver: '#c3ccd1', bronze: '#cf8250' };
const num = (n, d = 0) => n.toLocaleString('pt-BR', { minimumFractionDigits: 0, maximumFractionDigits: d });
export const data = (ms, curto) => new Date(ms).toLocaleDateString('pt-BR', curto ? { day: '2-digit', month: '2-digit', year: '2-digit' } : { day: 'numeric', month: 'short', year: 'numeric' }).replace(/ de /g, ' ').replace('.', '');
export const pct = n => n == null ? '–' : num(n, 1) + '%';
export function horas(s) {
  if (!s) return '–';
  return s < 36000 ? `${Math.floor(s / 3600)}h${String(Math.floor(s % 3600 / 60)).padStart(2, '0')}` : num(Math.round(s / 3600)) + ' h';
}
export function duracao(c) {
  const h = Math.max(0, c.quando - c.inicio) / 36e5;
  if (h < 1) return 'menos de 1 h';
  if (h < 48) return Math.round(h) + ' h';
  return num(Math.round(h / 24)) + ' dias';
}
/** Fatos da jornada, calculados dos troféus do jogo base até a platina. */
export function marcos(c) {
  const t = c.trofeus.filter(x => x.q).sort((a, b) => a.q - b.q || (a.g === 'platinum') - (b.g === 'platinum'));
  const outros = t.filter(x => x.g !== 'platinum');
  const dias = new Map();
  t.forEach(x => { const d = new Date(x.q).toDateString(); dias.set(d, (dias.get(d) || 0) + 1); });
  const melhor = [...dias].sort((a, b) => b[1] - a[1])[0];
  return {
    ordem: t,
    primeiro: outros[0],
    ultimo: outros.at(-1),
    raro: outros.filter(x => x.r != null).sort((a, b) => a.r - b.r)[0],
    melhor: melhor && { dia: new Date(melhor[0]).getTime(), n: melhor[1] },
  };
}
export function tela(w, h) { const c = document.createElement('canvas'); c.width = Math.round(w); c.height = Math.round(h); return c; }

export function trofeu(g, x, y, s, cores) {
  g.save(); g.translate(x, y); g.scale(s / 100, s / 100);
  const f = g.createLinearGradient(-34, -40, 34, 40);
  cores.forEach((c, i) => f.addColorStop(i / Math.max(1, cores.length - 1), c));
  g.strokeStyle = f; g.fillStyle = f; g.lineWidth = 7;
  g.beginPath(); g.arc(-27, -24, 14, 0.5, 5.2); g.stroke();
  g.beginPath(); g.arc(27, -24, 14, -2.1, 2.7); g.stroke();
  caminhoTaca(g); g.fill();
  g.fillStyle = 'rgba(255,255,255,.45)';
  g.beginPath(); g.moveTo(-20, -39); g.lineTo(-10, -39); g.quadraticCurveTo(-11, -12, -4, 2); g.quadraticCurveTo(-19, -10, -20, -39); g.fill();
  g.restore();
}
function caminhoTaca(g) {
  g.beginPath();
  g.moveTo(-29, -45); g.lineTo(29, -45); g.bezierCurveTo(29, -8, 18, 4, 6, 10);
  g.lineTo(6, 24); g.quadraticCurveTo(20, 26, 22, 34); g.lineTo(28, 34); g.lineTo(28, 46); g.lineTo(-28, 46); g.lineTo(-28, 34);
  g.lineTo(-22, 34); g.quadraticCurveTo(-20, 26, -6, 24); g.lineTo(-6, 10); g.bezierCurveTo(-18, 4, -29, -8, -29, -45); g.closePath();
}
/** Taça vazia que enche até p (0 a 1). */
export function tacaEnchendo(g, x, y, s, p, onda) {
  g.save(); g.translate(x, y); g.scale(s / 100, s / 100);
  g.strokeStyle = 'rgba(230,244,248,.75)'; g.lineWidth = 2.4;
  g.beginPath(); g.arc(-27, -24, 14, 0.5, 5.2); g.stroke();
  g.beginPath(); g.arc(27, -24, 14, -2.1, 2.7); g.stroke();
  caminhoTaca(g); g.fillStyle = '#171b1d'; g.fill(); g.stroke();
  g.clip();
  const nivel = 46 - 92 * p, f = g.createLinearGradient(-30, 0, 30, 0);
  ['#8fb0bd', '#ffffff', '#b9d2dc', '#6f929f'].forEach((c, i) => f.addColorStop(i / 3, c));
  g.fillStyle = f; g.beginPath(); g.moveTo(-40, 60);
  for (let i = -40; i <= 40; i += 4) g.lineTo(i, nivel + Math.sin(i / 8 + onda) * 1.8 * (p < 1 ? 1 : 0));
  g.lineTo(40, 60); g.fill();
  g.restore();
}
function tema(arte, matiz) {
  const p = tela(24, 24), g = p.getContext('2d', { willReadFrequently: true });
  g.drawImage(arte, 0, 0, 24, 24);
  const d = g.getImageData(0, 0, 24, 24).data, peso = new Float32Array(24);
  for (let i = 0; i < d.length; i += 4) {
    const [r, v, b] = [d[i], d[i + 1], d[i + 2]], mx = Math.max(r, v, b), mn = Math.min(r, v, b), c = mx - mn;
    if (c < 18) continue;
    const h = mx === r ? ((v - b) / c + 6) % 6 : mx === v ? (b - r) / c + 2 : (r - v) / c + 4;
    peso[Math.floor(h * 4) % 24] += c * (0.4 + mx / 255);
  }
  const total = peso.reduce((a, b) => a + b, 0), m = peso.indexOf(Math.max(...peso)), h = matiz ?? (total ? m * 15 + 7 : 190), s = total ? 1 : 0.15;
  return { h, fundo: `hsl(${h} ${45 * s}% 9%)`, meio: `hsl(${h} ${48 * s}% 19%)`, vivo: `hsl(${h} ${85 * s}% 68%)`, brilho: `hsl(${h} ${75 * s}% 42%)` };
}
function linhas(g, texto, larg, max) {
  const saida = []; let atual = '';
  for (const p of texto.split(/\s+/)) {
    const t = atual ? atual + ' ' + p : p;
    if (g.measureText(t).width <= larg || !atual) atual = t; else { saida.push(atual); atual = p; }
  }
  if (atual) saida.push(atual);
  if (saida.length > max) { saida.length = max; saida[max - 1] = corta(g, saida[max - 1] + ' …', larg, true); }
  return saida.map(l => corta(g, l, larg));
}
function corta(g, t, larg, forca) {
  if (!forca && g.measureText(t).width <= larg) return t;
  t = t.replace(/ …$/, '');
  while (t && g.measureText(t + '…').width > larg) t = t.slice(0, -1);
  return t.trimEnd() + '…';
}
function titulo(g, nome, larg, max) {
  for (let s = max; ; s -= 4) {
    g.font = `800 ${s}px ${T}`;
    const l = linhas(g, nome, larg, 9);
    if (s <= 46) return { s, l: linhas(g, nome, larg, 2) };
    if (l.length <= 2 && l.every(x => !x.endsWith('…') && g.measureText(x).width <= larg)) return { s, l };
  }
}
function moldura(g, metal) {
  const f = g.createLinearGradient(0, 0, CW, CH);
  metal.forEach((c, i) => f.addColorStop(i / (metal.length - 1), c));
  g.fillStyle = f; g.beginPath(); g.roundRect(0, 0, CW, CH, 42); g.fill();
  g.strokeStyle = 'rgba(0,0,0,.35)'; g.lineWidth = 3; g.beginPath(); g.roundRect(21, 21, CW - 42, CH - 42, 26); g.stroke();
}
function desfocar(arte) { const p = tela(66, 88), m = tela(264, 352), g = p.getContext('2d'), h = m.getContext('2d'); g.imageSmoothingQuality = h.imageSmoothingQuality = 'high'; cobrir(g, arte, 0, 0, 66, 88); h.drawImage(p, 0, 0, 264, 352); return m; }
export function cobrir(g, im, x, y, w, h) {
  const iw = im.naturalWidth || im.width, ih = im.naturalHeight || im.height, k = Math.max(w / iw, h / ih);
  g.drawImage(im, (iw - w / k) / 2, (ih - h / k) * 0.3, w / k, h / k, x, y, w, h);
}
const carregar = url => typeof url !== 'string' ? url : new Promise(ok => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => ok(null); i.src = url; });

const memoria = new Map();
/** Carrega as imagens e devolve as três faces na largura pedida. */
export async function faces(c, larg) {
  const chave = c.id + '|' + larg + '|' + c.n + '|' + (c.capa || '');
  if (memoria.has(chave)) { const v = memoria.get(chave); memoria.delete(chave); memoria.set(chave, v); return v; }
  await fontes;
  const [arteUrl, icone] = await Promise.all([c.arte ? carregar(c.arte) : null, c.icone ? carregar(c.icone) : null]);
  const arte = arteUrl || (NATIVAS[c.cena] ? pintarAcao(c.cena) : pintarCena(c.cena, semente(c.jogo))), cor = tema(arte, arteUrl ? undefined : NATIVAS[c.cena]?.matiz), k = larg / CW;
  const nova = pinta => { const t = tela(CW * k, CH * k), g = t.getContext('2d'); g.scale(k, k); g.imageSmoothingQuality = 'high'; pinta(g); return t; };
  const v = { arte, get borrada() { return this._b ||= desfocar(arte); }, cor, nivel: NIVEIS[c.nivel], frente: nova(g => frente(g, c, arte, icone, cor)), get vazada() { return this._v ||= nova(g => frente(g, c, arte, icone, cor, true)); }, verso: nova(g => verso(g, c, cor)), capa: nova(g => capa(g, c, cor)) };
  memoria.set(chave, v);
  if (memoria.size > 6) memoria.delete(memoria.keys().next().value);
  return v;
}
export const esquecer = () => memoria.clear();
const fontes = Promise.all([`800 40px "Saira Extra Condensed"`, `600 40px "Saira Extra Condensed"`, '400 20px Saira', '600 20px Saira'].map(f => document.fonts.load(f))).catch(() => {});

/** Faixa com a raridade da platina. `acesas` é quantas gemas já brilham. */
export function faixaRaridade(g, c, acesas, texto = 1) {
  const n = NIVEIS[c.nivel], t = c.platina.taxa, em = t > 0 ? Math.round(100 / t) : 0;
  const f = g.createLinearGradient(22, 758, 728, 858);
  n.metal.forEach((k, i) => f.addColorStop(i / (n.metal.length - 1), k));
  g.save();
  g.fillStyle = 'rgba(0,0,0,.45)'; g.fillRect(22, 758, 706, 106);
  g.globalAlpha = texto; g.fillStyle = f; g.fillRect(22, 758, 706, 106);
  g.fillStyle = 'rgba(255,255,255,.35)'; g.fillRect(22, 758, 706, 3);
  g.fillStyle = '#10151a'; g.font = `800 62px ${T}`; g.fillText(n.nome, 52, 815);
  g.font = `600 21px ${B}`; g.fillText(t == null ? 'a Sony não informou a porcentagem' : em > 2 ? `1 em cada ${em.toLocaleString('pt-BR')} jogadores tem esta platina` : 'dos jogadores têm esta platina', 52, 847);
  g.textAlign = 'right'; g.font = `800 84px ${T}`; g.fillText(pct(t), 698, 840); g.textAlign = 'left';
  g.font = `800 62px ${T}`; const x0 = 52 + g.measureText(n.nome).width + 34;
  g.globalAlpha = 1;
  for (let i = 0; i < 4; i++) gema(g, x0 + i * 36, 795, 17, i < acesas);
  g.restore();
}
export function gema(g, x, y, s, acesa) {
  g.save(); g.translate(x, y); g.beginPath(); g.moveTo(0, -s); g.lineTo(s * 0.78, 0); g.lineTo(0, s); g.lineTo(-s * 0.78, 0); g.closePath();
  g.fillStyle = acesa ? '#10151a' : 'rgba(16,21,26,.16)'; g.fill();
  if (acesa) { g.fillStyle = '#fff'; g.beginPath(); g.moveTo(0, -s * 0.62); g.lineTo(s * 0.45, 0); g.lineTo(0, 0); g.fill(); g.fillStyle = 'rgba(255,255,255,.45)'; g.beginPath(); g.moveTo(0, -s * 0.62); g.lineTo(-s * 0.45, 0); g.lineTo(0, 0); g.fill(); }
  g.restore();
}
/** `vazada`: sem arte e sem faixa, para a cena viva aparecer por trás. */
function frente(g, c, arte, icone, cor, vazada) {
  const n = NIVEIS[c.nivel];
  moldura(g, n.metal);
  g.save(); g.beginPath(); g.roundRect(22, 22, CW - 44, CH - 44, 25); g.clip();
  if (vazada) { g.clearRect(0, 0, CW, CH); g.fillStyle = cor.fundo; g.fillRect(0, 672, CW, CH); }
  else { g.fillStyle = cor.fundo; g.fillRect(0, 0, CW, CH); cobrir(g, arte, 22, 22, 706, 650); }
  let f = g.createLinearGradient(0, vazada ? 490 : 440, 0, 674);
  f.addColorStop(0, 'transparent'); f.addColorStop(1, cor.fundo);
  g.fillStyle = f; g.fillRect(0, 380, CW, 296);
  f = g.createLinearGradient(0, 22, 0, 150); f.addColorStop(0, 'rgba(0,0,0,.6)'); f.addColorStop(1, 'transparent');
  g.fillStyle = f; g.fillRect(0, 0, CW, 150);
  // Topo
  g.textBaseline = 'alphabetic'; g.fillStyle = '#fff';
  g.font = `600 30px ${B}`; g.fillText(c.plataforma, 52, 78);
  g.textAlign = 'right'; g.font = `800 46px ${T}`; g.fillText(`Platina ${c.n}`, 698, 82); g.textAlign = 'left';
  // Título
  const t = titulo(g, c.jogo, 630, 98);
  let y = 690 - (t.l.length - 1) * t.s * 0.92;
  // Medalhão com o ícone da platina
  const my = y - t.s * 0.8 - 92;
  g.save(); g.shadowColor = 'rgba(0,0,0,.5)'; g.shadowBlur = 24; g.shadowOffsetY = 8;
  f = g.createLinearGradient(52, my - 75, 202, my + 75); n.metal.forEach((k, i) => f.addColorStop(i / (n.metal.length - 1), k));
  g.fillStyle = f; g.beginPath(); g.arc(127, my, 77, 0, 7); g.fill(); g.restore();
  g.save(); g.beginPath(); g.arc(127, my, 67, 0, 7); g.clip(); g.fillStyle = cor.meio; g.fillRect(50, my - 80, 160, 160);
  if (icone) cobrir(g, icone, 60, my - 67, 134, 134); else trofeu(g, 127, my, 96, ['#fff', '#b5d0da', '#f2fbff', '#6f95a3']);
  g.restore();
  g.save(); g.shadowColor = 'rgba(0,0,0,.6)'; g.shadowBlur = 14; g.fillStyle = '#fff'; g.font = `800 ${t.s}px ${T}`;
  for (const l of t.l) { g.fillText(l, 52, y); y += t.s * 0.92; }
  g.restore();
  g.fillStyle = cor.vivo; g.font = `600 27px ${B}`; g.fillText(corta(g, c.platina.nome, 640), 52, 736);
  if (!vazada) faixaRaridade(g, c, n.gemas);
  // Números
  [[horas(c.segundos), c.segundos ? 'de jogo' : 'sem tempo na Sony'], [duracao(c), 'até a platina']].forEach(([v, r], i) => {
    const x = 52 + i * 300;
    let s = 58; do g.font = `800 ${s}px ${T}`; while (g.measureText(v).width > 170 && (s -= 3) > 30);
    g.fillStyle = '#fff'; g.fillText(v, x, 920); const w = g.measureText(v).width;
    g.fillStyle = 'rgba(255,255,255,.8)'; g.font = `400 22px ${B}`; g.fillText(corta(g, r, 276 - w), x + w + 12, 920);
  });
  // Rodapé
  g.fillStyle = cor.meio; g.fillRect(0, 946, CW, 100);
  let x = 52;
  for (const k of ['gold', 'silver', 'bronze']) {
    const q = c.trofeus.filter(z => z.g === k && z.q).length;
    trofeu(g, x + 17, 986, 44, [CORES_TROFEU[k], CORES_TROFEU[k]]);
    g.fillStyle = '#fff'; g.font = `800 40px ${T}`; g.fillText(q, x + 44, 1000); x += 62 + g.measureText(String(q)).width;
  }
  g.textAlign = 'right'; g.fillStyle = '#fff'; g.font = `600 25px ${B}`; g.fillText(data(c.quando), 698, 996); g.textAlign = 'left';
  g.restore();
}

function verso(g, c, cor) {
  const n = NIVEIS[c.nivel], m = marcos(c);
  moldura(g, n.metal);
  g.save(); g.beginPath(); g.roundRect(22, 22, CW - 44, CH - 44, 25); g.clip();
  const f = g.createLinearGradient(0, 0, 0, CH); f.addColorStop(0, cor.meio); f.addColorStop(1, cor.fundo);
  g.fillStyle = f; g.fillRect(0, 0, CW, CH);
  g.fillStyle = '#fff'; const t = titulo(g, c.jogo, 640, 62);
  g.font = `800 ${t.s}px ${T}`; let y = 96; for (const l of t.l) { g.fillText(l, 52, y); y += t.s * 0.95; }
  // Por que platinou
  g.font = `400 24px ${B}`; g.fillStyle = 'rgba(255,255,255,.88)';
  for (const l of linhas(g, c.platina.detalhe || 'Todos os troféus do jogo base conquistados.', 640, 3)) { g.fillText(l, 52, y - 6); y += 33; }
  // Curva dos troféus
  const topo = y + 34, base = 520, x0 = 52, x1 = 690, vao = Math.max(1, c.quando - c.inicio), N = m.ordem.length;
  const px = q => x0 + (x1 - x0) * Math.min(1, Math.max(0, (q - c.inicio) / vao)), py = i => base - (base - topo) * (i / N);
  g.beginPath(); g.moveTo(x0, base); m.ordem.forEach((z, i) => { g.lineTo(px(z.q), py(i)); g.lineTo(px(z.q), py(i + 1)); }); g.lineTo(x1, base); g.closePath();
  g.globalAlpha = 0.45; g.fillStyle = cor.brilho; g.fill(); g.globalAlpha = 1;
  g.fillStyle = 'rgba(255,255,255,.4)'; g.fillRect(x0, base, x1 - x0, 2);
  m.ordem.forEach((z, i) => { if (z.g === 'platinum') return; g.fillStyle = CORES_TROFEU[z.g]; g.beginPath(); g.arc(px(z.q), py(i + 1), z.g === 'gold' ? 8 : 6, 0, 7); g.fill(); });
  trofeu(g, x1 - 6, topo - 6, 54, ['#fff', '#b5d0da', '#f2fbff', '#6f95a3']);
  g.fillStyle = 'rgba(255,255,255,.8)'; g.font = `400 21px ${B}`; g.fillText(data(c.inicio), x0, base + 32);
  g.textAlign = 'center'; g.fillText(`${N} troféus em ${duracao(c)}`, CW / 2, base + 32);
  g.textAlign = 'right'; g.fillText(data(c.quando), x1 + 8, base + 32); g.textAlign = 'left';
  // Marcos
  const itens = [
    m.primeiro && ['Primeiro troféu', m.primeiro.n, data(m.primeiro.q, 1), m.primeiro.g],
    m.raro && ['O mais raro', m.raro.n, pct(m.raro.r), m.raro.g],
    m.ultimo && ['O último antes da platina', m.ultimo.n, data(m.ultimo.q, 1), m.ultimo.g],
    m.melhor && ['Melhor dia', `${m.melhor.n} ${m.melhor.n > 1 ? 'troféus' : 'troféu'} de uma vez`.replace(' de uma vez', ' no mesmo dia'), data(m.melhor.dia, 1), 'platinum'],
  ].filter(Boolean);
  itens.forEach(([r, v, d, k], i) => {
    const Y = 600 + i * 105;
    g.fillStyle = 'rgba(255,255,255,.18)'; g.fillRect(52, Y - 16, 646, 2);
    trofeu(g, 78, Y + 38, 56, [CORES_TROFEU[k], CORES_TROFEU[k]]);
    g.fillStyle = 'rgba(255,255,255,.76)'; g.font = `400 21px ${B}`; g.fillText(r, 124, Y + 22);
    g.font = `800 40px ${T}`; const w = g.measureText(d).width; g.fillStyle = cor.vivo; g.textAlign = 'right'; g.fillText(d, 698, Y + 58); g.textAlign = 'left';
    g.font = `600 27px ${B}`; g.fillStyle = '#fff'; g.fillText(corta(g, v, 556 - w), 124, Y + 57);
  });
  g.restore();
}

function capa(g, c, cor) {
  const n = NIVEIS[c.nivel], r = sorteio(7);
  moldura(g, n.metal);
  g.save(); g.beginPath(); g.roundRect(22, 22, CW - 44, CH - 44, 25); g.clip();
  g.fillStyle = cor.fundo; g.fillRect(0, 0, CW, CH);
  g.translate(CW / 2, CH / 2);
  for (let i = 0; i < 48; i++) { g.rotate(Math.PI / 24); g.fillStyle = i % 2 ? cor.meio : cor.fundo; g.beginPath(); g.moveTo(0, 0); g.lineTo(-44, 760); g.lineTo(44, 760); g.fill(); }
  g.strokeStyle = n.metal[1]; g.lineWidth = 6;
  for (const R of [215, 240, 330]) { g.beginPath(); g.arc(0, 0, R, 0, 7); g.stroke(); }
  g.fillStyle = cor.fundo; g.beginPath(); g.arc(0, 0, 212, 0, 7); g.fill();
  for (let i = 0; i < 24; i++) { g.rotate(Math.PI / 12); g.fillStyle = n.metal[i % n.metal.length]; g.beginPath(); g.moveTo(0, -272); g.lineTo(13, -285); g.lineTo(0, -298); g.lineTo(-13, -285); g.fill(); }
  trofeu(g, 0, 0, 300, ['#fff', '#b5d0da', '#f2fbff', '#6f95a3', '#dbeef5']);
  g.restore();
}
