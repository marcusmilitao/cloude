// Coleção do vídeo feita com cartas reais, preparadas por minhas.py na pasta minhas/.
const lista = await (await fetch('./minhas/cartas.json')).json();
export function colecao() {
  return lista.map(c => { const quando = Date.parse(c.dia + 'T21:40:00'), inicio = quando - c.dias * 864e5, tipos = c.tacas.flatMap((n, i) => Array(n).fill(['gold', 'silver', 'bronze'][i]));
    return { id: c.id, jogo: c.jogo, plataforma: c.plataforma, n: c.n, quando, inicio, segundos: c.horas * 3600, nivel: c.nivel, genero: '', arte: `./minhas/${c.id}-arte.jpg`, icone: `./minhas/${c.id}-icone.png`, pronta: `./minhas/${c.id}`, platina: { nome: c.nome, detalhe: '', taxa: c.taxa }, trofeus: [...tipos.map((g, i) => ({ n: '', g, q: inicio + i * 6e6, r: null })), { n: c.nome, g: 'platinum', q: quando, r: c.taxa }] }; }).sort((a, b) => b.quando - a.quando);
}
