// Jogos inventados, para mostrar as cartas antes de conectar a conta.
import { sorteio, semente } from './cenas.js';
import { nivel, numerar } from './psn.js';
const lista = [
  ['Cinzas do Norte', 'PS5', 'gelo', '2026-11-29', 63, 118.4, 2.1, 'Lenda da Última Crista', 'Conquiste todos os outros troféus de Cinzas do Norte.', 51, ['Primeira neve', 'Sem tocar no escudo', 'O rei sob o gelo']],
  ['Órbita Zero', 'PS5', 'orbita', '2026-08-15', 34, 52.7, 7.8, 'Volta para casa', 'Leve a tripulação inteira de volta e conquiste os demais troféus.', 42, ['Decolagem', 'Órbita perfeita', 'Silêncio no rádio']],
  ['Asfalto 88', 'PS4', 'asfalto', '2026-03-07', 12, 31.2, 22.6, 'Dona da madrugada', 'Vença todas as corridas da temporada e conquiste os demais troféus.', 36, ['Tanque cheio', 'Volta sem freio', 'Última largada']],
  ['Canto do Abismo', 'PS5', 'abismo', '2025-10-19', 21, 24.5, 52.3, 'Amiga das baleias', 'Descubra todas as criaturas e conquiste os demais troféus.', 29, ['Primeiro mergulho', 'Oito mil metros', 'A canção completa']],
  ['Vale das Raposas', 'PS4', 'bosque', '2025-05-02', 8, 17.8, 61.9, 'Rabo de fogo', 'Conquiste todos os outros troféus do vale.', 33, ['Toca nova', 'Nenhum galho quebrado', 'Outono sem fim']],
  ['Aurum: a cidade enterrada', 'PS4', 'ruinas', '2024-12-28', 147, 86.1, 3.9, 'Guardião do sol', 'Decifre os segredos de Aurum e conquiste os demais troféus.', 57, ['Pá na areia', 'O labirinto de olhos fechados', 'Porta do sol']],
];
export const exemplos = numerar(lista.map(([jogo, plataforma, cena, dia, dias, h, taxa, nome, detalhe, total, [ini, dificil, fim]]) => {
  const r = sorteio(semente(jogo)), quando = Date.parse(dia + 'T21:40:00'), inicio = quando - dias * 864e5 - 5 * 36e5, n = total - 1, trofeus = [];
  for (let i = 0; i < n; i++) {
    const x = i / (n - 1), sessoes = Math.min(9, dias), sessao = Math.round((x ** 1.5) * sessoes) / sessoes, q = i === 0 ? inicio : i === n - 1 ? quando - 9 * 6e4 : Math.min(quando - 36e5, inicio + sessao * (quando - inicio) + r() * 3 * 36e5);
    trofeus.push({ n: i === 0 ? ini : i === n - 1 ? fim : i === Math.floor(n * 0.7) ? dificil : `Troféu ${i + 1}`, g: i > 0 && i % 11 === 0 ? 'gold' : i % 4 === 2 ? 'silver' : 'bronze', q, r: i === Math.floor(n * 0.7) ? +(taxa * 1.15).toFixed(1) : +(taxa * 1.4 + (1 - x) * 50 + 1).toFixed(1) });
  }
  trofeus.push({ n: nome, g: 'platinum', q: quando, r: taxa });
  return { id: 'ex-' + cena, jogo, plataforma, cena, quando, inicio, segundos: h * 3600, nivel: nivel(taxa), genero: { abismo: 'PUZZLE', bosque: 'ADVENTURE', ruinas: 'SHOOTER' }[cena], platina: { nome, detalhe, taxa }, trofeus };
}));
