import { Muxer, ArrayBufferTarget } from './lib/mp4-muxer.js';
import { faces, tela } from './carta.js';
import { pintar, duracao } from './epico.js';
const FPS = 30, W = 720, H = 960;
// H.264 abre em qualquer celular; os outros são reserva para navegadores sem ele.
const CODECS = [['avc1.4d0028', 'avc'], ['avc1.42e028', 'avc'], ['avc1.42001f', 'avc'], ['vp09.00.31.08', 'vp9']];
let achado;
export const podeVideo = () => achado ||= (async () => {
  if (!self.VideoEncoder) return null;
  for (const [codec, mux] of CODECS) { const config = { codec, width: W, height: H, bitrate: 7e6, framerate: FPS, ...(mux === 'avc' ? { avc: { format: 'avc' } } : {}) }; try { if ((await VideoEncoder.isConfigSupported(config)).supported) return { config, mux }; } catch { /* tenta o próximo */ } }
  return null;
})();
export async function gerarVideo(c, modo, anda, sinal) { const F = await faces(c, 900); return gravarVideo(W, H, duracao(c, modo), (g, p) => pintar(g, W, H, F, c, modo, p), anda, sinal); }
/** Grava um MP4 de `W` por `H`; `pinta(g, p)` desenha o instante p, de 0 a 1. */
export async function gravarVideo(W, H, segundos, pinta, anda, sinal) {
  const { config: base, mux } = await podeVideo(), config = { ...base, width: W, height: H }, cv = tela(W, H), g = cv.getContext('2d'), n = Math.round(segundos * FPS);
  const alvo = new ArrayBufferTarget(), arquivo = new Muxer({ target: alvo, video: { codec: mux, width: W, height: H, frameRate: FPS }, fastStart: 'in-memory' });
  let falha; const e = new VideoEncoder({ output: (p, m) => arquivo.addVideoChunk(p, m), error: x => { falha = x; } });
  try {
    e.configure(config);
    for (let i = 0; i < n; i++) {
      if (sinal?.aborted) throw new DOMException('Cancelado', 'AbortError');
      if (falha) throw falha;
      pinta(g, i / n);
      const q = new VideoFrame(cv, { timestamp: Math.round(i * 1e6 / FPS), duration: Math.round(1e6 / FPS) }); e.encode(q, { keyFrame: i % 60 === 0 }); q.close();
      while (e.encodeQueueSize > 6 && !falha) await new Promise(r => setTimeout(r, 4));
      anda?.((i + 1) / n); if (i % 3 === 0) await new Promise(r => setTimeout(r));
    }
    await e.flush(); if (falha) throw falha;
    arquivo.finalize(); return new Blob([alvo.buffer], { type: 'video/mp4' });
  } finally { if (e.state !== 'closed') e.close(); }
}
