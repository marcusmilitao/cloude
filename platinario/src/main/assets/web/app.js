import { faces, esquecer, data, pct, horas, tela, NIVEIS } from './carta.js';
import { girar, MODOS, repouso } from './anim.js';
import { pintar as pintarFilme, duracao } from './epico.js';
import { ACOES, NOMES, acaoDe } from './elenco.js';
import { gerarVideo, podeVideo } from './video.js';
import { vestir, temCapa, trocar, enquadrar, guardarCapa, tirarCapa, esquecerCapas, lerCapas } from './capa.js';
import { abrirArquivo, recorte, quadroEm, soltar, extrair, guardarClipe, lerClipe, apagarClipe, acaoDeClipe } from './clipe.js';
import { gerarGif, gerarPng } from './gif.js';
import { sincronizar } from './psn.js';
import { exemplos } from './exemplos.js';

const $ = id => document.getElementById(id), nativo = window.Nativo;
const calmo = matchMedia('(prefers-reduced-motion:reduce)'), dpr = () => Math.min(2, devicePixelRatio || 1);
const CHAVE = 'platinario.v1';
let cartas = exemplos, minhas = false, ocupado = false, atual = null, baixar = null;
try { const g = JSON.parse(localStorage.getItem(CHAVE)); if (nativo?.conectado() && g?.length) { cartas = g; minhas = true; } } catch { /* recomeça vazio */ }
const guardar = () => { try { localStorage.setItem(CHAVE, JSON.stringify(cartas)); } catch { /* sem espaço: busca de novo depois */ } };
const ESTILOS = 'platinario.estilos';
let estilos = {}, video = false;
try { estilos = JSON.parse(localStorage.getItem(ESTILOS)) || {}; } catch { /* sem escolhas */ }
const avisar = t => { $('aviso').textContent = t; $('aviso').hidden = !t; };

/* Conta */
function conta() {
  const nav = $('conta'); nav.replaceChildren();
  const botao = (t, f, cheio) => { const b = document.createElement('button'); b.textContent = t; b.onclick = f; if (cheio) b.className = 'cheio'; b.disabled = ocupado; nav.append(b); };
  if (!nativo) { avisar('Cartas de exemplo, com jogos inventados. As suas platinas aparecem no app para Android.'); return; }
  if (!nativo.conectado()) { botao('Conectar PlayStation', () => nativo.entrar(), true); if (!$('aviso').textContent) avisar('Estas cartas são exemplos. Conecte sua conta para ver as suas.'); return; }
  botao(ocupado ? 'Buscando…' : 'Atualizar', buscar);
  botao('Sair', () => { nativo.sair(); localStorage.removeItem(CHAVE); localStorage.removeItem(ESTILOS); estilos = {}; apagarClipe(); esquecerCapas(); esquecer(); cartas = exemplos; minhas = false; avisar(''); tudo(); });
}
async function buscar() {
  if (ocupado) return;
  ocupado = true; conta(); avisar('Buscando seus troféus na PlayStation…');
  const antes = minhas ? cartas : [];
  let ultima = 0;
  try {
    const r = await sincronizar(antes, (l, i, n) => {
      avisar(`Montando suas cartas: ${i} de ${n}`);
      if (!antes.length && l.length && Date.now() - ultima > 1500) { ultima = Date.now(); cartas = l; minhas = true; guardar(); pintar(); }
    });
    if (!r.total) { avisar('Sua conta ainda não tem platina. Quando a primeira vier, toque em Atualizar.'); return; }
    if (r.cartas.length) { cartas = r.cartas; minhas = true; guardar(); }
    const m = [];
    if (r.pausa) m.push('A Sony pediu uma pausa. O que chegou está salvo; toque em Atualizar daqui a uns 15 minutos.');
    if (r.falhas) m.push(`Não deu para ler ${r.falhas} ${r.falhas > 1 ? 'platinas' : 'platina'}. Tente atualizar mais tarde.`);
    if (r.semTempo) m.push('A Sony não informou o tempo de jogo desta vez.');
    avisar(m.join(' '));
  } catch (e) {
    if (antes.length) cartas = antes;
    avisar(e.status === 401 ? 'O acesso à PlayStation expirou. Saia e conecte de novo.' : e.status ? `A PlayStation recusou o pedido (erro ${e.status}). Tente mais tarde.` : 'Sem conexão com a PlayStation. Confira a internet e toque em Atualizar.');
  } finally { ocupado = false; tudo(); }
}
window.aoEntrar = () => { avisar(''); buscar(); };

/* Destaque */
let heroiF = null, mira = 0, ang = 0;
async function destaque() {
  const c = cartas[0]; if (!c) return;
  $('quando').textContent = 'Última platina, ' + data(c.quando);
  $('nome').textContent = c.jogo; $('detalhe').textContent = c.platina.detalhe;
  const h = cartas.reduce((s, x) => s + (x.segundos || 0), 0), rara = cartas.filter(x => x.platina.taxa != null).sort((a, b) => a.platina.taxa - b.platina.taxa)[0];
  $('resumo').replaceChildren(...[[cartas.length, cartas.length > 1 ? 'platinas' : 'platina'], [horas(h), 'nos jogos platinados'], [pct(rara?.platina.taxa), 'a mais rara']].map(([v, t]) => {
    const d = document.createElement('div'), a = document.createElement('dt'), b = document.createElement('dd'); a.textContent = t; b.textContent = v; d.append(a, b); return d;
  }));
  const cv = $('heroi'), w = cv.clientWidth * dpr(); cv.width = w; cv.height = w / 0.8;
  heroiF = await faces(vestir(c), Math.round(w * 0.86)); pintaHeroi();
}
function pintaHeroi() {
  const cv = $('heroi'), g = cv.getContext('2d'); if (!heroiF) return;
  g.clearRect(0, 0, cv.width, cv.height); g.imageSmoothingQuality = 'high';
  girar(g, heroiF.frente, cv.width / 2, cv.height / 2, cv.height * 0.93, ang);
}
$('palco').onpointermove = e => { const r = $('heroi').getBoundingClientRect(); mira = ((e.clientX - r.left) / r.width - 0.5) * 0.9; };
$('palco').onpointerleave = () => { mira = 0; };
$('palco').onclick = $('abrir').onclick = () => abrir(cartas[0]);

/* Álbum */
const visto = new IntersectionObserver(l => l.forEach(async e => {
  const cv = e.target;
  if (!e.isIntersecting) { cv.width = cv.height = 0; cv.feito = 0; return; }
  if (cv.feito) return; cv.feito = 1;
  const w = Math.round((cv.clientWidth || 160) * dpr()), F = await faces(vestir(cv.carta), w);
  if (!cv.feito) return;
  cv.width = F.frente.width; cv.height = F.frente.height; cv.getContext('2d').drawImage(F.frente, 0, 0);
}), { rootMargin: '500px' });
const semAcento = s => s.normalize('NFKD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
const ordens = { recentes: (a, b) => b.quando - a.quando, raras: (a, b) => (a.platina.taxa ?? 101) - (b.platina.taxa ?? 101), horas: (a, b) => b.segundos - a.segundos, rapidas: (a, b) => (a.quando - a.inicio) - (b.quando - b.inicio), nome: (a, b) => a.jogo.localeCompare(b.jogo, 'pt-BR') };
const PARTE = { ultra: 'até 5% dos jogadores', muito: 'de 5% a 10%', rara: 'de 10% a 20%', comum: 'mais de 20%' };
const metal = k => `linear-gradient(100deg,${NIVEIS[k].metal.join(',')})`, platinas = n => `${n} ${n === 1 ? 'platina' : 'platinas'}`;
let nivelSel = null;
function el(tipo, texto, classe) { const e = document.createElement(tipo); if (texto != null) e.textContent = texto; if (classe) e.className = classe; return e; }
/** Quantas platinas há em cada raridade. Tocar em uma filtra o álbum; tocar de novo mostra tudo. */
function raridades() {
  const n = Object.fromEntries(Object.keys(NIVEIS).map(k => [k, cartas.filter(c => c.nivel === k).length]));
  if (!n[nivelSel]) nivelSel = null;
  $('proporcao').replaceChildren(...Object.keys(n).filter(k => n[k]).map(k => { const i = el('i'); i.style.flex = n[k]; i.style.background = metal(k); if (nivelSel && nivelSel !== k) i.style.opacity = 0.3; return i; }));
  $('niveis').classList.toggle('filtrando', !!nivelSel);
  const foco = document.activeElement?.dataset?.nivel;
  $('niveis').replaceChildren(...Object.entries(NIVEIS).map(([k, v]) => {
    const b = el('button'), faixa = el('span', null, 'faixa'), gemas = el('span', null, 'gemas'), conta = el('span', null, 'conta'), parte = Math.round(n[k] / cartas.length * 100);
    gemas.append(...Array.from({ length: v.gemas }, () => el('i'))); faixa.append(el('span', v.nome), gemas); faixa.style.background = metal(k);
    conta.append(el('b', n[k]), n[k] && !parte ? 'menos de 1%' : `${parte}% do total`); b.append(faixa, conta, el('small', PARTE[k]));
    b.dataset.nivel = k; b.disabled = !n[k]; b.ariaLabel = `${v.nome}: ${platinas(n[k])}`; b.setAttribute('aria-pressed', nivelSel === k);
    b.onclick = () => { nivelSel = nivelSel === k ? null : k; album(); }; return b;
  }));
  if (foco) $('niveis').querySelector(`[data-nivel=${foco}]`)?.focus({ preventScroll: true });
}
function album() {
  raridades();
  const q = semAcento($('busca').value.trim()), ordem = $('ordem').value, l = cartas.filter(c => (!nivelSel || c.nivel === nivelSel) && semAcento(c.jogo).includes(q)).sort(ordens[ordem]);
  visto.disconnect();
  const cartao = c => {
    const b = document.createElement('button'), cv = document.createElement('canvas');
    cv.carta = c; b.ariaLabel = `${c.jogo}, platina ${c.n}, ${pct(c.platina.taxa)} dos jogadores`; b.onclick = () => abrir(c); b.append(cv); visto.observe(cv); return b;
  };
  // "Por raridade" separa o álbum em grupos, um por nível.
  $('grade').replaceChildren(...(ordem !== 'raras' ? l.map(cartao) : Object.keys(NIVEIS).flatMap(k => {
    const g = l.filter(c => c.nivel === k); if (!g.length) return [];
    const h = el('h3', NIVEIS[k].nome + ' '); h.append(el('span', g.length)); return [h, ...g.map(cartao)];
  })));
  $('filtrado').hidden = !nivelSel || !l.length;
  if (nivelSel) { const s = l.reduce((t, c) => t + (c.segundos || 0), 0); $('resumoNivel').textContent = `${NIVEIS[nivelSel].nome}: ${platinas(l.length)}${s ? `, ${horas(s)} de jogo` : ''}`; }
  $('nada').hidden = l.length > 0;
}
$('verTodas').onclick = () => { nivelSel = null; album(); };
$('busca').oninput = $('ordem').onchange = album;
function pintar() { destaque(); album(); }
function tudo() { conta(); pintar(); }

/* Oficina: ver, animar e exportar */
const CORTE = ['lado', 'altura', 'zoom'];
const filmado = () => modo === 'acao' || modo === 'foto';
let modo = 'foto', lado = 'frente', tam = 480, formato = 'gif360', F = null, inicio = 0, tocando = true, viraDe = 0, viraEm = 0, trabalho = null, pedido = 0, aberto = null, fonteCapa = null;
const TAMANHOS = [[360, 'Leve'], [480, 'Médio'], [600, 'Grande']], LADOS = [['frente', 'Frente'], ['verso', 'Verso'], ['ambos', 'Os dois']];
async function abrir(c) {
  if (atual?.id !== c.id) { soltar(aberto); soltar(fonteCapa); aberto = fonteCapa = null; }
  atual = { ...vestir({ ...c, oficial: 'oficial' in c ? c.oficial : c.arte }), acao: estilos[c.id], clipe: atual?.id === c.id ? atual.clipe : null }; c = atual; F = null; $('tit').textContent = c.jogo; $('recado').textContent = '';
  if (!$('oficina').open) $('oficina').showModal();
  escolhas();
  const cv = $('visor'), w = Math.min(720, Math.round(cv.clientWidth * dpr())), meu = ++pedido; cv.width = w; cv.height = Math.round(w * 4 / 3);
  const [f, clipe] = await Promise.all([faces(c, Math.min(900, w)), c.clipe || lerClipe(c.id)]); if (meu !== pedido) return;
  if (clipe) { atual.clipe = clipe; escolhas(); }
  F = f; reiniciar();
}
function reiniciar() { inicio = performance.now(); tocando = !calmo.matches; if (!tocando) pintaVisor(modo === 'carta' ? 0 : repouso[modo]); }
function abas(id, itens, sel, muda) {
  $(id).replaceChildren(...itens.map(([v, t]) => { const b = document.createElement('button'); b.textContent = t; b.setAttribute('aria-pressed', v === sel); b.disabled = !!trabalho; b.onclick = () => { muda(v); $('recado').textContent = ''; escolhas(); reiniciar(); }; return b; }));
}
function escolhas() {
  abas('modos', [['foto', 'Foto viva'], ['acao', 'Filme de ação'], ...Object.entries(MODOS).map(([k, m]) => [k, m.nome]), ['carta', 'Parada']], modo, v => { modo = v; });
  if (modo === 'carta') abas('opcoes', LADOS, lado, v => { viraDe = lado === 'verso' ? 1 : 0; lado = v; viraEm = performance.now(); });
  else if (filmado()) abas('opcoes', [...(video ? [['mp4', 'Vídeo']] : []), ['gif360', 'GIF leve'], ['gif480', 'GIF médio']], formato, v => { formato = v; });
  else abas('opcoes', TAMANHOS, tam, v => { tam = v; });
  $('estilo').hidden = modo !== 'acao'; const troca = temCapa(atual?.id); $('troca').hidden = modo === 'acao'; $('quadro').hidden = !troca || (modo === 'carta' && lado === 'verso'); $('semCapa').hidden = !troca; $('capa').textContent = troca ? 'Trocar de novo' : 'Trocar imagem da carta'; $('porInstante').hidden = !fonteCapa?.video;
  if (troca) { $('qx').value = troca.x; $('qy').value = troca.y; $('qz').value = troca.zoom; }
  for (const k of ['capa', 'semCapa', 'instante', 'qx', 'qy', 'qz', 'acao', 'clipe', 'semClipe', 'golpe', ...CORTE]) $(k).disabled = !!trabalho;
  $('porEstilo').hidden = !!atual?.clipe; $('semClipe').hidden = !atual?.clipe; $('clipe').textContent = atual?.clipe ? 'Trocar clipe' : 'Usar meu clipe ou print'; $('ajuste').hidden = !aberto || !atual?.clipe; $('quandoGolpe').hidden = !aberto?.video;
  if (modo === 'acao' && atual) { const auto = acaoDe({ ...atual, acao: null }); $('acao').replaceChildren(...['', ...Object.keys(ACOES)].map(k => new Option(k ? NOMES[k] : `Automático (${NOMES[auto]})`, k))); $('acao').value = atual.acao || ''; }
  $('dica').textContent = filmado() ? (formato === 'mp4' ? 'Vídeo de 720 × 960, sem som. Melhor para WhatsApp e redes.' : 'O GIF é grande e mais travado.' + (video ? ' O vídeo fica mais leve e fluido.' : '')) : modo === 'carta' ? 'Imagem PNG com fundo transparente. Toque na carta para virar.' : `GIF de ${tam} × ${Math.round(tam * 4 / 3)}. Toque na carta para ver de novo.`;
  $('enviar').hidden = !nativo; $('salvar').hidden = !nativo && !baixar; $('salvar').className = nativo ? '' : 'cheio';
  $('salvar').textContent = nativo ? 'Salvar' : modo === 'carta' ? 'Baixar PNG' : filmado() && formato === 'mp4' ? 'Baixar vídeo' : 'Baixar GIF';
  $('acoes').hidden = !!trabalho; $('fazendo').hidden = !trabalho;
}
function pintaVisor(t) {
  const cv = $('visor'), g = cv.getContext('2d'), W = cv.width, H = cv.height; if (!F) return;
  if (modo !== 'carta') { pintarFilme(g, W, H, F, atual, modo, t); return; }
  g.fillStyle = F.cor.fundo; g.fillRect(0, 0, W, H);
  if (lado === 'ambos') { const h = W * 0.46 * 1.4; girar(g, F.frente, W * 0.26, H / 2, h, 0); girar(g, F.verso, W * 0.74, H / 2, h, 0); return; }
  const alvo = lado === 'verso' ? 1 : 0, k = calmo.matches ? 1 : Math.min(1, (performance.now() - viraEm) / 550), p = viraDe + (alvo - viraDe) * (1 - (1 - k) ** 3), a = p * Math.PI;
  girar(g, p < 0.5 ? F.frente : F.verso, W / 2, H / 2, H * 0.93, p < 0.5 ? a : a - Math.PI);
}
$('visor').onclick = () => { if (trabalho) return; if (modo === 'carta' && lado !== 'ambos') { viraDe = lado === 'verso' ? 1 : 0; lado = viraDe ? 'frente' : 'verso'; viraEm = performance.now(); escolhas(); if (calmo.matches) pintaVisor(0); } else { inicio = performance.now(); tocando = true; } };
function fechar() { trabalho?.abort(); pedido++; F = null; $('oficina').close(); }
$('fechar').onclick = fechar; $('oficina').oncancel = e => { e.preventDefault(); fechar(); };
window.voltar = () => { if (!$('oficina').open) return false; fechar(); return true; };
$('cancelar').onclick = () => trabalho?.abort();
$('acao').onchange = () => { const v = $('acao').value; atual = { ...atual, acao: v || undefined }; if (v) estilos[atual.id] = v; else delete estilos[atual.id]; try { localStorage.setItem(ESTILOS, JSON.stringify(estilos)); } catch { /* vale só agora */ } $('recado').textContent = ''; escolhas(); reiniciar(); };
/* Clipe da própria pessoa */
async function montarClipe(novo) {
  if (trabalho) return;
  const id = atual.id, meu = trabalho = new AbortController(); $('recado').textContent = 'Preparando o clipe…'; $('barra').value = 0; escolhas();
  let texto = '', a = null;
  try {
    a = novo ? await abrirArquivo(novo) : aberto; if (meu.signal.aborted) throw new DOMException('', 'AbortError');
    const q = await extrair(a, p => { $('barra').value = p; }, meu.signal);
    if (novo) { soltar(aberto); aberto = a; $('golpe').max = a.duracao; $('golpe').value = a.golpe; for (const k of CORTE) $(k).value = a[k]; }
    if (atual.id === id) atual = { ...atual, clipe: acaoDeClipe(q) };
    await guardarClipe(id, q).catch(() => { texto = 'O clipe vale só agora: faltou espaço para guardar.'; });
  } catch (e) { if (novo) soltar(a); texto = e.name === 'AbortError' ? 'Cancelado.' : 'Não consegui abrir esse arquivo. Tente um vídeo MP4 ou um print.'; }
  finally { trabalho = null; $('recado').textContent = texto; if ($('oficina').open) { escolhas(); if (F) reiniciar(); } }
}
$('clipe').onclick = () => $('arquivo').click();
$('arquivo').onchange = () => { const f = $('arquivo').files[0]; $('arquivo').value = ''; if (f) montarClipe(f); };
$('semClipe').onclick = () => { apagarClipe(atual.id); soltar(aberto); aberto = null; atual = { ...atual, clipe: null }; $('recado').textContent = ''; escolhas(); reiniciar(); };
/** Enquanto o dedo arrasta, mostra o quadro do golpe já recortado; ao soltar, refaz o filme. */
let buscando = false;
async function previa() {
  if (!aberto || trabalho || buscando) return;
  const a = aberto, cv = $('visor'); tocando = false; for (const k of ['golpe', ...CORTE]) a[k] = +$(k).value;
  buscando = true; try { if (a.video) await quadroEm(a, a.golpe); } catch { return; } finally { buscando = false; }
  if (a !== aberto || trabalho || tocando || !$('oficina').open || modo !== 'acao') return;
  recorte(cv.getContext('2d'), a, cv.width, cv.height); if (a.golpe !== +$('golpe').value) previa();
}
for (const k of ['golpe', ...CORTE]) {
  $(k).oninput = previa;
  $(k).onchange = async () => { if (!aberto) return; const a = aberto; while (buscando) await new Promise(ok => setTimeout(ok, 20)); if (a !== aberto) return; for (const n of ['golpe', ...CORTE]) a[n] = +$(n).value; montarClipe(); };
}
/* Imagem da carta escolhida pela pessoa */
async function repintar() {
  const c = atual = vestir(atual), cv = $('visor'), meu = ++pedido, f = await faces(c, Math.min(900, cv.width));
  if (meu !== pedido || !$('oficina').open) return; F = f; if (!tocando) pintaVisor(modo === 'carta' ? 0 : repouso[modo]);
}
/** Atualiza a miniatura e o destaque sem redesenhar o álbum todo. */
function espalhar(id) { for (const cv of $('grade').querySelectorAll('canvas')) if (cv.carta.id === id) { visto.unobserve(cv); cv.feito = 0; visto.observe(cv); } if (cartas[0]?.id === id) destaque(); }
const gravar = async id => { try { await guardarCapa(id); $('recado').textContent = 'Imagem guardada nesta carta.'; } catch { $('recado').textContent = 'A imagem vale só agora: faltou espaço para guardar.'; } espalhar(id); };
$('capa').onclick = () => $('arquivoCapa').click();
$('arquivoCapa').onchange = async () => {
  const f = $('arquivoCapa').files[0], id = atual.id; $('arquivoCapa').value = ''; if (!f || trabalho) return;
  $('recado').textContent = 'Abrindo…'; let a = null;
  try { a = await abrirArquivo(f); await trocar(id, a); } catch { soltar(a); $('recado').textContent = 'Não consegui abrir esse arquivo. Tente uma foto JPG ou PNG, ou um vídeo MP4.'; return; }
  if (atual.id === id && $('oficina').open) { soltar(fonteCapa); fonteCapa = a; $('instante').max = a.duracao; $('instante').value = a.golpe; if (lado === 'verso') lado = 'frente'; escolhas(); await repintar(); } else soltar(a);
  await gravar(id);
};
$('semCapa').onclick = () => { const id = atual.id; tirarCapa(id); soltar(fonteCapa); fonteCapa = null; $('recado').textContent = 'A imagem original voltou.'; escolhas(); repintar(); espalhar(id); };
let espera = 0;
for (const k of ['qx', 'qy', 'qz']) {
  $(k).oninput = () => { cancelAnimationFrame(espera); espera = requestAnimationFrame(() => { enquadrar(atual.id, +$('qx').value, +$('qy').value, +$('qz').value); repintar(); }); };
  $(k).onchange = () => { cancelAnimationFrame(espera); enquadrar(atual.id, +$('qx').value, +$('qy').value, +$('qz').value); repintar(); gravar(atual.id); };
}
$('instante').onchange = async () => { const id = atual.id, o = temCapa(id); if (!fonteCapa || !o) return; fonteCapa.golpe = +$('instante').value; try { await trocar(id, fonteCapa, { x: o.x, y: o.y, zoom: o.zoom }); } catch { return; } await repintar(); gravar(id); };
const base64 = b => new Promise((ok, nao) => { const r = new FileReader(); r.onload = () => ok(r.result.split(',')[1]); r.onerror = nao; r.readAsDataURL(b); });
async function exportar(enviar) {
  if (trabalho) return;
  const c = atual, meu = trabalho = new AbortController(); $('recado').textContent = ''; $('barra').value = 0; escolhas();
  let texto = '';
  try {
    const png = modo === 'carta', mp4 = filmado() && formato === 'mp4', ext = png ? 'png' : mp4 ? 'mp4' : 'gif', b = png ? await gerarPng(c, lado) : mp4 ? await gerarVideo(c, modo, p => { $('barra').value = p; }, meu.signal) : await gerarGif(c, modo, filmado() ? +formato.slice(3) : tam, p => { $('barra').value = p; }, meu.signal);
    if (meu.signal.aborted) throw new DOMException('', 'AbortError');
    const nome = `platina-${semAcento(c.jogo).replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || c.n}-${png ? lado : modo === 'acao' ? c.clipe ? 'clipe' : acaoDe(c) : modo}.${ext}`;
    const peso = (b.size / 1048576).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + ' MB';
    if (nativo) {
      const r = (enviar ? nativo.compartilhar : nativo.salvar).call(nativo, nome, b.type, await base64(b));
      texto = r === 'ok' ? (enviar ? '' : `Salvo em ${mp4 ? 'Filmes' : 'Imagens'}/Platideck (${peso}).`) : 'O celular não conseguiu gravar o arquivo. Veja se há espaço livre.';
    } else { await baixar.save({ filename: nome, data: b }); texto = `Pronto (${peso}).`; }
  } catch (e) { texto = e.name === 'AbortError' ? 'Cancelado.' : nativo ? filmado() && formato === 'mp4' ? 'Não deu para gerar o vídeo neste celular. Tente o GIF leve.' : 'Não deu para gerar o arquivo. Tente o tamanho Leve.' : 'O arquivo não foi salvo.'; }
  finally { trabalho = null; $('recado').textContent = texto; escolhas(); if (F) reiniciar(); }
}
$('enviar').onclick = () => exportar(true); $('salvar').onclick = () => exportar(false);

function laco(agora) {
  if ($('oficina').open) {
    if (F && tocando && !trabalho) {
      const s = modo === 'carta' ? 1 : duracao(atual, modo), p = (agora - inicio) / 1000 / s;
      pintaVisor(Math.max(0, p % 1));
      if (calmo.matches && p >= 1) { tocando = false; pintaVisor(modo === 'carta' ? 0 : repouso[modo]); }
    }
  } else if (!calmo.matches && heroiF && scrollY < innerHeight) {
    const alvo = mira || Math.sin(agora / 1600) * 0.16; ang += (alvo - ang) * 0.08; pintaHeroi();
  }
  requestAnimationFrame(laco);
}
let larg = innerWidth;
addEventListener('resize', () => { if (innerWidth === larg) return; larg = innerWidth; destaque(); if ($('oficina').open && !trabalho) abrir(atual); });
podeVideo().then(v => { video = !!v; if (video) formato = 'mp4'; if ($('oficina').open) escolhas(); });
tudo(); requestAnimationFrame(laco);
lerCapas().then(() => { if (cartas.some(c => temCapa(c.id))) pintar(); });
if (nativo?.conectado()) buscar();
if (!nativo) window.claude?.use?.('downloads').then(d => { baixar = d; escolhas(); }).catch(() => {});
