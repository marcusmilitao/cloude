// Imagem escolhida pela pessoa para a carta. Guarda no aparelho a foto e o enquadramento.
import { tela } from './carta.js';
import { usar, quadroEm } from './clipe.js';
const W = 1412, H = 1300, MAIOR = 2000, capas = new Map();
let versao = 0;
const chave = id => 'capa:' + id, ate = (v, a, b) => Math.min(b, Math.max(a, v));
function recortar({ foto, x, y, zoom }) {
  const c = tela(W, H), g = c.getContext('2d'), k = Math.max(W / foto.width, H / foto.height) * zoom, w = W / k, h = H / k;
  g.imageSmoothingQuality = 'high'; g.drawImage(foto, (foto.width - w) * x, (foto.height - h) * y, w, h, 0, 0, W, H); return c;
}
const vale = o => { o.arte = recortar(o); o.versao = ++versao; return o; };
export const temCapa = id => capas.get(id);
/** A carta com a imagem escolhida, se houver. */
export const vestir = c => { const o = capas.get(c.id); return o ? { ...c, arte: o.arte, capa: o.versao } : { ...c, arte: 'oficial' in c ? c.oficial : c.arte, capa: undefined }; };
/** `a` é o arquivo aberto; em vídeo, usa o quadro do instante `a.golpe`. */
export async function trocar(id, a, quadro = {}) {
  const f = a.video ? await quadroEm(a, a.golpe) : a.foto, iw = f.videoWidth || f.width, ih = f.videoHeight || f.height, k = Math.min(1, MAIOR / Math.max(iw, ih)), foto = tela(Math.max(1, iw * k), Math.max(1, ih * k)), g = foto.getContext('2d');
  g.imageSmoothingQuality = 'high'; g.drawImage(f, 0, 0, foto.width, foto.height);
  capas.set(id, vale({ foto, x: 0.5, y: 0.3, zoom: 1, ...quadro }));
}
export function enquadrar(id, x, y, zoom) { const o = capas.get(id); if (o) capas.set(id, vale({ ...o, x: ate(x, 0, 1), y: ate(y, 0, 1), zoom: ate(zoom, 1, 4) })); }
export async function guardarCapa(id) { const { foto, x, y, zoom } = capas.get(id), b = await new Promise((ok, nao) => foto.toBlob(b => b ? ok(b) : nao(new Error('imagem')), 'image/jpeg', 0.92)); await usar('readwrite', s => s.put({ foto: b, x, y, zoom }, chave(id))); }
export function tirarCapa(id) { capas.delete(id); usar('readwrite', s => s.delete(chave(id))).catch(() => {}); }
export const esquecerCapas = () => capas.clear();
export async function lerCapas() {
  try {
    const faixa = IDBKeyRange.bound('capa:', 'capa:\uffff'), ids = await usar('readonly', s => s.getAllKeys(faixa)), l = await usar('readonly', s => s.getAll(faixa));
    await Promise.all(ids.map(async (k, i) => { try { const { foto, x, y, zoom } = l[i], id = k.slice(5), f = await createImageBitmap(foto); if (!capas.has(id)) capas.set(id, vale({ foto: f, x, y, zoom })); } catch { /* imagem estragada: fica a original */ } }));
  } catch { /* sem armazenamento: as imagens valem só agora */ }
}
