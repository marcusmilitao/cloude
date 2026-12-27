// Álbum em forma de livro: índice, capítulos e folhas que viram com o dedo, os botões ou as setas.
const POR_PAGINA = 4, GIRO = 520;
const el = (tipo, classe, texto) => { const e = document.createElement(tipo); if (classe) e.className = classe; if (texto != null) e.textContent = texto; return e; };
/** `pinta(canvas, largura)` desenha `canvas.carta`; `mudou(pagina, total)` avisa a cada virada. */
export function criarLivro(tomo, { pinta, abrir, rotulo, mudou }) {
  let folhas = [], pos = 0, duplo = false, cw = 0, giro = null, arrasto = null, arrastou = false, larg = 0, alto = 0;
  const prontas = new Map(), parado = matchMedia('(prefers-reduced-motion:reduce)');

  function medir() {
    // O teclado do celular encolhe a janela: vale a maior altura vista nesta largura.
    if (innerWidth !== larg) { larg = innerWidth; alto = 0; } alto = Math.max(alto, innerHeight);
    const espaco = tomo.parentElement.clientWidth, era = `${duplo}|${cw}`; duplo = espaco >= 820;
    // Página: 2 cartas de lado, 12 entre elas, 16 em cada margem; na altura, 96 de título e rodapé.
    cw = Math.floor(Math.min(230, ((duplo ? espaco / 2 : espaco) - 44) / 2, Math.max(120, (alto - 230) / 2 / 1.4)));
    tomo.style.setProperty('--cw', cw + 'px'); tomo.classList.toggle('duplo', duplo);
    return era !== `${duplo}|${cw}`;
  }
  function criar(i) {
    const f = folhas[i], p = el('div', 'folha');
    if (!f) return p;
    if (f.indice) {
      p.classList.add('rosto'); p.append(el('h3', null, f.titulo), el('p', null, f.sub)); const l = el('div', 'indice');
      for (const c of f.indice) { const b = el('button'); b.append(el('span', null, c.nome), el('small', null, `${c.cartas.length}`), el('b', null, `p. ${c.pagina + 1}`)); if (c.fundo) { b.style.background = c.fundo; b.className = 'metal'; } b.ariaLabel = `${c.nome}, ${c.cartas.length} ${c.cartas.length === 1 ? 'platina' : 'platinas'}, página ${c.pagina + 1}`; b.onclick = () => ir(c.pagina); l.append(b); }
      p.append(l);
    } else {
      const t = el('div', 'titulo'); t.append(el('h3', null, f.cap.nome), el('span', null, f.de === f.ate ? `${f.de} de ${f.cap.cartas.length}` : `${f.de} a ${f.ate} de ${f.cap.cartas.length}`));
      if (f.cap.fundo) { t.style.background = f.cap.fundo; t.classList.add('metal'); }
      const g = el('div', 'bolsos');
      for (let k = 0; k < POR_PAGINA; k++) {
        const c = f.cartas[k]; if (!c) { g.append(el('div', 'vago')); continue; }
        const b = el('button'), cv = el('canvas'); cv.carta = c; b.ariaLabel = rotulo(c); b.onclick = () => abrir(c); b.append(cv); g.append(b); pinta(cv, cw);
      }
      p.append(t, g);
    }
    p.append(el('div', 'numero', i + 1)); return p;
  }
  const folha = i => { let p = prontas.get(i); if (!p) prontas.set(i, p = criar(i)); return p; };
  const lado = (p, direita) => { p.classList.toggle('dir', direita); return p; };
  function assentar() {
    giro = null; const n = duplo ? 2 : 1;
    tomo.replaceChildren(...(duplo ? [lado(folha(pos), false), lado(folha(pos + 1), true)] : [lado(folha(pos), false)]));
    for (let i = pos - n; i < pos + 2 * n; i++) if (i >= 0 && i < folhas.length) folha(i);
    for (const i of prontas.keys()) if (i < pos - 2 * n || i >= pos + 3 * n) prontas.delete(i);
    mudou(pos, folhas.length, n);
  }
  /** Monta a folha que gira. Em cada sentido, `a` é a página mais à frente do livro e `b` a mais atrás. */
  function comecar(alvo) {
    if (giro) concluir();
    if (alvo === pos || alvo < 0 || alvo >= folhas.length) return null;
    const vai = alvo > pos, a = vai ? pos : alvo, b = vai ? alvo : pos, f = el('div', 'gira'), sombra = el('div', 'sombra');
    if (duplo) { const verso = lado(folha(b), false); f.append(lado(folha(a + 1), false), verso); verso.classList.add('verso'); tomo.replaceChildren(lado(folha(a), false), lado(folha(b + 1), true), f); }
    else { f.append(lado(folha(a), false)); tomo.replaceChildren(lado(folha(b), false), sombra, f); }
    giro = { alvo, vai, f, sombra, p: 0, verso: duplo ? folha(b) : null }; girar(0); return giro;
  }
  function girar(p) { const q = giro.vai ? p : 1 - p; giro.p = p; giro.f.style.transform = `rotateY(${-180 * q}deg)`; giro.f.style.setProperty('--luz', (Math.sin(q * Math.PI) * 0.45).toFixed(3)); giro.sombra.style.opacity = Math.max(0, 0.4 * (1 - q * 2)); }
  function concluir(volta) { cancelAnimationFrame(giro.quadro); giro.verso?.classList.remove('verso'); if (!volta) pos = giro.alvo; assentar(); }
  function animar(fim) {
    const g = giro, de = g.p, t0 = performance.now(), ms = Math.max(120, GIRO * Math.abs(fim - de));
    const passo = t => { if (giro !== g) return; const k = Math.min(1, Math.max(0, (t - t0) / ms)); girar(de + (fim - de) * (de ? 1 - (1 - k) ** 2 : k * k * (3 - 2 * k))); if (k < 1) g.quadro = requestAnimationFrame(passo); else concluir(!fim); };
    g.quadro = requestAnimationFrame(passo);
  }
  function ir(i) {
    if (giro) concluir();
    const alvo = duplo ? i - i % 2 : i, dentro = tomo.contains(document.activeElement); if (!comecar(alvo)) return;
    if (dentro) tomo.focus({ preventScroll: true });
    if (parado.matches) concluir(); else animar(1);
  }
  const virar = s => { if (giro) concluir(); ir(pos + s * (duplo ? 2 : 1)); };

  tomo.onpointerdown = e => { arrastou = false; if (e.isPrimary && e.button === 0) arrasto = { x: e.clientX, y: e.clientY, t: e.timeStamp, id: e.pointerId }; };
  tomo.onpointermove = e => {
    if (!arrasto || e.pointerId !== arrasto.id) return; const dx = e.clientX - arrasto.x, dy = e.clientY - arrasto.y;
    if (!arrasto.vira) {
      if (Math.abs(dx) < 10 || Math.abs(dx) < Math.abs(dy)) return;
      arrastou = true; tomo.setPointerCapture(e.pointerId); if (giro) concluir();
      if (!comecar(pos + (dx < 0 ? 1 : -1) * (duplo ? 2 : 1))) { arrasto = null; return; } arrasto.vira = true;
    }
    girar(Math.min(1, Math.max(0, (giro.vai ? -dx : dx) / (tomo.clientWidth * 0.8))));
  };
  const soltou = e => { const a = arrasto; arrasto = null; if (!a?.vira || !giro) return; const rapido = giro.p > 0.06 && e.timeStamp - a.t < 260, fim = e.type === 'pointerup' && (giro.p > 0.3 || rapido) ? 1 : 0; if (parado.matches) concluir(!fim); else animar(fim); };
  tomo.onpointerup = tomo.onpointercancel = soltou;
  tomo.addEventListener('click', e => { if (arrastou) { e.stopPropagation(); e.preventDefault(); arrastou = false; } }, true);
  tomo.ondragstart = e => e.preventDefault();
  tomo.onkeydown = e => { const s = { ArrowRight: 1, ArrowLeft: -1 }[e.key]; if (s) { e.preventDefault(); virar(s); } };

  return {
    /** `capitulos`: [{ nome, cartas, fundo? }]. `onde`: 'indice', 'cartas' ou nada para ficar na mesma página. */
    montar(capitulos, titulo, sub, onde) {
      if (giro) { cancelAnimationFrame(giro.quadro); giro = null; } arrasto = null; prontas.clear(); medir(); folhas = [{ indice: capitulos, titulo, sub }];
      for (const cap of capitulos) { cap.pagina = folhas.length; for (let i = 0; i < cap.cartas.length; i += POR_PAGINA) folhas.push({ cap, cartas: cap.cartas.slice(i, i + POR_PAGINA), de: i + 1, ate: Math.min(cap.cartas.length, i + POR_PAGINA) }); }
      pos = onde === 'indice' ? 0 : onde === 'cartas' ? 1 : Math.min(pos, folhas.length - 1); if (duplo) pos -= pos % 2; assentar();
    },
    redimensionar() { if (!folhas.length || !tomo.parentElement.clientWidth) return; const antes = pos; if (!medir()) return; if (giro) { cancelAnimationFrame(giro.quadro); giro = null; } prontas.clear(); pos = duplo ? antes - antes % 2 : antes; assentar(); },
    repintar(id) { for (const p of prontas.values()) for (const cv of p.querySelectorAll('canvas')) if (cv.carta.id === id) pinta(cv, cw); },
    fechar() { if (giro) cancelAnimationFrame(giro.quadro); giro = arrasto = null; folhas = []; prontas.clear(); tomo.replaceChildren(); },
    ir, virar,
  };
}
