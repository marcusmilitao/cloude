# Swing Livre

App Android que transforma o celular em raquete de tênis, padel ou pickleball. Gratuito, sem conta, sem anúncios, sem internet e sem limite de uso.

- **Treino livre**: som no impacto, tipo de golpe, efeito e velocidade estimada
- **Exercícios**: treinos guiados por voz ou montados por você
- **Análise de golpe**: replay 3D em câmera lenta, com o trajeto colorido pela velocidade
- **Simulador**: partida contra o computador, com espelhamento de tela na TV
- **Progresso**: golpes por dia, médias e recordes, guardados só no aparelho

Requer Android 8.0 ou mais novo e giroscópio.

## Como segurar

Celular em pé na mão, como um cabo: o topo aponta para a cabeça da raquete e a tela fica no lugar das cordas. Use uma alça de pulso e deixe espaço livre em volta.

## Limites da medição

O celular mede rotação, não a bola nem a posição da mão. A velocidade supõe um raio de braço fixo por esporte (`Sport` em `core/.../Swing.kt`); serve para comparar seus próprios golpes. Quando o giroscópio chega ao limite, o app mostra "≥". Tipo de golpe e efeito são deduzidos do movimento e podem errar.

## Compilar

Com JDK 17+ e o Android SDK 35:

    ./gradlew :app:assembleDebug
    ./gradlew test

O APK sai em `app/build/outputs/apk/debug/`. `core` contém a detecção, os exercícios e a partida, sem dependência do Android; `app` contém telas, sensores, som e banco de dados.

# Acorda, Zumbi!

Segundo app deste repositório, independente do Swing Livre: o celular vira espada para acordar zumbis de pijama. Para crianças de 6 a 10 anos e adultos; uma pessoa, ou duas com dois celulares.

- **5 mundos, 25 fases**, 5 chefes, 3 dificuldades, 18 conquistas, 4 espadas e álbum com 30 vizinhos
- **Tela**: o celular serve o jogo na rede local e o navegador da TV ou do computador mostra (`http://IP-do-celular:8080`). Cada tela ou segundo celular só entra depois de aprovado no celular principal. Sem navegador, o jogo roda no próprio celular para ser espelhado
- **Avatar**: montado ou feito de uma foto, que vira desenho no aparelho e é descartada. Só o desenho vai para a tela do jogo
- **Privacidade**: sem conta, anúncio, compra, coleta de dados, backup ou acesso à internet

## Organização

- `zumbi-core`: lâmina e golpes (`Blade.kt`), fases (`Stages.kt`), regras (`Game.kt`), progresso, servidor HTTP/WebSocket (`Net.kt`), estado e conexões (`Session.kt`) e foto em desenho (`Cartoon.kt`). Usa a geometria e o filtro de orientação de `core`
- `zumbi`: app Android; `src/main/assets` é a página que desenha o jogo, em JavaScript antigo (ES5) para funcionar em TVs

    ./gradlew :zumbi:assembleDebug
    ./gradlew :zumbi-core:test :zumbi:test

Para ver o jogo sem celular, com jogador automático, em http://127.0.0.1:8080 (porta, fase de 0 a 24, dificuldade de 0 a 2, jogadores):

    ./gradlew :zumbi-core:demo -PdemoArgs="8080 3 1 1"
