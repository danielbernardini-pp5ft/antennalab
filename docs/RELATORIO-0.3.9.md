# Relatório da versão 0.3.9 — o MINI60S tem Bluetooth integrado ao aparelho

## 1. Correção de conceito

Até a 0.3.8, o aplicativo e a documentação tratavam o Bluetooth do MINI60S
como um "módulo Bluetooth opcional (HC-06/BC04)" e afirmavam que o PIN
habitual era 1234. O proprietário do analisador esclareceu: **o MINI60S tem
Bluetooth integrado ao próprio aparelho**; não há módulo adicional.

A pesquisa na web (especificações/manual do MINI60S) não pôde ser feita nesta
sessão: o serviço de busca estava indisponível. A correção se baseia no
esclarecimento do proprietário e no relatório da issue #15, que mostrou o
Bluetooth integrado respondendo `+CONNECTED` ao UART quando o celular conecta.

A lógica do transporte SPP não mudou: o app continua listando os dispositivos
pareados, abrindo o socket SPP e identificando o analisador com o comando
`imp`.

## 2. O que mudou

- **Tela Conexão:** texto inicial ("O MINI60S tem Bluetooth integrado ao
  aparelho..."), título da seção ("Conexão Bluetooth com o analizador", sem
  "módulo opcional"), instrução de pareamento ("pareie o MINI60S... se pedir
  PIN, consulte o manual do aparelho") e mensagem de nenhum dispositivo
  pareado.
- **Tela de teste de conexão Bluetooth:** textos e instruções sem "módulo
  opcional" e sem afirmar 1234.
- **Assistente de conexão:** dica de falha de Bluetooth atualizada.
- **Mensagens do transporte (`BluetoothSppTransport`):** "Bluetooth do
  MINI60S" no lugar de "módulo"; dica de PIN conforme o manual; tempo esgotado
  informa que o Bluetooth do MINI60S aceita só uma conexão por vez.
- **Diagnóstico:** o campo `baud_modulo` passou a `baud_uart` ("57600 8N1 no
  UART do analisador; o SPP não usa baud"); `metodos` e `timeouts_ms` ficaram
  iguais.
- **Testes ajustados:** `AssistantUnitTest`, `BluetoothSppTransportTest` e
  `BluetoothUiTest`.
- **Documentação:** `docs/BLUETOOTH.md` reescrito (título, requisitos, tabela de
  mensagens, fallback, ruído "+CONNECTED", limites), `docs/GUIA-PROPRIETARIO-MINI60S.md`,
  `docs/PRIVACIDADE.md`, `docs/ARQUITETURA.md`, `docs/ASSISTENTES.md`,
  `docs/COMPATIBILIDADE.md` e `README.md`. Os relatórios 0.3.4 a 0.3.8 ganharam
  uma nota de que o termo correto é "Bluetooth integrado do MINI60S".

## 3. Arquivos

- `app/src/main/java/br/org/antennalab/ui/ConnectionActivity.kt`
- `app/src/main/java/br/org/antennalab/ui/BluetoothTestActivity.kt`
- `app/src/main/java/br/org/antennalab/assistant/ConnectionAssistant.kt`
- `app/src/main/java/br/org/antennalab/transport/BluetoothSppTransport.kt`
- `app/src/main/java/br/org/antennalab/transport/AndroidBluetooth.kt`
- `app/src/main/java/br/org/antennalab/LabController.kt`
- `device/sark100/src/main/kotlin/br/org/antennalab/device/sark100/Sark100Analyzer.kt`
- `app/src/test/java/br/org/antennalab/AssistantUnitTest.kt`,
  `BluetoothSppTransportTest.kt`, `app/src/androidTest/java/br/org/antennalab/BluetoothUiTest.kt`
- `app/build.gradle.kts` (0.3.9 / código 12 local; o CI usa o número do run)
- docs e README citados acima.

## 4. Testes

- `./gradlew test :app:compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (local).
- CI (run `52997992901`) e 3 emuladores (run `52997992902`, API 31 celular e
  API 34 celular/tablet): sucesso.
- Release (run `53000713336`): sucesso; APK `antennalab-0.3.9.apk` com
  4.782.153 bytes, `versionCode` 11 (número do run), `versionName` 0.3.9,
  SHA-256 `0ffed0517fd3574739e384317e7c58938f0f879f78f6bab87b7547b768b9a30f`,
  assinatura `9c1230c2...` (a mesma das versões anteriores).
- POCO F2 Pro (0.3.9): atualização pelo app 0.3.8 → 0.3.9 instalada na 2ª
  tentativa (1ª barrada pelo Play Protect, "O app não foi instalado"; a 2ª
  passou pelo MIUI Scan, "Passou nos testes de segurança"/"Nenhum risco
  detectado"). A tela Conexão mostrou "O MINI60S tem Bluetooth integrado ao
  aparelho...", a seção "Conexão Bluetooth com o analizador" (sem "módulo
  opcional") e a instrução "pareie o MINI60S... se pedir PIN, consulte o
  manual do aparelho", com 2 pareados e os botões; a tela de teste Bluetooth
  mostrou os textos novos; o simulador conectou. Nenhuma issue aberta.
- Falta a confirmação do proprietário (Samsung SM-G780G) na 0.3.9.

## 5. Limitações

- A busca na web não foi possível nesta sessão; não foram confirmados o nome
  exato do MINI60S na lista de pareados nem se o pareamento pede PIN. Por
  isso o app manda consultar o manual do aparelho.
- O Bluetooth do MINI60S ainda não foi testado com o aparelho físico pelo
  proprietário na 0.3.9.

## 6. Release

- Tag `v0.3.9` no commit `093611a`; run `53000713336` (sucesso).
- Assets: `antennalab-0.3.9.apk` (4.782.153 bytes), `antennalab-0.3.9.apk.sha256`,
  `update.json` (versionCode 11, versionName 0.3.9, SHA-256 `0ffed051...`,
  publicado em 2026-12-31T16:43:18Z).
- Baixados e conferidos em `release-0.3.9`; assinatura igual à das versões
  anteriores (`9c1230c2...`).
- Nenhuma issue aberta; a #16 (teste da 0.3.8 no POCO) continua fechada.
