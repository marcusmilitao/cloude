// Animações da carta. Cada quadro depende só de t (0 a 1): o que se vê na tela é o que vai para o GIF.
import { CW, CH, tela, trofeu, tacaEnchendo, marcos, data, CORES_TROFEU } from './carta.js';
import { sorteio } from './cenas.js';
export const MODOS = {
  revelacao: { nome: 'Revelação', s: 4.6 },
  holo: { nome: 'Holográfica', s: 3.2 },
  jornada: { nome: 'Jornada', s: 5.6 },
};
const TAU = Math.PI * 2;
export const lim = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
export const fase = (t, a, b) => lim((t - a) / (b - a));
export const sai = x => 1 - (1 - x) ** 3;
const mola = x => x >= 1 ? 1 : 1 - Math.exp(-6 * x) * Math.cos(11 * x);

let rascunho;
/** Copia a face e passa o brilho holográfico por cima. */
export function comBrilho(face, nivel, p, forca = 1) {
  if (!rascunho || rascunho.width !== face.width) rascunho = tela(face.width, face.height);
  const g = rascunho.getContext('2d'), k = face.width / CW;
  g.setTransform(1, 0, 0, 1, 0, 0); g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
  g.clearRect(0, 0, face.width, face.height); g.drawImage(face, 0, 0);
  if (!forca) return rascunho;
  g.save(); g.scale(k, k); g.beginPath(); g.roundRect(0, 0, CW, CH, 42); g.clip();
  const x = -900 + p * 2500;
  let f = g.createLinearGradient(x - 420, 0, x + 420, 420);
  const cores = nivel.foil > 0.7 ? ['255,90,140', '255,205,90', '110,255,190', '90,180,255', '190,120,255'] : ['190,225,240', '255,255,255', '255,255,255', '255,255,255', '190,225,240'];
  f.addColorStop(0, `rgba(${cores[0]},0)`);
  cores.forEach((c, i) => f.addColorStop(0.18 + i * 0.16, `rgba(${c},${0.42 * nivel.foil * forca})`));
  f.addColorStop(1, `rgba(${cores[4]},0)`);
  g.globalCompositeOperation = 'screen'; g.fillStyle = f; g.fillRect(0, 0, CW, CH);
  f = g.createLinearGradient(x - 60, 0, x + 60, 60);
  f.addColorStop(0, 'rgba(255,255,255,0)'); f.addColorStop(0.5, `rgba(255,255,255,${0.5 * forca})`); f.addColorStop(1, 'rgba(255,255,255,0)');
  g.fillStyle = f; g.fillRect(0, 0, CW, CH);
  g.restore();
  return rascunho;
}
/** Desenha a imagem girada no eixo vertical, com perspectiva, em faixas. */
export function girar(g, im, cx, cy, h, ang) {
  const w = h * CW / CH, cos = Math.cos(ang), sen = Math.sin(ang);
  if (Math.abs(cos) < 0.015) return;
  if (Math.abs(sen) < 0.004) { g.drawImage(im, cx - w / 2, cy - h / 2, w, h); return; }
  const N = Math.min(200, Math.max(64, Math.round(w / 3))), foco = h * 2.6, pt = u => { const s = foco / (foco + u * w * sen); return [cx + u * w * cos * s, s]; };
  for (let i = 0; i < N; i++) {
    const [xa, sa] = pt(i / N - 0.5), [xb, sb] = pt((i + 1) / N - 0.5), s = (sa + sb) / 2;
    g.drawImage(im, i * im.width / N, 0, im.width / N, im.height, Math.min(xa, xb) - 0.35, cy - h * s / 2, Math.abs(xb - xa) + 0.7, h * s);
  }
}
function carta(g, F, face, cx, cy, h, ang, brilho, forca) {
  ang = ((ang + Math.PI) % TAU + TAU) % TAU - Math.PI;
  const costas = Math.cos(ang) < 0;
  const im = comBrilho(costas ? face.tras : face.frente, F.nivel, brilho, forca);
  g.save(); g.globalAlpha *= 0.4; g.fillStyle = '#000';
  g.beginPath(); g.ellipse(cx, cy + h * 0.535, h * 0.33 * Math.max(0.15, Math.abs(Math.cos(ang))), h * 0.018, 0, 0, TAU); g.fill(); g.restore();
  girar(g, im, cx, cy, h, costas ? ang + Math.PI : ang);
}
export function fundo(g, W, H, F, giro, luz) {
  g.fillStyle = F.cor.fundo; g.fillRect(0, 0, W, H);
  g.save(); g.translate(W / 2, H / 2); g.rotate(giro); g.fillStyle = F.cor.meio;
  for (let i = 0; i < 14; i++) { g.rotate(TAU / 14); g.beginPath(); g.moveTo(0, 0); g.lineTo(-W * 0.13, H); g.lineTo(W * 0.13, H); g.fill(); }
  g.restore();
  const f = g.createRadialGradient(W / 2, H / 2, 0, W / 2, H / 2, H * 0.62);
  f.addColorStop(0, F.cor.brilho); f.addColorStop(1, 'transparent');
  g.save(); g.globalAlpha = luz; g.fillStyle = f; g.fillRect(0, 0, W, H); g.restore();
}
export function faiscas(g, W, H, t, n, F, seed) {
  const r = sorteio(seed);
  for (let i = 0; i < n; i++) {
    const x = r() * W, y = r() * H, a = Math.sin(TAU * (t * (1 + Math.floor(r() * 2)) + r())), s = Math.max(0, a) * W * (0.008 + r() * 0.014);
    if (s < 0.6) continue;
    g.fillStyle = i % 3 ? '#fff' : F.cor.vivo;
    g.beginPath(); g.moveTo(x, y - s); g.quadraticCurveTo(x, y, x + s, y); g.quadraticCurveTo(x, y, x, y + s); g.quadraticCurveTo(x, y, x - s, y); g.quadraticCurveTo(x, y, x, y - s); g.fill();
  }
}
export function explosao(g, W, H, p, F, seed) {
  if (p <= 0 || p >= 1) return;
  const r = sorteio(seed), e = sai(p), cores = [...F.nivel.metal, F.cor.vivo];
  g.save(); g.translate(W / 2, H / 2);
  g.globalAlpha = (1 - p) ** 2; g.strokeStyle = '#fff'; g.lineWidth = W * 0.03 * (1 - p);
  g.beginPath(); g.arc(0, 0, W * 0.9 * e, 0, TAU); g.stroke();
  g.globalAlpha = 1 - p;
  for (let i = 0; i < 90; i++) {
    const a = r() * TAU, d = W * (0.25 + r() * 0.75) * e, s = W * (0.006 + r() * 0.014) * (1 - p * 0.5);
    g.save(); g.translate(Math.cos(a) * d, Math.sin(a) * d + H * 0.25 * p * p); g.rotate(a + p * 9 * (r() - 0.5));
    g.fillStyle = cores[i % cores.length]; g.fillRect(-s, -s / 2, s * 2.2, s); g.restore();
  }
  g.restore();
}
export function clarao(g, W, H, a) { if (a > 0) { g.save(); g.globalAlpha = lim(a); g.fillStyle = '#fff'; g.fillRect(0, 0, W, H); g.restore(); } }

export function quadro(g, W, H, F, c, modo, t) {
  g.save(); g.imageSmoothingQuality = 'high';
  const cx = W / 2, cy = H / 2, alt = Math.min(H * 0.86, W * 0.84 * CH / CW);
  if (modo === 'holo') {
    const a = Math.sin(TAU * t);
    fundo(g, W, H, F, t * TAU / 14, 0.65);
    faiscas(g, W, H, t, 22, F, 5);
    carta(g, F, { frente: F.frente, tras: F.verso }, cx, cy + Math.cos(TAU * t) * H * 0.006, alt, a * 0.42, (Math.sin(TAU * t - 0.6) + 1) / 2, 1);
  } else if (modo === 'revelacao') {
    const sobe = sai(fase(t, 0, 0.1)), tremor = fase(t, 0.08, 0.2) * (t < 0.2 ? 1 : 0), giro = sai(fase(t, 0.2, 0.44)), vira = fase(t, 0.68, 0.94);
    const verso = vira > 0 && vira < 1 ? (sai(fase(vira, 0, 0.28)) - 0) * Math.PI + sai(fase(vira, 0.72, 1)) * Math.PI : 0;
    fundo(g, W, H, F, t * TAU / 14, 0.25 + 0.6 * fase(t, 0.18, 0.4));
    explosao(g, W, H, fase(t, 0.36, 0.66), F, 11);
    const mostra = giro < 0.8 ? F.capa : F.frente;
    const ang = t < 0.2 ? Math.sin(t * 190) * 0.07 * tremor : (1 - giro) * -TAU * 2.5 + verso;
    const faces = t < 0.2 ? { frente: F.capa, tras: F.capa } : t < 0.44 ? { frente: mostra, tras: F.capa } : { frente: F.frente, tras: F.verso };
    carta(g, F, faces, cx + Math.sin(t * 260) * W * 0.006 * tremor, cy + (1 - sobe) * H, alt * (1 + 0.06 * Math.sin(Math.PI * fase(t, 0.2, 0.5))), ang, fase(t, 0.44, 0.66), t > 0.44 && t < 0.66 ? 1 : 0);
    clarao(g, W, H, 0.85 * (1 - Math.abs(t - 0.355) / 0.035));
    if (t > 0.44) faiscas(g, W, H, t * 2, 16, F, 9);
  } else {
    const m = F.marcos ||= marcos(c), N = m.ordem.length, p = fase(t, 0.02, 0.5), corte = 0.55;
    fundo(g, W, H, F, t * TAU / 14, 0.2 + 0.5 * p);
    if (t < corte) {
      const feito = p * N, s = W * 0.62;
      m.ordem.forEach((z, i) => {
        const q = (feito - i) / (N * 0.16) + 1;
        if (q <= 0 || q >= 1 || z.g === 'platinum') return;
        const r = sorteio(i + 31), a = r() * TAU, d = W * 0.75 * (1 - q * q);
        trofeu(g, cx + Math.cos(a) * d, H * 0.42 + Math.sin(a) * d, W * 0.095 * (1.1 - q * 0.6), [CORES_TROFEU[z.g], '#fff', CORES_TROFEU[z.g]]);
      });
      const cheio = sai(fase(t, 0.49, corte)), bate = 1 + 0.12 * Math.sin(Math.PI * cheio);
      tacaEnchendo(g, cx, H * 0.42, s * bate, p, t * 60);
      const i = Math.min(N, Math.floor(feito)), z = m.ordem[Math.max(0, i - 1)];
      g.textAlign = 'center'; g.fillStyle = '#fff';
      g.font = `800 ${W * 0.17}px "Saira Extra Condensed", sans-serif`; g.fillText(`${i} de ${N}`, cx, H * 0.82);
      g.font = `400 ${W * 0.045}px Saira, sans-serif`; g.fillStyle = F.cor.vivo; if (z) g.fillText(data(z.q), cx, H * 0.88);
    } else {
      const e = mola(fase(t, corte, 0.74)), balanco = Math.sin(fase(t, 0.7, 1) * TAU) * 0.3;
      explosao(g, W, H, fase(t, corte, 0.86), F, 23);
      carta(g, F, { frente: F.frente, tras: F.verso }, cx, cy, alt * Math.max(0.05, e), balanco, fase(t, 0.68, 0.96), 1);
      faiscas(g, W, H, t * 2, 16, F, 9);
    }
    clarao(g, W, H, 1 - Math.abs(t - corte) / 0.035);
  }
  g.restore();
}
/** Um instante bonito para quando a animação está parada. */
export const repouso = { foto: 0, acao: 0.985, revelacao: 0.6, holo: 0.08, jornada: 0.97 };
