// Coleção de demonstração do vídeo: jogos inventados, com desenhos do próprio app.
import { exemplos } from './exemplos.js';
import { nivel, numerar } from './psn.js';
import { ACOES } from './elenco.js';
import { arteEspecial } from './especiais.js';
import { L, hsl } from './acao.js';
// As ações pedem um ambiente: um céu simples, na cor de cada jogo.
function ambiente(h) { const c = document.createElement('canvas'); c.width = L; c.height = 1000; const g = c.getContext('2d'), f = g.createLinearGradient(0, 0, 0, 1000); [[0, 0.7, 0.2], [0.45, 0.65, 0.42], [0.8, 0.85, 0.7]].forEach(([p, s, l], i) => f.addColorStop(p, hsl((h + i * 22) % 360, s, l))); g.fillStyle = f; g.fillRect(0, 0, L, 1000); const r = g.createRadialGradient(500, 420, 40, 500, 420, 330); r.addColorStop(0, 'rgba(255,250,225,.95)'); r.addColorStop(0.35, 'rgba(255,240,200,.5)'); r.addColorStop(1, 'rgba(255,240,200,0)'); g.fillStyle = r; g.fillRect(0, 0, L, 1000); return { arte: c, matiz: h }; }
function cenaDe(k, t, h) { const R = ACOES[k], a = ambiente(h), c = document.createElement('canvas'); c.width = 1412; c.height = 1300; const g = c.getContext('2d'); g.scale(1412 / L, 1412 / L); g.translate(0, -196); R.mundo(g, t, a); R.ator(g, t, true, a); R.frente(g, t); return c; }
const LISTA = [
  ['Eco de Vidro', 'PS5', () => arteEspecial('galaxia'), '2026-09-21', 41, 73.5, 0.9, 'Portadora da luz'], ['Telhados de Neon', 'PS5', () => arteEspecial('teto'), '2026-06-11', 19, 46.2, 4.4, 'Sem tocar o chão'],
  ['Ilha Sem Lei', 'PS5', () => arteEspecial('ilha'), '2025-12-03', 27, 58.9, 6.3, 'Última flecha'], ['Punho de Trovão', 'PS4', () => cenaDe('luta', 2.4, 345), '2025-08-14', 15, 39.4, 8.8, 'Mestre do dojo'],
  ['Noite em Vila Cinza', 'PS5', () => cenaDe('terror', 1.6, 255), '2025-03-22', 11, 21.7, 12.4, 'Ninguém dorme'], ['Craque de Rua', 'PS4', () => cenaDe('futebol', 2.2, 135), '2024-10-05', 88, 132.5, 16.9, 'Camisa dez'],
  ['Zona de Queda', 'PS5', () => cenaDe('tiro', 2.4, 20), '2024-07-19', 33, 64.1, 5.7, 'Esquadrão completo'], ['Trilha Perdida', 'PS4', () => cenaDe('aventura', 2, 180), '2024-04-02', 9, 18.3, 27.5, 'Mapa inteiro'],
  ['Prisma', 'PS4', () => cenaDe('enigma', 2, 290), '2023-11-27', 6, 12.8, 36.2, 'Peça final'],
];
export function colecao(comoTexto) {
  const reduz = c => { const t = document.createElement('canvas'); t.width = 760; t.height = Math.round(760 * c.height / c.width); t.getContext('2d').drawImage(c, 0, 0, t.width, t.height); return t.toDataURL('image/jpeg', 0.88); };
  const novas = LISTA.map(([jogo, plataforma, pinta, dia, dias, h, taxa, nome], i) => { const quando = Date.parse(dia + 'T21:40:00'), e = exemplos[i % 6], inicio = quando - dias * 864e5, a = pinta(); return { ...e, id: 'demo-' + i, jogo, plataforma, cena: undefined, arte: comoTexto ? reduz(a) : a, quando, inicio, segundos: h * 3600, nivel: nivel(taxa), genero: '', platina: { nome, detalhe: 'Conquiste todos os outros troféus.', taxa }, trofeus: e.trofeus.map((x, k) => ({ ...x, q: inicio + k * 6e6 })) }; });
  return numerar([...exemplos, ...novas]).sort((a, b) => b.quando - a.quando);
}
