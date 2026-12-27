// Cena de ação feita com um vídeo ou print da própria pessoa. Só os quadros usados ficam guardados, no aparelho.
import { L, A, chave, tempoPadrao, treme, FIM } from './acao.js';
import { tela } from './carta.js';
import { sorteio } from './cenas.js';
const GOLPE = 2.66, DEPOIS = 0.6, FPS = 15, W = 540, H = 720;
const banco = () => new Promise((ok, nao) => { const r = indexedDB.open('platinario', 1); r.onupgradeneeded = () => r.result.createObjectStore('clipes'); r.onsuccess = () => ok(r.result); r.onerror = () => nao(r.error); });
export const usar = async (tipo, f) => { const b = await banco(); try { return await new Promise((ok, nao) => { const t = b.transaction('clipes', tipo), q = f(t.objectStore('clipes')); t.oncomplete = () => ok(q?.result); t.onerror = t.onabort = () => nao(t.error); }); } finally { b.close(); } };
const evento = (alvo, nome, ms = 12000) => new Promise((ok, nao) => { const fim = f => { clearTimeout(r); alvo.removeEventListener(nome, sim); alvo.removeEventListener('error', ruim); f(); }, sim = () => fim(ok), ruim = () => fim(() => nao(new Error('vídeo'))), r = setTimeout(ruim, ms); alvo.addEventListener(nome, sim); alvo.addEventListener('error', ruim); });

/** Abre o arquivo escolhido. `golpe` é o segundo do impacto e `lado` vai de 0 (esquerda) a 1 (direita). */
export async function abrirArquivo(arquivo) {
  const url = URL.createObjectURL(arquivo);
  try {
    if (!arquivo.type.startsWith('video/')) try { return { foto: await createImageBitmap(arquivo), url, duracao: 0, golpe: 0, lado: 0.5, altura: 0.5, zoom: 1 }; } catch { /* pode ser vídeo sem tipo */ }
    const v = document.createElement('video'); v.muted = true; v.playsInline = true; v.preload = 'auto'; const pronto = evento(v, 'loadeddata'); v.src = url; v.load(); await pronto;
    if (!v.videoWidth) throw new Error('vídeo');
    if (!isFinite(v.duration)) { const q = evento(v, 'seeked'); v.currentTime = 1e6; await q; }
    const d = isFinite(v.duration) ? v.duration : v.currentTime; return { video: v, url, duracao: d, golpe: Math.min(d, Math.max(GOLPE, d / 2)), lado: 0.5, altura: 0.5, zoom: 1 };
  } catch (e) { URL.revokeObjectURL(url); throw e; }
}
export function soltar(a) { if (!a) return; if (a.video) { a.video.removeAttribute('src'); a.video.load(); } URL.revokeObjectURL(a.url); }

/** Leva o vídeo até o segundo `s` e devolve o elemento pronto para desenhar. */
export async function quadroEm(a, s) { const v = a.video, t = Math.min(Math.max(0, a.duracao - 0.05), Math.max(0, s)); if (Math.abs(v.currentTime - t) > 0.001) { const q = evento(v, 'seeked'); v.currentTime = t; await q; } return v; }

/** Pinta em `g` o recorte escolhido do quadro atual. */
export function recorte(g, a, w, h) {
  const f = a.video || a.foto, iw = f.videoWidth || f.width, ih = f.videoHeight || f.height, k = Math.max(w / iw, h / ih) * a.zoom, sw = w / k, sh = h / k;
  g.imageSmoothingQuality = 'high'; g.drawImage(f, (iw - sw) * a.lado, (ih - sh) * a.altura, sw, sh, 0, 0, w, h);
}

/** Extrai os quadros em volta do golpe. */
export async function extrair(a, anda, sinal) {
  const quadros = [];
  const n = a.video ? Math.round((GOLPE + DEPOIS) * FPS) + 1 : 1;
  for (let i = 0; i < n; i++) {
    if (sinal?.aborted) throw new DOMException('', 'AbortError');
    if (a.video) await quadroEm(a, a.golpe - GOLPE + i / FPS);
    const c = tela(W, H); recorte(c.getContext('2d'), a, W, H); quadros.push(c); anda?.((i + 1) / n);
  }
  return quadros;
}
export async function guardarClipe(id, quadros) { const l = await Promise.all(quadros.map(q => new Promise(ok => q.toBlob(ok, 'image/jpeg', 0.86)))); await usar('readwrite', s => s.put(l, id)); }
export const apagarClipe = id => usar('readwrite', s => id == null ? s.clear() : s.delete(id)).catch(() => {});
export async function lerClipe(id) { try { const l = await usar('readonly', s => s.get(id)); return l?.length ? acaoDeClipe(await Promise.all(l.map(b => createImageBitmap(b)))) : null; } catch { return null; } }

export function acaoDeClipe(quadros) {
  const foto = quadros.length === 1;
  return {
    clipe: true, impacto: GOLPE, tempo: tempoPadrao, tremor: treme([[GOLPE, 26]]), ator() {},
    camera: foto ? [[0, [330, 480, 1.35]], [1.6, [410, 520, 1.12]], [2.4, [375, 541, 1.15]], FIM] : [[0, [375, 500, 1]], [1.9, [375, 505, 1.05]], [2.45, [375, 520, 1.14]], FIM],
    // Depois do golpe o vídeo desacelera até congelar na carta.
    mundo(g, t) { const d = t - GOLPE, s = d < 0 ? t : GOLPE + DEPOIS * (1 - Math.exp(-d * 1.1)), q = quadros[foto ? 0 : Math.min(quadros.length - 1, Math.max(0, Math.round(s * FPS)))]; g.imageSmoothingQuality = 'high'; g.drawImage(q, 0, 0, L, A); },
    frente(g, t) {
      const f = chave(t, [[1.9, 0], [2.55, 1, 'l'], [2.7, 1], [3.1, 0]]); if (f <= 0) return;
      const r = sorteio(Math.floor(t * 24) + 1); g.save(); g.globalAlpha = f * 0.75; g.fillStyle = '#fff'; g.translate(375, 520);
      for (let i = 0; i < 46; i++) { const a = r() * 6.283, d = 330 + r() * 170, w = 0.006 + r() * 0.012; g.beginPath(); g.moveTo(Math.cos(a) * d, Math.sin(a) * d); g.lineTo(Math.cos(a - w) * 900, Math.sin(a - w) * 900); g.lineTo(Math.cos(a + w) * 900, Math.sin(a + w) * 900); g.fill(); } g.restore();
    },
  };
}
