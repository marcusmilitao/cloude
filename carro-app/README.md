# Carro Livre

App Android para carros Hyundai com Bluelink **no Brasil**, com mais recursos que o oficial. Independente, sem vínculo com a Hyundai, para uso pessoal.

## O que faz

- **Carro**: trava, portas, vidros, combustível ou carga, autonomia, bateria 12 V, avisos e localização; trancar, destrancar, ligar o motor (com ou sem ar), vidros e pisca-alerta
- **Câmeras 360°**: tira a foto na hora e mostra frente, traseira, laterais e vista de cima; as fotos ficam só no celular
- **Avisos**: ficou destrancado ou aberto (com botão Trancar), bateria 12 V fraca, pneus, fluidos, combustível, manutenção
- **Modo vigia**: avisa se o carro andar ou for ligado
- **Viagens**: por mês e por dia, com custo estimado
- **Diário**: abastecimentos, km/l, custo por km, exportação em CSV, manutenção por km ou por data
- **Climas favoritos** e lembrete de horário para climatizar

## Limites

- Usa a API do app oficial, que não é pública: a Hyundai pode mudá-la ou restringir a conta sem aviso. Tenha o app oficial à mão.
- O segundo plano lê o que o carro já enviou à Hyundai, a cada 30 min ou mais. Não substitui rastreador nem alarme.
- A foto 360° foi escrita a partir do app oficial (Bluelink Brasil 1.0.22) e **ainda não foi testada num carro**. Ela desdobra os retrovisores, exige o carro desligado e gasta bateria 12 V: abaixo de 40% o app recusa, abaixo de 65% avisa. As imagens vêm com a distorção da lente.
- O app não faz buzina, iniciar ou parar recarga, nem envio de rota ao carro.
- O lembrete não liga o carro sozinho: motor ligado em garagem fechada mata por monóxido de carbono.
- O horário das leituras é tratado como UTC. Se aparecer com 3 h de diferença, o ajuste é em `Snapshot.at`, em `carro-core/.../Model.kt`.

## Segurança

E-mail, senha e PIN ficam cifrados com uma chave do Android Keystore, fora de backup, e só vão para `br-ccapi.hyundai.com.br`. Destrancar, abrir vidros, ligar o carro e tirar foto pedem a digital ou a senha do celular. Comandos nunca são reenviados sozinhos quando a resposta se perde.

## Compilar

Com JDK 17+ e o Android SDK 35:

    ./gradlew :carro-app:assembleRelease
    ./gradlew :carro-core:test :carro-app:testDebugUnitTest

O APK sai em `carro-app/build/outputs/apk/release/`, assinado com a chave de debug da máquina. Um APK compilado em outra máquina só instala depois de desinstalar o anterior, o que apaga o diário: exporte antes.

`carro-core` tem o cliente, os alertas e os cálculos, sem Android. O protocolo segue [hyundai_kia_connect_api](https://github.com/Hyundai-Kia-Connect/hyundai_kia_connect_api) (MIT, ver `carro-core/NOTICE`); os testes comparam as requisições com as dessa biblioteca.
