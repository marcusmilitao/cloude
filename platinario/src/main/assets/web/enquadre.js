// Enquadrar com o dedo: um move, dois aproximam. No computador, arrastar e rolar.
const ate = (v, a, b) => Math.min(b, Math.max(a, v)), MAX = 4;
/**
 * `e` = { x, y, zoom, fonte } com x e y de 0 a 1 dentro da sobra da imagem.
 * `area()` devolve o retângulo da imagem em pixels do canvas; `pinta()` redesenha.
 */
export function criarEnquadre(cv, area, pinta) {
  let e = null, quadro = 0; const dedos = new Map();
  const lados = () => [e.fonte.videoWidth || e.fonte.width, e.fonte.videoHeight || e.fonte.height];
  const pedir = () => { cancelAnimationFrame(quadro); quadro = requestAnimationFrame(() => e && pinta()); };
  /** Leva o ponto (px, py) da tela para (px + dx, py + dy) e multiplica o zoom por `vezes`. */
  function mexer(dx, dy, vezes = 1, px, py) {
    const a = area(), [iw, ih] = lados(), base = Math.max(a.w / iw, a.h / ih), k = base * e.zoom; e.zoom = ate(e.zoom * vezes, 1, MAX);
    const k2 = base * e.zoom, qx = (px ?? a.x + a.w / 2) - a.x, qy = (py ?? a.y + a.h / 2) - a.y;
    const eixo = (v, i, t, q, d) => { const sobra = i - t / k2; return sobra < 0.5 ? v : ate(((i - t / k) * v + q / k - (q + d) / k2) / sobra, 0, 1); };
    e.x = eixo(e.x, iw, a.w, qx, dx); e.y = eixo(e.y, ih, a.h, qy, dy); pedir();
  }
  const escala = () => cv.width / cv.getBoundingClientRect().width;
  const ponto = v => { const r = cv.getBoundingClientRect(), s = escala(); return { x: (v.clientX - r.left) * s, y: (v.clientY - r.top) * s }; };
  const pinca = () => { const l = [...dedos.values()].slice(0, 2), [a, b = a] = l; return { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2, d: l.length > 1 ? Math.hypot(a.x - b.x, a.y - b.y) : 0 }; };
  cv.addEventListener('pointerdown', v => { if (!e || v.button) return; dedos.set(v.pointerId, ponto(v)); try { cv.setPointerCapture(v.pointerId); } catch { /* ponteiro já solto */ } });
  cv.addEventListener('pointermove', v => {
    if (!e || !dedos.has(v.pointerId)) return; const a = pinca(); dedos.set(v.pointerId, ponto(v)); const b = pinca();
    mexer(b.x - a.x, b.y - a.y, a.d > 10 && b.d > 10 ? b.d / a.d : 1, a.x, a.y);
  });
  for (const t of ['pointerup', 'pointercancel', 'lostpointercapture']) cv.addEventListener(t, v => dedos.delete(v.pointerId));
  cv.addEventListener('wheel', v => { if (!e) return; v.preventDefault(); const p = ponto(v); mexer(0, 0, Math.exp(-ate(v.deltaY, -120, 120) * 0.002), p.x, p.y); }, { passive: false });
  cv.addEventListener('keydown', v => {
    if (!e) return; const s = area().w * 0.04, m = { ArrowLeft: [-s, 0], ArrowRight: [s, 0], ArrowUp: [0, -s], ArrowDown: [0, s], '+': [0, 0, 1.12], '=': [0, 0, 1.12], '-': [0, 0, 1 / 1.12] }[v.key];
    if (m) { v.preventDefault(); mexer(...m); }
  });
  return {
    comecar(alvo) { e = alvo; dedos.clear(); pinta(); }, parar() { e = null; dedos.clear(); cancelAnimationFrame(quadro); }, pedir, aproximar: v => mexer(0, 0, v),
    /** Desenha o recorte atual dentro da área pedida. */
    desenhar(g, a) { const [iw, ih] = lados(), k = Math.max(a.w / iw, a.h / ih) * e.zoom, w = a.w / k, h = a.h / k; g.imageSmoothingQuality = 'high'; g.drawImage(e.fonte, (iw - w) * e.x, (ih - h) * e.y, w, h, a.x, a.y, a.w, a.h); },
  };
}
