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

## Treinos A a F

`treino/index.html` é um app web separado, em um único arquivo: ficha de musculação com exercícios animados, registro de cargas, tempo de cada série e do intervalo com aviso sonoro, e histórico. Os treinos D, E e F são para casa, sem aparelhos; o F é de preparo para o tênis. Basta abrir no navegador. No navegador, os registros ficam no aparelho.
