// Busca as platinas nos servidores da PlayStation. O app Android põe o acesso em cada pedido a /psn/.
export class ErroPsn extends Error { constructor(status) { super('PSN ' + status); this.status = status; } }
async function pedir(caminho) {
  const r = await fetch('/psn/' + caminho);
  if (!r.ok) throw new ErroPsn(r.status);
  return r.json();
}
async function paginas(caminho, campo, limite) {
  const tudo = [];
  for (let off = 0; off != null;) {
    const j = await pedir(`${caminho}${caminho.includes('?') ? '&' : '?'}limit=${limite}&offset=${off}`);
    tudo.push(...(j[campo] || []));
    off = j.nextOffset > off ? j.nextOffset : null;
  }
  return tudo;
}
export const limpar = s => s.normalize('NFKD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/[™®©]|trophies|trofeus|\btm\b/g, '').replace(/[^a-z0-9]+/g, ' ').trim();
export function segundos(iso) {
  const m = /^P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)(?:\.\d+)?S)?$/.exec(iso || '');
  return m ? (+m[1] || 0) * 86400 + (+m[2] || 0) * 3600 + (+m[3] || 0) * 60 + (+m[4] || 0) : 0;
}
export const imagem = u => u ? '/img?u=' + encodeURIComponent(u.replace(/^http:/, 'https:')) : null;
export const nivel = (taxa, raro) => ['ultra', 'muito', 'rara', 'comum'][raro ?? (taxa == null ? 3 : taxa <= 5 ? 0 : taxa <= 10 ? 1 : taxa <= 20 ? 2 : 3)];
const familia = p => p.includes('PS5') ? 'ps5' : p.includes('PS4') ? 'ps4' : 'outro';
const generos = j => [...(j?.concept?.genres || []), ...(j?.concept?.localizedGenres || []), ...(j?.genres || [])].map(g => typeof g === 'string' ? g : g?.name || g?.key || '').join(',');
function arteDoJogo(j) {
  const l = [...(j.concept?.media?.images || []), ...(j.media?.images || [])];
  for (const tipo of ['GAMEHUB_COVER_ART', 'PORTRAIT_BANNER', 'FOUR_BY_THREE_BANNER', 'MASTER']) { const i = l.find(x => x.type === tipo); if (i) return i.url; }
  return j.imageUrl;
}
export function montar(t, defs, ganhos, jogo) {
  const g = new Map(ganhos.trophies.map(x => [x.trophyId, x]));
  const base = defs.trophies.filter(d => (d.trophyGroupId ?? 'default') === 'default').map(d => ({ d, e: g.get(d.trophyId) || {} }));
  const p = base.find(x => x.d.trophyType === 'platinum');
  const quando = Date.parse(p?.e.earnedDateTime);
  if (!p || !quando) return null;
  const trofeus = base.filter(x => x.e.earned).map(({ d, e }) => ({ n: d.trophyName || 'Troféu', g: d.trophyType, q: Date.parse(e.earnedDateTime) || null, r: e.trophyEarnedRate == null ? null : +e.trophyEarnedRate }));
  const taxa = p.e.trophyEarnedRate == null ? null : +p.e.trophyEarnedRate;
  return {
    id: t.npCommunicationId, versao: t.trophySetVersion, jogo: t.trophyTitleName.replace(/\s+(Trophies|Troféus)$/i, '').trim(),
    plataforma: t.trophyTitlePlatform.split(',').join(' / '), quando, inicio: Math.min(...trofeus.map(x => x.q).filter(Boolean)),
    segundos: jogo ? segundos(jogo.playDuration) : 0, nivel: nivel(taxa, p.e.trophyRare), genero: generos(jogo),
    arte: imagem((jogo && arteDoJogo(jogo)) || t.trophyTitleIconUrl), icone: imagem(p.d.trophyIconUrl),
    platina: { nome: p.d.trophyName || 'Platina', detalhe: p.d.trophyDetail || '', taxa }, trofeus,
  };
}
async function emparelhar(platinas, jogos) {
  const por = new Map(), livres = new Set(jogos), achados = new Map();
  for (const j of jogos) { const k = limpar(j.name || '') + '|' + (/ps5/.test(j.category) ? 'ps5' : 'ps4'); por.set(k, [...(por.get(k) || []), j]); }
  const falta = [];
  for (const t of platinas) {
    const l = por.get(limpar(t.trophyTitleName) + '|' + familia(t.trophyTitlePlatform));
    if (l?.length === 1) { achados.set(t.npCommunicationId, l[0]); livres.delete(l[0]); }
    else if (familia(t.trophyTitlePlatform) !== 'outro') falta.push(t.npCommunicationId);
  }
  // Nome diferente ou repetido: pergunta à Sony qual lista de troféus é de cada jogo, de 5 em 5.
  const fila = [...livres], quer = new Set(falta);
  for (let i = 0; i < fila.length && quer.size; i += 5) {
    const r = await pedir('trophy/v1/users/me/titles/trophyTitles?npTitleIds=' + encodeURIComponent(fila.slice(i, i + 5).map(j => j.titleId).join(',')));
    for (const x of r.titles || []) for (const t of x.trophyTitles || []) {
      if (!quer.has(t.npCommunicationId)) continue;
      const j = fila.find(j => j.titleId === x.npTitleId), a = achados.get(t.npCommunicationId);
      if (j && (!a || segundos(j.playDuration) > segundos(a.playDuration))) achados.set(t.npCommunicationId, j);
    }
  }
  return achados;
}
/** Sincroniza tudo. `chegou(cartas, feitas, total)` é chamada a cada carta nova. */
export async function sincronizar(guardadas, chegou) {
  const [titulos, jogos] = await Promise.all([
    paginas('trophy/v1/users/me/trophyTitles', 'trophyTitles', 800),
    paginas('gamelist/v2/users/me/titles?categories=ps4_game,ps5_native_game', 'titles', 200).catch(e => { if (e.status === 401) throw e; return null; }),
  ]);
  const platinas = titulos.filter(t => t.earnedTrophies?.platinum > 0 && !t.hiddenFlag), velhas = new Map(guardadas.map(c => [c.id, c]));
  let pares = new Map(), semTempo = jogos === null, falhas = 0, pausa = false;
  if (jogos) try { pares = await emparelhar(platinas, jogos); } catch (e) { if (e.status === 401) throw e; semTempo = true; }
  const cartas = [];
  let feitas = 0;
  for (const t of platinas) {
    const v = velhas.get(t.npCommunicationId), j = pares.get(t.npCommunicationId);
    if (v && (v.versao === t.trophySetVersion || pausa)) cartas.push(j ? { ...v, segundos: segundos(j.playDuration) || v.segundos, genero: generos(j) } : v);
    else if (!pausa) try {
      const q = `?npServiceName=${t.npServiceName}`, id = t.npCommunicationId;
      const [d, e] = await Promise.all([pedir(`trophy/v1/npCommunicationIds/${id}/trophyGroups/all/trophies${q}`), pedir(`trophy/v1/users/me/npCommunicationIds/${id}/trophyGroups/all/trophies${q}`)]);
      const c = montar(t, d, e, j);
      if (c) cartas.push(c); else falhas++;
    } catch (e) {
      if (e.status === 401) throw e;
      if (e.status === 429) pausa = true; else falhas++;
      if (v) cartas.push(v);
    }
    chegou(numerar(cartas), ++feitas, platinas.length);
  }
  return { cartas: numerar(cartas), total: platinas.length, falhas, pausa, semTempo };
}
export function numerar(cartas) {
  return [...cartas].sort((a, b) => a.quando - b.quando).map((c, i) => ({ ...c, n: i + 1 })).reverse();
}
