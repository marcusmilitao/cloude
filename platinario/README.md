# Platideck

App Android que transforma cada platina de PlayStation em uma carta colecionável, com frente, verso, um filme de ação e outras três animações. Exporta PNG, GIF e vídeo MP4.

- `src/main/assets/web`: cartas, animações, gerador de GIF, sincronização e telas. Também abre em um navegador comum, com cartas de exemplo.
- `src/main/kotlin`: login na página da Sony, acesso à PlayStation, salvar e compartilhar.

## Conta PlayStation

O login acontece na página da Sony e a senha não passa pelo app. O acesso fica só no aparelho, fora do backup. Não há servidor intermediário.

A Sony não oferece API pública de troféus. O app usa os mesmos endereços do PlayStation App, documentados pela [psn-api](https://github.com/achievements-app/psn-api), e eles podem mudar sem aviso. Só faz leitura.

## Limites dos dados

- O tempo de jogo é o total até hoje, não até a platina, e só existe para PS4 e PS5.
- "Dias até a platina" conta do primeiro troféu do jogo base até a platina. DLC fica de fora.

## Foto viva

Animação principal (`foto.js`): a arte oficial do jogo fica como é e ganha profundidade, luz e um clima escolhido pelo título ou gênero.

## Raridade

O álbum mostra quantas platinas há em cada nível (Ultrarrara, Muito rara, Rara, Comum). Tocar em um nível filtra as cartas; a ordem "Por raridade" separa o álbum em grupos.

## Lista e álbum

A mesma seleção pode ser vista em lista ou como livro (`livro.js`), com índice, capítulos por raridade, ano ou console e folhas que viram com o dedo, os botões ou as setas.

## Números e vitrine

"Meus números" é um painel que abre e fecha no topo. "Compartilhar coleção" (`vitrine.js`) monta uma imagem ou vídeo com todas as cartas, um grupo (raridade, recentes, mais horas) ou as que a pessoa marcar uma a uma nas miniaturas. As três primeiras saem em destaque, o resto em grade.

## Imagem própria

"Trocar imagem da carta" (`capa.js`) põe uma foto, ou um quadro de vídeo, no lugar da arte oficial. Vale para a carta parada e as animações, com enquadramento feito direto na imagem (`enquadre.js`: um dedo move, dois aproximam), e fica só no aparelho.

## Ícone

`node preview/icone.cjs` redesenha o ícone do app.

## Filme de ação

- Cada jogo recebe uma ação com personagens originais (`elenco.js`), pelo título ou pelo gênero que a Sony informa. A pessoa pode trocar em cada carta.
- "Usar meu clipe ou print" (`clipe.js`) troca o desenho por uma gravação da própria pessoa. Só os quadros usados ficam guardados, no aparelho.
- `preview/montar.sh` gera os filmes de exemplo em MP4 com o HyperFrames.

## Compilar

    ./gradlew :platinario:assembleDebug :platinario:testDebugUnitTest

`debug.keystore` é uma chave de testes, sem valor de segurança, mantida aqui para que versões novas instalem por cima das antigas. Não use para publicar em loja.

Usa [gifenc](https://github.com/mattdesl/gifenc) (MIT), [mp4-muxer](https://github.com/Vanilagy/mp4-muxer) (MIT) e a fonte Saira (OFL).

## Vídeo de divulgação

`preview/divulga/montar.sh PASTA` grava as telas reais do app com uma coleção fictícia e monta o vídeo vertical de 32 s. Com cartas exportadas pelo app, `minhas.py` prepara as imagens e `montar.sh PASTA PRONTAS` faz a versão de 37 s; as cartas e a lista ficam fora do repositório.
