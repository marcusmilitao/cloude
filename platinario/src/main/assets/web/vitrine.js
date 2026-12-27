// Vitrine: uma imagem ou vídeo com as cartas escolhidas, para compartilhar fora do app.
import { faces, tela, pct, horas, NIVEIS } from './carta.js';
import { vestir } from './capa.js';
const $ = id => document.getElementById(id), T = '"Saira Extra Condensed", "Arial Narrow", sans-serif', B = 'Saira, Arial, sans-serif';
const FORMATOS = { post: ['Post', 1350], story: ['Story', 1920] }, DURA = 8, VAO = 18;
const faixa = (t, a, b) => Math.min(1, Math.max(0, (t - a) / (b - a))), sai = p => 1 - (1 - p) ** 3, salta = p => 1 + 2.2 * (p - 1) ** 3 + 1.2 * (p - 1) ** 2;

const vao = w => Math.min(VAO, w * 0.12);
/** Largura da carta para caberem `k` em `espaco`, com o vão proporcional nas pequenas. */
const cabe = (espaco, k, prop) => { const w = espaco / (k * prop + (k - 1) * 0.12); return w * 0.12 <= VAO ? w : (espaco - VAO * (k - 1)) / k / prop; };

/** Posições das cartas: as primeiras grandes, o resto em grade. `a` é a área livre em 1080 de largura. */
export function arrumar(n, a) {
  let melhor = null;
  const testar = (h, wh) => {
    const m = n - h, alto = wh * 1.4, sobra = a.h - alto - (m ? VAO * 2.2 : 0); if (sobra < 0) return;
    let wm = 0, cols = 0;
    for (let c = 1; m && c <= m; c++) { const r = Math.ceil(m / c), w = Math.min(cabe(a.w, c, 1), cabe(sobra, r, 1.4), wh * (h === 1 ? 0.62 : 0.72)); if (w > wm) { wm = w; cols = c; } }
    if (m && (wm < 18 || (h === 1 && wm < wh * 0.42))) return;
    const nota = (h === 3 ? 2.2 : h) * wh * alto + m * wm * wm * 1.4 + (h === 3 ? 0.04 : 0) * a.w * a.h;
    if (!melhor || nota > melhor.nota) melhor = { nota, h, m, wh, wm, cols };
  };
  for (const h of n === 2 ? [2] : n < 3 ? [1] : [1, 3]) { const max = h === 3 ? a.w / 2.54 : h === 2 ? (a.w - 40) / 2 : a.w * 0.72; for (let k = 0.3; k <= 1; k += 0.02) testar(h, max * k); }
  const { h, m, wh, wm, cols } = melhor, r = m ? Math.ceil(m / cols) : 0, altura = wh * 1.4 + (m ? VAO * 2.2 + r * wm * 1.4 + (r - 1) * vao(wm) : 0), y0 = a.y + (a.h - altura) / 2, cx = a.x + a.w / 2, cy = y0 + wh * 0.7, l = [];
  if (h === 3) l.push({ x: cx, y: cy, w: wh, giro: 0 }, { x: cx - wh * 0.86, y: cy + wh * 0.07, w: wh * 0.82, giro: -0.07 }, { x: cx + wh * 0.86, y: cy + wh * 0.07, w: wh * 0.82, giro: 0.07 });
  else for (let i = 0; i < h; i++) l.push({ x: cx + (i - (h - 1) / 2) * (wh + 40), y: cy, w: wh, giro: 0 });
  for (let i = 0; i < m; i++) { const lin = Math.floor(i / cols), nesta = Math.min(cols, m - lin * cols); l.push({ x: cx + (i % cols - (nesta - 1) / 2) * (wm + vao(wm)), y: y0 + wh * 1.4 + VAO * 2.2 + wm * 0.7 + lin * (wm * 1.4 + vao(wm)), w: wm, giro: 0 }); }
  l.destaques = h; return l;
}
export const areaDe = (H, numeros) => { const s = H > 1600, topo = s ? 380 : 232, pe = (numeros ? 262 : 138) + (s ? 130 : 0); return { x: 50, y: topo, w: 980, h: H - topo - pe }; };
function texto(g, t, x, y, tam, peso, fam, max) { let s = tam; do { g.font = `${peso} ${s}px ${fam}`; s -= 2; } while (g.measureText(t).width > max && s > 20); g.fillText(t, x, y); }
/** Pinta o instante `t` em segundos; sem `t`, a imagem pronta. D: { cartas: [{ img, nivel }], lugares, titulo, sub, numeros, marca }. */
export function pintarVitrine(g, W, H, D, t = 99) {
  const K = W / 1080, A = H / K, s = A > 1600; g.save(); g.scale(K, K);
  const b = g.createRadialGradient(540, A * 0.42, 60, 540, A * 0.42, A * 0.72); b.addColorStop(0, '#12686c'); b.addColorStop(0.5, '#073b3f'); b.addColorStop(1, '#021a19'); g.fillStyle = b; g.fillRect(0, 0, 1080, A);
  const [d0] = D.lugares, gira = Math.min(t, DURA) * 0.03; g.fillStyle = 'rgba(160,235,230,.05)';
  if (d0) for (let i = 0; i < 16; i++) { const a = i / 16 * Math.PI * 2 + gira; g.beginPath(); g.moveTo(d0.x, d0.y); g.arc(d0.x, d0.y, A * 1.2, a, a + 0.2); g.fill(); }
  g.textAlign = 'center'; g.textBaseline = 'alphabetic'; const y = s ? 250 : 128, p0 = sai(faixa(t, 0, 0.6));
  g.globalAlpha = p0; g.fillStyle = '#fff'; texto(g, D.titulo, 540, y - (1 - p0) * 30, 104, 800, T, 980); g.fillStyle = '#a9cac9'; texto(g, D.sub, 540, y + 54, 34, 400, B, 980); g.globalAlpha = 1;
  // As de trás entram primeiro; a principal fecha.
  const n = D.cartas.length, h = D.lugares.destaques, ordem = [...Array(n).keys()].sort((i, j) => (i < h) - (j < h) || (i < h ? j - i : i - j)), passo = Math.min(0.16, 1.9 / Math.max(1, n - h));
  const comeca = (i, k) => i < h ? 0.8 + passo * (n - h) + (h - 1 - i) * 0.4 : 0.5 + k * passo;
  for (let i = 0; i < h && i < n; i++) { const L = D.lugares[i], w = L.w, r = g.createRadialGradient(L.x, L.y, w * 0.4, L.x, L.y, w * 1.05), cor = NIVEIS[D.cartas[i].nivel].metal[1]; r.addColorStop(0, cor + '77'); r.addColorStop(1, cor + '00'); g.globalAlpha = faixa(t, comeca(i), comeca(i) + 0.6); g.fillStyle = r; g.fillRect(L.x - w * 1.1, L.y - w * 1.1, w * 2.2, w * 2.2); } g.globalAlpha = 1;
  ordem.forEach((i, k) => {
    const L = D.lugares[i], c = D.cartas[i], grande = i < h, ini = comeca(i, k), p = faixa(t, ini, ini + (grande ? 0.7 : 0.5)); if (p <= 0 || !c?.img) return;
    const q = grande ? salta(p) : sai(p), w = L.w * (grande ? 1.5 - 0.5 * q : 1), hc = w * 1.4, alvoY = L.y + (1 - q) * (grande ? 0 : 420) + (grande && p === 1 ? Math.sin((t === 99 ? 0 : t) * 1.6 + i) * 5 : 0);
    g.save(); g.globalAlpha = Math.min(1, p * 2.5); g.translate(L.x, alvoY); g.rotate(L.giro + (1 - q) * (i % 2 ? 0.35 : -0.35));
    g.shadowColor = 'rgba(0,0,0,.55)'; g.shadowBlur = w * 0.09 * K; g.shadowOffsetY = w * 0.035 * K; g.imageSmoothingQuality = 'high'; g.drawImage(c.img, -w / 2, -hc / 2, w, hc); g.shadowColor = 'transparent';
    const luz = faixa(t, 4.6 + i * 0.05, 5.6 + i * 0.05); if (luz > 0 && luz < 1) { g.beginPath(); g.roundRect(-w / 2, -hc / 2, w, hc, w * 0.055); g.clip(); g.rotate(0.35); const x = (luz * 2.6 - 1.3) * w, f = g.createLinearGradient(x - w * 0.22, 0, x + w * 0.22, 0); f.addColorStop(0, 'rgba(255,255,255,0)'); f.addColorStop(0.5, 'rgba(255,255,255,.6)'); f.addColorStop(1, 'rgba(255,255,255,0)'); g.globalCompositeOperation = 'lighter'; g.fillStyle = f; g.fillRect(x - w * 0.22, -hc, w * 0.44, hc * 2); }
    g.restore();
  });
  const pe = A - (s ? 130 : 0), pf = sai(faixa(t, 3.6, 4.4)); g.globalAlpha = pf;
  if (D.numeros) { g.fillStyle = 'rgba(2,20,19,.62)'; g.beginPath(); g.roundRect(50, pe - 236, 980, 112, 18); g.fill(); D.numeros.forEach(([v, r], i) => { const x = 50 + 980 * (i + 0.5) / D.numeros.length; g.fillStyle = '#fff'; g.font = `800 60px ${T}`; g.fillText(v, x, pe - 176); g.fillStyle = '#a9cac9'; g.font = `400 25px ${B}`; g.fillText(r, x, pe - 143); }); }
  g.font = `400 30px ${B}`; const a = 'Feito no ', la = g.measureText(a).width; g.font = `800 50px ${T}`; const lb = g.measureText('Platideck').width, tot = 72 + 18 + la + lb; let x = 540 - tot / 2;
  if (D.marca) g.drawImage(D.marca, x, pe - 100, 72, 72); x += 90; g.textAlign = 'left'; g.fillStyle = '#a9cac9'; g.font = `400 30px ${B}`; g.fillText(a, x, pe - 50); g.fillStyle = '#fff'; g.font = `800 50px ${T}`; g.fillText('Platideck', x + la, pe - 48);
  g.restore();
}

const abre = url => new Promise(ok => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => ok(null); i.src = url; });
const semAcento = s => s.normalize('NFKD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
const ESCOLHA = 'platinario.escolha';
const lidas = () => { try { const l = JSON.parse(localStorage.getItem(ESCOLHA)); return Array.isArray(l) ? l : []; } catch { return []; } };
/** Liga a tela de compartilhar coleção ao app. */
export function criarVitrine(app) {
  let modo = 'grupo', quais = 'raras', quantas = 9, formato = 'post', tipo = 'imagem', escolhidas = lidas(), editou = false, D = null, pedido = 0, trabalho = null, quadro = 0, inicio = 0, mudaTexto = 0; const guardadas = new Map(), calmo = matchMedia('(prefers-reduced-motion:reduce)');
  let marca; const porTaxa = (a, b) => (a.platina.taxa ?? 101) - (b.platina.taxa ?? 101);
  const CONJUNTOS = { raras: ['Mais raras', 'Minhas platinas mais raras', l => l.sort(porTaxa)], recentes: ['Mais recentes', 'Minhas últimas platinas', l => l.sort((a, b) => b.quando - a.quando)], horas: ['Mais horas', 'Minhas platinas mais longas', l => l.sort((a, b) => b.segundos - a.segundos)], ...Object.fromEntries([['ultra', 'Só ultrarraras', 'Minhas ultrarraras'], ['muito', 'Só muito raras', 'Minhas muito raras'], ['rara', 'Só raras', 'Minhas raras'], ['comum', 'Só comuns', 'Minhas platinas comuns']].map(([k, a, b]) => [k, [a, b, l => l.filter(c => c.nivel === k).sort(porTaxa)]])), escolher: ['Escolher uma a uma', 'Minhas platinas favoritas', l => { const m = new Map(l.map(c => [c.id, c])); return escolhidas.map(i => m.get(i)).filter(Boolean); }] };
  CONJUNTOS.todas = ['Todas', 'Minha coleção de platinas', l => l.sort(porTaxa)];
  const chave = () => modo === 'grupo' ? quais : modo === 'todas' ? 'todas' : 'escolher', conjunto = () => CONJUNTOS[chave()][2]([...app.cartas()]), usadas = () => { const l = conjunto(); return modo === 'grupo' ? l.slice(0, quantas) : l; };
  const altura = () => FORMATOS[formato][1];
  function abas(id, itens, sel, muda) { $(id).replaceChildren(...itens.map(([v, t]) => { const b = document.createElement('button'); b.textContent = t; b.setAttribute('aria-pressed', v === sel); b.onclick = () => { muda(v); tudo(); }; return b; })); }
  function opcoes() {
    const l = app.cartas(), total = conjunto().length;
    $('quais').replaceChildren(...Object.entries(CONJUNTOS).filter(([k]) => NIVEIS[k] ? l.some(c => c.nivel === k) : k !== 'escolher' && k !== 'todas').map(([k, v]) => new Option(v[0] + (NIVEIS[k] ? ` (${l.filter(c => c.nivel === k).length})` : ''), k))); $('quais').value = quais;
    abas('modoVitrine', [['todas', 'Todas'], ['grupo', 'Por grupo'], ['escolher', 'Eu escolho']], modo, v => { modo = v; if (v === 'escolher' && !conjunto().length) seletor(true); });
    const op = [3, 6, 9, 12, 15, 21].filter(n => n < total); $('blocoQuais').hidden = modo !== 'grupo'; $('quantasBloco').hidden = modo !== 'grupo' || !op.length;
    abas('quantas', [...op.map(n => [n, String(n)]), [Infinity, `Todas (${total})`]], quantas >= total ? Infinity : quantas, v => { quantas = v; });
    abas('formatoVitrine', Object.entries(FORMATOS).map(([k, v]) => [k, v[0]]), formato, v => { formato = v; });
    $('tipoVitrine').hidden = !app.temVideo(); if (!app.temVideo()) tipo = 'imagem'; abas('tipoVitrine', [['imagem', 'Imagem'], ['video', 'Vídeo']], tipo, v => { tipo = v; });
    $('escolha').hidden = modo !== 'escolher'; if (!editou) $('tituloVitrine').value = CONJUNTOS[chave()][1];
    $('abrirSeletor').textContent = total ? `Trocar cartas (${total})` : 'Escolher cartas'; $('contaEscolha').textContent = total > 3 ? 'As três primeiras que você marcou saem maiores.' : '';
    situacao();
  }
  function situacao() {
    const vazio = !usadas().length; $('acoesVitrine').hidden = !!trabalho; $('fazendoVitrine').hidden = !trabalho; $('opcoesVitrine').inert = !!trabalho;
    $('enviarVitrine').hidden = !app.aparelho; $('salvarVitrine').hidden = !app.podeBaixar(); $('salvarVitrine').className = app.aparelho ? '' : 'cheio'; $('salvarVitrine').textContent = app.aparelho ? 'Salvar' : 'Baixar'; for (const k of ['enviarVitrine', 'salvarVitrine']) $(k).disabled = vazio || !D?.pronta;
  }
  /* Seletor: todas as cartas em miniatura, para marcar uma a uma */
  const lembrar = () => { try { localStorage.setItem(ESCOLHA, JSON.stringify(escolhidas)); } catch { /* vale só agora */ } };
  const visiveis = () => { const q = semAcento($('buscaEscolha').value.trim()), k = $('nivelEscolha').value; return [...app.cartas()].sort(porTaxa).filter(c => (!k || c.nivel === k) && semAcento(c.jogo).includes(q)); };
  function marcas() {
    const ordem = new Map(escolhidas.map((id, i) => [id, i + 1])), n = escolhidas.length;
    for (const b of $('listaEscolha').children) { const o = ordem.get(b.dataset.id); b.setAttribute('aria-pressed', !!o); b.querySelector('i').textContent = o || ''; }
    $('prontoEscolha').textContent = n ? `Usar ${n} ${n === 1 ? 'carta' : 'cartas'}` : 'Marque pelo menos uma'; $('prontoEscolha').disabled = !n; $('limparEscolha').disabled = !n;
  }
  function lista() {
    for (const cv of $('listaEscolha').querySelectorAll('canvas')) app.vigia.unobserve(cv);
    const l = visiveis(); $('semEscolha').hidden = !!l.length; $('marcarTodas').disabled = !l.length;
    $('listaEscolha').replaceChildren(...l.map(c => {
      const b = document.createElement('button'), cv = document.createElement('canvas'), n = document.createElement('i'), t = document.createElement('span'); b.dataset.id = c.id; b.ariaLabel = app.rotulo(c); cv.carta = c; t.textContent = c.jogo; b.append(cv, n, t);
      b.onclick = () => { escolhidas = escolhidas.includes(c.id) ? escolhidas.filter(x => x !== c.id) : [...escolhidas, c.id]; marcas(); }; app.vigia.observe(cv); return b;
    })); marcas();
  }
  function seletor(abrir) {
    if (abrir) { const l = app.cartas(), tem = new Set(l.map(c => c.id)); escolhidas = escolhidas.filter(i => tem.has(i)); $('buscaEscolha').value = ''; $('nivelEscolha').replaceChildren(new Option('Todas', ''), ...Object.entries(NIVEIS).filter(([k]) => l.some(c => c.nivel === k)).map(([k, v]) => new Option(v.nome, k))); }
    for (const x of $('vitrine').querySelectorAll('.cena,.painel')) x.inert = abrir; $('seletor').hidden = !abrir;
    if (abrir) { lista(); $('seletor').scrollTop = 0; } else { for (const cv of $('listaEscolha').querySelectorAll('canvas')) app.vigia.unobserve(cv); $('listaEscolha').replaceChildren(); lembrar(); tudo(); $('abrirSeletor').focus({ preventScroll: true }); }
  }
  function textos() {
    if (!D) return; const l = app.cartas(), t = app.totais(), n = D.cartas.length; D.titulo = $('tituloVitrine').value.trim() || CONJUNTOS[chave()][1];
    D.sub = n === l.length ? `${n} ${n === 1 ? 'platina' : 'platinas'}` : `${n} de ${l.length.toLocaleString('pt-BR')} platinas`;
    D.numeros = $('comNumeros').checked ? [[l.length.toLocaleString('pt-BR'), l.length === 1 ? 'platina' : 'platinas'], ...(t.h ? [[horas(t.h), 'nos jogos platinados']] : []), ...(t.rara ? [[pct(t.rara.platina.taxa), 'a mais rara']] : [])] : null;
  }
  function pintar(t) { const cv = $('mostra'); if (D) pintarVitrine(cv.getContext('2d'), cv.width, cv.height, D, t); }
  function mostrar() { cancelAnimationFrame(quadro); inicio = performance.now(); if (tipo !== 'video' || calmo.matches || !D?.pronta) { pintar(); return; } const passo = agora => { if (!aberta()) return; if (!trabalho) pintar((agora - inicio) / 1000 % (DURA + 0.6)); quadro = requestAnimationFrame(passo); }; quadro = requestAnimationFrame(passo); }
  async function tudo() {
    const meu = ++pedido, cv = $('mostra'), l = usadas(), H = altura(); D = null; opcoes(); $('recadoVitrine').textContent = '';
    cv.width = 720; cv.height = H * 720 / 1080; marca ??= await abre('marca.png'); if (meu !== pedido) return;
    const novo = { cartas: l.map(c => ({ nivel: c.nivel })), lugares: l.length ? arrumar(l.length, areaDe(H, $('comNumeros').checked)) : Object.assign([], { destaques: 0 }), marca }; D = novo; textos(); mostrar();
    for (let i = 0; i < l.length; i++) {
      const c = vestir(l[i]), w = i < novo.lugares.destaques ? 640 : Math.min(420, Math.max(90, Math.ceil(novo.lugares[i].w / 30) * 30)), k = `${c.id}|${w}|${c.capa || ''}`;
      if (!guardadas.has(k)) { const F = await faces(c, w); if (meu !== pedido) return; guardadas.set(k, F.frente); if (i % 3 === 0) { pintar(); $('recadoVitrine').textContent = l.length > 12 ? `Montando: ${i + 1} de ${l.length}` : ''; await new Promise(r => setTimeout(r)); if (meu !== pedido) return; } }
      novo.cartas[i].img = guardadas.get(k);
    }
    novo.pronta = true; $('recadoVitrine').textContent = l.length ? '' : 'Escolha as cartas que vão aparecer.'; situacao(); mostrar();
  }
  async function exportar(enviar) {
    if (trabalho || !D?.pronta) return; const meu = trabalho = new AbortController(), d = D, H = altura(), mp4 = tipo === 'video'; $('recadoVitrine').textContent = ''; $('barraVitrine').value = 0; situacao(); let recado = '';
    try {
      let b; if (mp4) b = await app.gravarVideo(720, H * 720 / 1080, DURA, (g, p) => pintarVitrine(g, 720, H * 720 / 1080, d, p * DURA), p => { $('barraVitrine').value = p; }, meu.signal);
      else { const c = tela(1080, H); pintarVitrine(c.getContext('2d'), 1080, H, d); b = await new Promise((ok, nao) => c.toBlob(x => x ? ok(x) : nao(new Error('imagem')), 'image/jpeg', 0.93)); }
      if (meu.signal.aborted) throw new DOMException('', 'AbortError');
      recado = await app.entregar(b, `platideck-${semAcento(d.titulo).replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || 'colecao'}-${formato}.${mp4 ? 'mp4' : 'jpg'}`, enviar);
    } catch (e) { recado = e.name === 'AbortError' ? 'Cancelado.' : mp4 ? 'Não deu para gerar o vídeo neste celular. Tente a imagem.' : 'Não deu para gerar a imagem. Tente com menos cartas.'; }
    trabalho = null; $('recadoVitrine').textContent = recado; situacao(); if (aberta()) mostrar();
  }
  const aberta = () => $('vitrine').open;
  function fechar() { if (!$('seletor').hidden) { seletor(false); return; } trabalho?.abort(); pedido++; D = null; cancelAnimationFrame(quadro); guardadas.clear(); $('vitrine').close(); }
  $('quais').onchange = () => { quais = $('quais').value; tudo(); };
  $('abrirSeletor').onclick = () => seletor(true); $('prontoEscolha').onclick = () => seletor(false); $('nivelEscolha').onchange = lista; $('limparEscolha').onclick = () => { escolhidas = []; marcas(); };
  $('marcarTodas').onclick = () => { const tem = new Set(escolhidas); escolhidas = [...escolhidas, ...visiveis().map(c => c.id).filter(i => !tem.has(i))]; marcas(); };
  $('buscaEscolha').oninput = lista; $('tituloVitrine').oninput = () => { editou = !!$('tituloVitrine').value.trim(); textos(); clearTimeout(mudaTexto); if (tipo !== 'video') mudaTexto = setTimeout(() => pintar(), 60); };
  $('comNumeros').onchange = tudo; $('fecharVitrine').onclick = fechar; $('vitrine').oncancel = e => { e.preventDefault(); fechar(); }; $('cancelarVitrine').onclick = () => trabalho?.abort();
  $('enviarVitrine').onclick = () => exportar(true); $('salvarVitrine').onclick = () => exportar(false);
  return { aberta, fechar, abrir() { editou = false; const n = app.nivelAtual(); if (n) modo = 'grupo'; quais = n || (NIVEIS[quais] ? 'raras' : quais); $('vitrine').showModal(); tudo(); } };
}
