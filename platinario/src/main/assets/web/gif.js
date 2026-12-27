import { GIFEncoder, quantize, nearestColorIndex } from './lib/gifenc.js';
import { faces, tela } from './carta.js';
import { pintar, duracao } from './epico.js';
const respira = () => new Promise(r => setTimeout(r));
const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5].map(v => (v - 7.5) * 0.75);
const VAZIO = 255;

/** Gera o GIF; `anda` recebe de 0 a 1 e `sinal` permite cancelar. */
export async function gerarGif(c, modo, W, anda, sinal) {
  const H = Math.round(W * 4 / 3), F = await faces(c, Math.min(750, Math.round(W * 1.1)));
  const t = tela(W, H), g = t.getContext('2d', { willReadFrequently: true }), FPS = modo === 'acao' || modo === 'foto' ? 12.5 : 20, n = Math.round(duracao(c, modo) * FPS);
  const ler = i => { pintar(g, W, H, F, c, modo, i / n); return g.getImageData(0, 0, W, H).data; };
  // Uma paleta única evita que as cores pisquem entre quadros.
  const amostras = [0.05, 0.3, 0.46, 0.6, 0.72, 0.8, 0.9, 0.97], passo = 5, por = Math.floor(W * H / passo), mix = new Uint8Array(amostras.length * por * 4);
  for (let a = 0; a < amostras.length; a++) {
    const d = ler(Math.floor(amostras[a] * n));
    for (let i = 0; i < por; i++) for (let k = 0; k < 4; k++) mix[(a * por + i) * 4 + k] = d[i * passo * 4 + k];
    await respira();
  }
  const paleta = quantize(mix, 255, { format: 'rgb565' }).slice(0, 255);
  while (paleta.length < 256) paleta.push([0, 0, 0]);
  const util = paleta.slice(0, 255), perto = new Int16Array(65536).fill(-1), gif = GIFEncoder();
  let antes = null;
  for (let q = 0; q < n; q++) {
    if (sinal?.aborted) throw new DOMException('Cancelado', 'AbortError');
    const d = ler(q), agora = new Uint8Array(W * H), saida = new Uint8Array(W * H);
    for (let i = 0, j = 0; i < agora.length; i++, j += 4) {
      const b = BAYER[(((i / W) | 0) & 3) * 4 + ((i % W) & 3)];
      const R = Math.max(0, Math.min(255, d[j] + b)), G = Math.max(0, Math.min(255, d[j + 1] + b)), B = Math.max(0, Math.min(255, d[j + 2] + b));
      const k = ((R >> 3) << 11) | ((G >> 2) << 5) | (B >> 3);
      let v = perto[k];
      if (v < 0) v = perto[k] = nearestColorIndex(util, [R, G, B]);
      agora[i] = v; saida[i] = antes && antes[i] === v ? VAZIO : v;
    }
    gif.writeFrame(saida, W, H, { palette: q ? undefined : paleta, delay: 1000 / FPS, transparent: q > 0, transparentIndex: VAZIO, dispose: 1, repeat: 0 });
    antes = agora;
    anda?.((q + 1) / n);
    await respira();
  }
  gif.finish();
  return new Blob([gif.bytes()], { type: 'image/gif' });
}
export async function gerarPng(c, lado) {
  const F = await faces(c, 1000), m = 0;
  const t = lado === 'ambos' ? tela(F.frente.width * 2 + 60, F.frente.height) : tela(F.frente.width + m, F.frente.height), g = t.getContext('2d');
  if (lado !== 'verso') g.drawImage(F.frente, 0, 0);
  if (lado !== 'frente') g.drawImage(F.verso, t.width - F.verso.width, 0);
  return new Promise((ok, nao) => t.toBlob(b => b ? ok(b) : nao(new Error('imagem vazia')), 'image/png'));
}
