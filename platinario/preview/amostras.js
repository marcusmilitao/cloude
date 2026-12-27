// Cartas de amostra: os números são de exemplo.
import { exemplos } from './exemplos.js';
import { arteEspecial } from './especiais.js';
export const amostra = i => { const [jogo, nome, base] = [['Far Cry', 'ilha', 1], ['Homem-Aranha', 'teto', 2], ['Star Wars', 'galaxia', 0]][i], e = exemplos[base]; return [{ ...e, id: 'amostra-' + nome, jogo, cena: undefined, arte: arteEspecial(nome).toDataURL('image/png'), platina: { ...e.platina, nome: 'Números de exemplo', detalhe: 'Prévia' } }, nome]; };
