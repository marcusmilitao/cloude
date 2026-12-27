
// Só no vídeo: usa a imagem exportada da carta, do jeito que o app gerou.
const jaProntas = new Map();
async function prontas(c, larg) {
  if (!jaProntas.has(c.pronta)) jaProntas.set(c.pronta, Promise.all(['frente', 'verso'].map(l => carregar(`${c.pronta}-${l}.png`))));
  const [a, b] = await jaProntas.get(c.pronta), k = larg / CW, faz = im => { const t = tela(CW * k, CH * k), g = t.getContext('2d'); let o = im, w = 1000; g.imageSmoothingQuality = 'high'; while (w > t.width * 2) { w /= 2; const m = tela(w, w * 1.4), h = m.getContext('2d'); h.imageSmoothingQuality = 'high'; h.drawImage(o, 0, 0, m.width, m.height); o = m; } g.drawImage(o, 0, 0, t.width, t.height); return t; };
  if (larg < 500) return { nivel: NIVEIS[c.nivel], frente: faz(a), verso: faz(b) };
  const F = await faces({ ...c, capa: 'inteira' }, larg); // as animações precisam das camadas
  return { arte: F.arte, get borrada() { return F.borrada; }, cor: F.cor, nivel: F.nivel, get vazada() { return F.vazada; }, capa: F.capa, frente: faz(a), verso: faz(b) };
}
