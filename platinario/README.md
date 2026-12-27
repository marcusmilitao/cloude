# Platinário

App Android que transforma cada platina de PlayStation em uma carta colecionável, com frente, verso e três animações. Exporta PNG e GIF.

- `src/main/assets/web`: cartas, animações, gerador de GIF, sincronização e telas. Também abre em um navegador comum, com cartas de exemplo.
- `src/main/kotlin`: login na página da Sony, acesso à PlayStation, salvar e compartilhar.

## Conta PlayStation

O login acontece na página da Sony e a senha não passa pelo app. O acesso fica só no aparelho, fora do backup. Não há servidor intermediário.

A Sony não oferece API pública de troféus. O app usa os mesmos endereços do PlayStation App, documentados pela [psn-api](https://github.com/achievements-app/psn-api), e eles podem mudar sem aviso. Só faz leitura.

## Limites dos dados

- O tempo de jogo é o total até hoje, não até a platina, e só existe para PS4 e PS5.
- "Dias até a platina" conta do primeiro troféu do jogo base até a platina. DLC fica de fora.

## Compilar

    ./gradlew :platinario:assembleDebug :platinario:testDebugUnitTest

`debug.keystore` é uma chave de testes, sem valor de segurança, mantida aqui para que versões novas instalem por cima das antigas. Não use para publicar em loja.

Usa [gifenc](https://github.com/mattdesl/gifenc) (MIT) e a fonte Saira (OFL).
