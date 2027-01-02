# Despacho OS

App Android que lê as demandas de um grupo do WhatsApp, cadastra cada uma como ordem de serviço e despacha para as equipes de campo em Porto Alegre.

- **Entrada**: leitura das notificações do grupo configurado (`GroupListener.kt`), colar, compartilhar ou digitar
- **Interpretação**: lê o modelo "DESPACHO DE OCORRÊNCIA" (prioridade, data, tipo, protocolos, nome, telefone, endereço, descrição) em `Leitor.kt`; o resto da conversa é ignorado
- **Mapa do período**: imagem com os pontos das ocorrências, desenhada no celular sem internet (`MapaDoPeriodo.kt`)
- **Rota de atendimento**: horários previstos de cada equipe pela fila, com deslocamento e tempo médio por tipo (`Programacao.kt`); cada OS aceita uma previsão própria; o despacho pode seguir a mais próxima ou a que libera antes
- **Comparar trajetos**: a OS nova e a referência de cada equipe num mapa só, da mais próxima para a mais distante
- **Aviso com som**: cada OS que entra pelo grupo gera uma notificação, sem nome nem telefone; prioridade alta usa um canal próprio (`Avisos.kt`)
- **Teste**: trata um texto como recém-chegado no grupo; a OS fica marcada como teste
- **Recuperar por período**: lê o arquivo de "Exportar conversa" do WhatsApp (`Conversa.kt`) e cadastra o que falta entre duas datas
- **A conferir**: comunicados sem endereço claro, de fora de Porto Alegre ou com protocolo repetido nunca são descartadas sozinhas
- **Despacho**: abre o WhatsApp com a OS escrita; quem envia é a pessoa. O envio pendente fica gravado até ser confirmado
- **Responsável**: cada equipe pode ter um contato, marcado com "@" no fim da mensagem. O WhatsApp só transforma em menção real quando o nome é escolhido na lista dele
- **Painel por equipe**: uma OS em atendimento e as demais aguardando na fila, com prioridade alta na frente, concluídas no dia, tempo médio, espera e atendimento (`Tempos.kt`)
- **Equipe mais próxima**: ordena as equipes pela distância em linha reta até a OS de referência de cada uma (a última despachada, ou outra escolhida à mão) (`Mapa.kt`), com uma base de ruas que vem no app; nenhum endereço sai do celular para isso
- **Deslocamento**: linha reta mais uma porcentagem ajustável, e tempo pela velocidade média. A consulta à TomTom (`Rotas.kt`), com chave própria, vem desligada. O trajeto abre no Google Maps
- **Mensagens coladas juntas**: cada ocorrência vira uma OS
- **Seleção múltipla**: excluir ou mudar a situação de várias OS
- **Dados**: SQLite no próprio celular, sem servidor. A internet só é usada na consulta opcional de rotas, que envia as coordenadas dos dois pontos

## Limites

O WhatsApp não oferece leitura de grupos para apps, por isso a leitura depende das notificações: o grupo não pode estar silenciado, e mensagens que chegam com a conversa aberta na tela não são lidas.

## Compilar

Com JDK 17+ e o Android SDK 35, dentro desta pasta:

    ./gradlew :app:testCompletaDebugUnitTest :app:testManualDebugUnitTest
    DESPACHO_KEYSTORE=/caminho/despacho.jks DESPACHO_SENHA=... DESPACHO_GRUPO="Nome do grupo" ./gradlew :app:assembleRelease

São dois APKs: `completa` lê o grupo sozinha; `manual` não tem a permissão de notificações, que o Play Protect bloqueia em APKs instalados fora da Play Store.

A base de ruas não fica no repositório. Gere com `python3 ferramentas/gerar_mapa.py` (precisa de `pyarrow`); sem ela o app funciona, mas não sugere equipe. Fonte: [Overture Maps](https://overturemaps.org), com dados do OpenAddresses e do OpenStreetMap (ODbL).

`DESPACHO_GRUPO` é opcional e já deixa o grupo preenchido. A chave não fica no repositório. Use sempre a mesma: com outra, o Android recusa a atualização por cima.
