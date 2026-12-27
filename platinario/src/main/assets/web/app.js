import { faces, esquecer, data, pct, horas, tela, NIVEIS, CW, CH, faixaRaridade, duracao as ate, CORES_TROFEU } from './carta.js';
import { girar, MODOS, repouso } from './anim.js';
import { pintar as pintarFilme, duracao } from './epico.js';
import { ACOES, NOMES, acaoDe } from './elenco.js';
import { gerarVideo, gravarVideo, podeVideo } from './video.js';
import { vestir, temCapa, trocar, enquadrar, guardarCapa, tirarCapa, esquecerCapas, lerCapas } from './capa.js';
import { abrirArquivo, quadroEm, soltar, extrair, guardarClipe, lerClipe, apagarClipe, acaoDeClipe } from './clipe.js';
import { criarVitrine } from './vitrine.js';
import { criarEnquadre } from './enquadre.js';
import { criarLivro } from './livro.js';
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

/* Meus números: painel separado, que abre e fecha */
const NUMEROS = 'platinario.numeros';
let numerosAbertos = false; try { numerosAbertos = localStorage.getItem(NUMEROS) === '1'; } catch { /* começa fechado */ }
function totais() {
  const h = cartas.reduce((t, c) => t + (c.segundos || 0), 0), melhor = (f, l) => l.reduce((a, b) => !a || f(b) < f(a) ? b : a, null);
  return { h, comTempo: cartas.filter(c => c.segundos), rara: melhor(c => c.platina.taxa, cartas.filter(c => c.platina.taxa != null)), longa: melhor(c => -c.segundos, cartas.filter(c => c.segundos)), rapida: melhor(c => c.quando - c.inicio, cartas.filter(c => c.inicio && c.quando > c.inicio)) };
}
function numeros() {
  const t = totais(), n = v => v.toLocaleString('pt-BR'), sem = cartas.length - t.comTempo.length, ano = new Date(Math.max(...cartas.map(c => c.quando))).getFullYear();
  const item = (valor, texto, carta) => { const e = el(carta ? 'button' : 'div'); e.append(el('b', valor), texto); if (carta) { e.append(el('em', carta.jogo)); e.onclick = () => abrir(carta); } return e; };
  const tacas = el('div', null, 'tacas'); for (const [k, nome] of [['gold', 'de ouro'], ['silver', 'de prata'], ['bronze', 'de bronze']]) { const e = el('span'), b = el('strong', n(cartas.reduce((s, c) => s + c.trofeus.filter(x => x.g === k && x.q).length, 0))); b.style.setProperty('--cor', CORES_TROFEU[k]); e.append(b, ' ' + nome); tacas.append(e); } tacas.append('nos jogos platinados');
  $('emResumo').textContent = platinas(cartas.length) + (t.h ? `, ${horas(t.h)}` : '');
  $('resumo').replaceChildren(...[
    item(n(cartas.length), cartas.length === 1 ? 'platina' : 'platinas'),
    item(horas(t.h), 'nos jogos platinados' + (t.h && sem ? `, sem contar ${sem} ${sem === 1 ? 'jogo' : 'jogos'} sem tempo na Sony` : '')),
    item(t.comTempo.length ? horas(t.h / t.comTempo.length) : '–', 'em média por platina'),
    item(n(cartas.filter(c => new Date(c.quando).getFullYear() === ano).length), `em ${ano}`),
    t.rara && item(pct(t.rara.platina.taxa), 'a mais rara', t.rara), t.longa && item(horas(t.longa.segundos), 'a mais longa', t.longa), t.rapida && item(ate(t.rapida), 'a mais rápida, do primeiro troféu à platina', t.rapida), tacas,
  ].filter(Boolean));
  $('resumo').hidden = !numerosAbertos; $('verNumeros').setAttribute('aria-expanded', numerosAbertos);
}
$('verNumeros').onclick = () => { numerosAbertos = !numerosAbertos; try { localStorage.setItem(NUMEROS, numerosAbertos ? '1' : '0'); } catch { /* vale só agora */ } numeros(); };

/* Destaque */
let heroiF = null, mira = 0, ang = 0;
async function destaque() {
  const c = cartas[0]; if (!c) return;
  $('quando').textContent = 'Última platina, ' + data(c.quando);
  $('nome').textContent = c.jogo; $('detalhe').textContent = c.platina.detalhe;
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
async function miniatura(cv, larg, vale = () => true) {
  const v = cv.vez = (cv.vez || 0) + 1, F = await faces(vestir(cv.carta), Math.round(larg * dpr())); if (v !== cv.vez || !vale()) return;
  cv.width = F.frente.width; cv.height = F.frente.height; cv.getContext('2d').drawImage(F.frente, 0, 0);
}
const visto = new IntersectionObserver(l => l.forEach(async e => {
  const cv = e.target;
  if (!e.isIntersecting) { cv.width = cv.height = 0; cv.feito = 0; return; }
  if (cv.feito) return; cv.feito = 1;
  miniatura(cv, cv.clientWidth || 160, () => cv.feito);
}), { rootMargin: '500px' });
const semAcento = s => s.normalize('NFKD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
const ordens = { recentes: (a, b) => b.quando - a.quando, raras: (a, b) => (a.platina.taxa ?? 101) - (b.platina.taxa ?? 101), horas: (a, b) => b.segundos - a.segundos, rapidas: (a, b) => (a.quando - a.inicio) - (b.quando - b.inicio), nome: (a, b) => a.jogo.localeCompare(b.jogo, 'pt-BR') };
const PARTE = { ultra: 'até 5% dos jogadores', muito: 'de 5% a 15%', rara: 'de 15% a 50%', comum: 'mais de 50%' };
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
    b.onclick = () => { nivelSel = nivelSel === k ? null : k; album('cartas'); }; return b;
  }));
  if (foco) $('niveis').querySelector(`[data-nivel=${foco}]`)?.focus({ preventScroll: true });
}
const rotulo = c => `${c.jogo}, platina ${c.n}, ${pct(c.platina.taxa)} dos jogadores`;
/* Duas formas de ver a mesma seleção: lista ou livro */
const VISAO = 'platinario.visao';
let visao = 'lista', capitulo = 'raridade';
try { const v = JSON.parse(localStorage.getItem(VISAO)); if (v?.visao === 'album') visao = 'album'; if (['raridade', 'ano', 'console', 'tudo'].includes(v?.capitulo)) capitulo = v.capitulo; } catch { /* começa na lista */ }
const lembrar = () => { try { localStorage.setItem(VISAO, JSON.stringify({ visao, capitulo })); } catch { /* vale só agora */ } };
const livro = criarLivro($('tomo'), {
  pinta: miniatura, rotulo, abrir: c => abrir(c),
  mudou(p, total, n) { $('pagina').textContent = n > 1 && p + 1 < total ? `${p + 1} e ${p + 2} de ${total}` : `${p + 1} de ${total}`; $('antes').disabled = p === 0; $('depois').disabled = p + n >= total; $('indice').disabled = p === 0; },
});
function separar(l) {
  if (capitulo === 'raridade') return Object.keys(NIVEIS).map(k => ({ nome: NIVEIS[k].nome, fundo: metal(k), cartas: l.filter(c => c.nivel === k) })).filter(x => x.cartas.length);
  if (capitulo === 'tudo') return [{ nome: 'Todas as platinas', cartas: l }];
  const g = new Map(); for (const c of l) { const k = capitulo === 'ano' ? String(new Date(c.quando).getFullYear()) : c.plataforma; if (!g.has(k)) g.set(k, []); g.get(k).push(c); }
  return [...g].sort((a, b) => b[0].localeCompare(a[0], 'pt-BR', { numeric: true })).map(([nome, cartas]) => ({ nome, cartas }));
}
function album(onde) {
  raridades();
  const q = semAcento($('busca').value.trim()), ordem = $('ordem').value, l = cartas.filter(c => (!nivelSel || c.nivel === nivelSel) && semAcento(c.jogo).includes(q)).sort(ordens[ordem]);
  visto.disconnect();
  const cartao = c => {
    const b = document.createElement('button'), cv = document.createElement('canvas');
    cv.carta = c; b.ariaLabel = rotulo(c); b.onclick = () => abrir(c); b.append(cv); visto.observe(cv); return b;
  };
  // "Por raridade" separa o álbum em grupos, um por nível.
  const emLivro = visao === 'album'; $('grade').hidden = emLivro; $('livro').hidden = !emLivro || !l.length; $('capitulos').hidden = !emLivro; $('capitulos').value = capitulo;
  for (const b of $('chave').children) b.setAttribute('aria-pressed', b.dataset.visao === visao);
  if (emLivro) { $('grade').replaceChildren(); if (l.length) { const h = l.reduce((t, c) => t + (c.segundos || 0), 0); livro.montar(separar(l), nivelSel ? NIVEIS[nivelSel].nome : 'Minha coleção', platinas(l.length) + (h ? `, ${horas(h)} de jogo` : ''), onde); } else livro.fechar(); }
  else livro.fechar();
  if (!emLivro) $('grade').replaceChildren(...(ordem !== 'raras' ? l.map(cartao) : Object.keys(NIVEIS).flatMap(k => {
    const g = l.filter(c => c.nivel === k); if (!g.length) return [];
    const h = el('h3', NIVEIS[k].nome + ' '); h.append(el('span', g.length)); return [h, ...g.map(cartao)];
  })));
  $('filtrado').hidden = !nivelSel || !l.length;
  if (nivelSel) { const s = l.reduce((t, c) => t + (c.segundos || 0), 0); $('resumoNivel').textContent = `${NIVEIS[nivelSel].nome}: ${platinas(l.length)}${s ? `, ${horas(s)} de jogo` : ''}`; }
  $('nada').hidden = l.length > 0;
}
$('verTodas').onclick = () => { nivelSel = null; album('indice'); };
$('busca').oninput = () => album('cartas'); $('ordem').onchange = () => album();
$('capitulos').onchange = () => { capitulo = $('capitulos').value; lembrar(); album('indice'); };
for (const b of $('chave').children) b.onclick = () => { if (visao === b.dataset.visao) return; visao = b.dataset.visao; lembrar(); album('indice'); };
$('antes').onclick = () => livro.virar(-1); $('depois').onclick = () => livro.virar(1); $('indice').onclick = () => livro.ir(0);
addEventListener('resize', () => { if (visao === 'album') livro.redimensionar(); });
function pintar() { destaque(); numeros(); album(); }
function tudo() { conta(); pintar(); }

/* Oficina: ver, animar e exportar */
const filmado = () => modo === 'acao' || modo === 'foto';
let modo = 'foto', lado = 'frente', tam = 480, formato = 'gif360', F = null, inicio = 0, tocando = true, viraDe = 0, viraEm = 0, trabalho = null, pedido = 0, aberto = null, fonteCapa = null;
const TAMANHOS = [[360, 'Leve'], [480, 'Médio'], [600, 'Grande']], LADOS = [['frente', 'Frente'], ['verso', 'Verso'], ['ambos', 'Os dois']];
function medirVisor() { const cv = $('visor'), w = Math.min(720, Math.round(cv.clientWidth * dpr())); cv.width = w; cv.height = Math.round(w * 4 / 3); return w; }
async function abrir(c) {
  if (atual?.id !== c.id) { soltar(aberto); soltar(fonteCapa); aberto = fonteCapa = null; }
  atual = { ...vestir({ ...c, oficial: 'oficial' in c ? c.oficial : c.arte }), acao: estilos[c.id], clipe: atual?.id === c.id ? atual.clipe : null }; c = atual; F = null; $('tit').textContent = c.jogo; $('recado').textContent = '';
  if (!$('oficina').open) $('oficina').showModal();
  escolhas();
  const w = medirVisor(), meu = ++pedido;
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
  $('estilo').hidden = modo !== 'acao'; const troca = temCapa(atual?.id); $('troca').hidden = modo === 'acao'; $('enquadra').hidden = !troca; $('enquadraClipe').hidden = !aberto || !atual?.clipe; $('semCapa').hidden = !troca; $('capa').textContent = troca ? 'Trocar de novo' : 'Trocar imagem da carta';
  for (const k of ['capa', 'semCapa', 'enquadra', 'enquadraClipe', 'acao', 'clipe', 'semClipe']) $(k).disabled = !!trabalho;
  $('porEstilo').hidden = !!atual?.clipe; $('semClipe').hidden = !atual?.clipe; $('clipe').textContent = atual?.clipe ? 'Trocar clipe' : 'Usar meu clipe ou print';
  if (modo === 'acao' && atual) { const auto = acaoDe({ ...atual, acao: null }); $('acao').replaceChildren(...['', ...Object.keys(ACOES)].map(k => new Option(k ? NOMES[k] : `Automático (${NOMES[auto]})`, k))); $('acao').value = atual.acao || ''; }
  $('dica').textContent = filmado() ? (formato === 'mp4' ? 'Vídeo de 720 × 960, sem som. Melhor para WhatsApp e redes.' : 'O GIF é grande e mais travado.' + (video ? ' O vídeo fica mais leve e fluido.' : '')) : modo === 'carta' ? 'Imagem PNG com fundo transparente. Toque na carta para virar.' : `GIF de ${tam} × ${Math.round(tam * 4 / 3)}. Toque na carta para ver de novo.`;
  if (modo === 'acao' && atual?.clipe && !aberto) $('dica').textContent += ' Para enquadrar de novo, escolha o clipe outra vez em Trocar clipe.';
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
$('visor').onclick = () => { if (trabalho || ed) return; if (modo === 'carta' && lado !== 'ambos') { viraDe = lado === 'verso' ? 1 : 0; lado = viraDe ? 'frente' : 'verso'; viraEm = performance.now(); escolhas(); if (calmo.matches) pintaVisor(0); } else { inicio = performance.now(); tocando = true; } };
function fechar() { if (ed) desistir(); trabalho?.abort(); pedido++; F = null; $('oficina').close(); }
$('fechar').onclick = fechar; $('oficina').oncancel = e => { e.preventDefault(); if (ed) desistir(); else fechar(); };
window.voltar = () => { if (vitrine.aberta()) { vitrine.fechar(); return true; } if (!$('oficina').open) return false; if (ed) desistir(); else fechar(); return true; };
$('cancelar').onclick = () => trabalho?.abort();
$('acao').onchange = () => { const v = $('acao').value; atual = { ...atual, acao: v || undefined }; if (v) estilos[atual.id] = v; else delete estilos[atual.id]; try { localStorage.setItem(ESTILOS, JSON.stringify(estilos)); } catch { /* vale só agora */ } $('recado').textContent = ''; escolhas(); reiniciar(); };
/* Enquadrar: a pessoa mexe direto na imagem e nada muda na carta até tocar em Pronto */
let ed = null;
const areaArte = () => { const cv = $('visor'), k = cv.height * 0.96 / CH, x = (cv.width - CW * k) / 2, y = cv.height * 0.02; return { k, ox: x, oy: y, x: x + 22 * k, y: y + 22 * k, w: 706 * k, h: 650 * k }; };
const areaEd = () => ed.clipe ? { x: 0, y: 0, w: $('visor').width, h: $('visor').height } : areaArte();
const enquadre = criarEnquadre($('visor'), areaEd, () => {
  const cv = $('visor'), g = cv.getContext('2d'), a = areaEd(); g.fillStyle = F?.cor.fundo || '#03211f'; g.fillRect(0, 0, cv.width, cv.height); enquadre.desenhar(g, a);
  if (ed.clipe || !F) return;
  g.save(); g.translate(a.ox, a.oy); g.scale(a.k, a.k); g.drawImage(F.vazada, 0, 0, CW, CH); faixaRaridade(g, atual, NIVEIS[atual.nivel].gemas); g.restore();
});
/** `arquivo` é a foto ou o vídeo aberto; sem ele, ajusta a imagem já guardada. */
async function editar(e) {
  const v = e.arquivo?.video; if (v) await quadroEm(e.arquivo, e.golpe); else e.fonte ||= e.arquivo.foto; e.fonte ||= v;
  ed = e; tocando = false; $('oficina').classList.add('editando'); $('edicao').hidden = false; $('oficina').scrollTop = 0;
  $('comoAjustar').textContent = matchMedia('(pointer:coarse)').matches ? 'Arraste a imagem com um dedo para mover. Use dois dedos para aproximar ou afastar.' : 'Arraste a imagem para mover. Use a roda do mouse para aproximar ou afastar.';
  $('porTempo').hidden = !v; $('nomeTempo').textContent = e.clipe ? 'Momento do golpe' : 'Momento'; if (v) { $('tempo').max = e.arquivo.duracao; $('tempo').value = e.golpe; }
  $('visor').tabIndex = 0; $('visor').ariaLabel = 'Imagem para enquadrar'; medirVisor(); enquadre.comecar(e); $('visor').focus({ preventScroll: true });
}
function sairDaEdicao() { const e = ed; ed = null; enquadre.parar(); $('oficina').classList.remove('editando'); $('edicao').hidden = true; $('visor').removeAttribute('tabindex'); $('visor').removeAttribute('aria-label'); medirVisor(); return e; }
function desistir() { const e = sairDaEdicao(); if (e.novo) soltar(e.arquivo); $('recado').textContent = ''; escolhas(); reiniciar(); }
$('desistir').onclick = desistir;
$('mais').onclick = () => enquadre.aproximar(1.15); $('menos').onclick = () => enquadre.aproximar(1 / 1.15);
$('centro').onclick = () => { Object.assign(ed, { x: 0.5, y: 0.5, zoom: 1 }); enquadre.pedir(); };
let buscando = false;
$('tempo').oninput = async () => {
  if (!ed) return; const e = ed; e.golpe = +$('tempo').value; if (buscando) return;
  buscando = true; try { let t; do { t = e.golpe; await quadroEm(e.arquivo, t); if (ed === e) enquadre.pedir(); } while (ed === e && t !== e.golpe); } catch { /* fica no quadro anterior */ } finally { buscando = false; }
};
$('pronto').onclick = async () => {
  const e = sairDaEdicao(), id = atual.id; escolhas();
  if (e.clipe) { montarClipe(e); return; }
  try {
    if (e.arquivo) { e.arquivo.golpe = e.golpe; await trocar(id, e.arquivo, { x: e.x, y: e.y, zoom: e.zoom }); if (e.novo) { soltar(fonteCapa); fonteCapa = e.arquivo; } } else enquadrar(id, e.x, e.y, e.zoom);
  } catch { if (e.novo) soltar(e.arquivo); $('recado').textContent = 'Não consegui usar essa imagem. Tente outra.'; reiniciar(); return; }
  if (atual.id === id && $('oficina').open) { escolhas(); await repintar(); reiniciar(); }
  await gravar(id);
};
async function escolher(campo, abrirCom) {
  const f = campo.files[0], id = atual.id; campo.value = ''; if (!f || trabalho || ed) return;
  $('recado').textContent = 'Abrindo…'; let a = null;
  try { a = await abrirArquivo(f); if (atual.id !== id || !$('oficina').open || trabalho || ed) { soltar(a); return; } await editar({ arquivo: a, novo: true, golpe: a.golpe, ...abrirCom }); }
  catch { soltar(a); $('recado').textContent = 'Não consegui abrir esse arquivo. Tente uma foto JPG ou PNG, ou um vídeo MP4.'; }
}

/* Clipe da própria pessoa */
async function montarClipe(e) {
  if (trabalho) return;
  const id = atual.id, a = e.arquivo, antes = { golpe: a.golpe, lado: a.lado, altura: a.altura, zoom: a.zoom }, meu = trabalho = new AbortController(); $('recado').textContent = 'Preparando o clipe…'; $('barra').value = 0; escolhas();
  Object.assign(a, { golpe: e.golpe, lado: e.x, altura: e.y, zoom: e.zoom }); let texto = '';
  try {
    const q = await extrair(a, p => { $('barra').value = p; }, meu.signal);
    if (e.novo) { soltar(aberto); aberto = a; }
    if (atual.id === id) atual = { ...atual, clipe: acaoDeClipe(q) };
    await guardarClipe(id, q).catch(() => { texto = 'O clipe vale só agora: faltou espaço para guardar.'; });
  } catch (x) { if (e.novo) soltar(a); else Object.assign(a, antes); texto = x.name === 'AbortError' ? 'Cancelado.' : 'Não consegui preparar esse clipe. Tente um vídeo MP4 ou um print.'; }
  finally { trabalho = null; $('recado').textContent = texto; if ($('oficina').open) { escolhas(); if (F) reiniciar(); } }
}
$('clipe').onclick = () => $('arquivo').click();
$('arquivo').onchange = () => escolher($('arquivo'), { clipe: true, x: 0.5, y: 0.5, zoom: 1 });
$('enquadraClipe').onclick = () => editar({ clipe: true, arquivo: aberto, golpe: aberto.golpe, x: aberto.lado, y: aberto.altura, zoom: aberto.zoom });
$('semClipe').onclick = () => { apagarClipe(atual.id); soltar(aberto); aberto = null; atual = { ...atual, clipe: null }; $('recado').textContent = ''; escolhas(); reiniciar(); };
/* Imagem da carta escolhida pela pessoa */
async function repintar() {
  const c = atual = vestir(atual), cv = $('visor'), meu = ++pedido, f = await faces(c, Math.min(900, cv.width));
  if (meu !== pedido || !$('oficina').open) return; F = f; if (!tocando) pintaVisor(modo === 'carta' ? 0 : repouso[modo]);
}
/** Atualiza a miniatura e o destaque sem redesenhar o álbum todo. */
function espalhar(id) { for (const cv of $('grade').querySelectorAll('canvas')) if (cv.carta.id === id) { visto.unobserve(cv); cv.feito = 0; visto.observe(cv); } livro.repintar(id); if (cartas[0]?.id === id) destaque(); }
const gravar = async id => { try { await guardarCapa(id); $('recado').textContent = 'Imagem guardada nesta carta.'; } catch { $('recado').textContent = 'A imagem vale só agora: faltou espaço para guardar.'; } espalhar(id); };
$('capa').onclick = () => $('arquivoCapa').click();
$('arquivoCapa').onchange = () => { if (lado !== 'frente') lado = 'frente'; escolher($('arquivoCapa'), { x: 0.5, y: 0.3, zoom: 1 }); };
$('enquadra').onclick = () => { const o = temCapa(atual.id); lado = 'frente'; editar({ x: o.x, y: o.y, zoom: o.zoom, ...(fonteCapa?.video ? { arquivo: fonteCapa, golpe: fonteCapa.golpe } : { fonte: o.foto }) }); };
$('semCapa').onclick = () => { const id = atual.id; tirarCapa(id); soltar(fonteCapa); fonteCapa = null; $('recado').textContent = 'A imagem original voltou.'; escolhas(); repintar(); espalhar(id); };
const base64 = b => new Promise((ok, nao) => { const r = new FileReader(); r.onload = () => ok(r.result.split(',')[1]); r.onerror = nao; r.readAsDataURL(b); });
const pesoDe = b => (b.size / 1048576).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + ' MB';
/** Entrega o arquivo pronto ao celular ou ao navegador e devolve o recado. */
async function entregar(b, nome, enviar) {
  if (!nativo) { await baixar.save({ filename: nome, data: b }); return `Pronto (${pesoDe(b)}).`; }
  const r = (enviar ? nativo.compartilhar : nativo.salvar).call(nativo, nome, b.type, await base64(b));
  return r === 'ok' ? (enviar ? '' : `Salvo em ${b.type.startsWith('video/') ? 'Filmes' : 'Imagens'}/Platideck (${pesoDe(b)}).`) : 'O celular não conseguiu gravar o arquivo. Veja se há espaço livre.';
}
const vitrine = criarVitrine({ cartas: () => cartas, totais, entregar, temVideo: () => video, gravarVideo, aparelho: !!nativo, podeBaixar: () => !!nativo || !!baixar, metalDe: k => NIVEIS[k].metal, nivelAtual: () => nivelSel, vigia: visto, rotulo });
$('exportarColecao').onclick = () => vitrine.abrir();
async function exportar(enviar) {
  if (trabalho) return;
  const c = atual, meu = trabalho = new AbortController(); $('recado').textContent = ''; $('barra').value = 0; escolhas();
  let texto = '';
  try {
    const png = modo === 'carta', mp4 = filmado() && formato === 'mp4', ext = png ? 'png' : mp4 ? 'mp4' : 'gif', b = png ? await gerarPng(c, lado) : mp4 ? await gerarVideo(c, modo, p => { $('barra').value = p; }, meu.signal) : await gerarGif(c, modo, filmado() ? +formato.slice(3) : tam, p => { $('barra').value = p; }, meu.signal);
    if (meu.signal.aborted) throw new DOMException('', 'AbortError');
    const nome = `platina-${semAcento(c.jogo).replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || c.n}-${png ? lado : modo === 'acao' ? c.clipe ? 'clipe' : acaoDe(c) : modo}.${ext}`;
    texto = await entregar(b, nome, enviar);
  } catch (e) { texto = e.name === 'AbortError' ? 'Cancelado.' : nativo ? filmado() && formato === 'mp4' ? 'Não deu para gerar o vídeo neste celular. Tente o GIF leve.' : 'Não deu para gerar o arquivo. Tente o tamanho Leve.' : 'O arquivo não foi salvo.'; }
  finally { trabalho = null; $('recado').textContent = texto; escolhas(); if (F) reiniciar(); }
}
$('enviar').onclick = () => exportar(true); $('salvar').onclick = () => exportar(false);

function laco(agora) {
  if ($('oficina').open) {
    if (F && tocando && !trabalho && !ed) {
      const s = modo === 'carta' ? 1 : duracao(atual, modo), p = (agora - inicio) / 1000 / s;
      pintaVisor(Math.max(0, p % 1));
      if (calmo.matches && p >= 1) { tocando = false; pintaVisor(modo === 'carta' ? 0 : repouso[modo]); }
    }
  } else if (!calmo.matches && !vitrine.aberta() && heroiF && scrollY < innerHeight) {
    const alvo = mira || Math.sin(agora / 1600) * 0.16; ang += (alvo - ang) * 0.08; pintaHeroi();
  }
  requestAnimationFrame(laco);
}
let larg = innerWidth;
addEventListener('resize', () => { if (innerWidth === larg) return; larg = innerWidth; destaque(); if (ed) { medirVisor(); enquadre.pedir(); } else if ($('oficina').open && !trabalho) abrir(atual); });
podeVideo().then(v => { video = !!v; if (video) formato = 'mp4'; if ($('oficina').open) escolhas(); });
tudo(); requestAnimationFrame(laco);
lerCapas().then(() => { if (cartas.some(c => temCapa(c.id))) pintar(); });
if (nativo?.conectado()) buscar();
if (!nativo) window.claude?.use?.('downloads').then(d => { baixar = d; escolhas(); }).catch(() => {});
