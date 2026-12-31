# Relatório da versão 0.3.8 — ruído "+CONNECTED" do módulo Bluetooth na identificação

## 1. Resumo

A 0.3.8 incorpora a 0.3.7 (fallback de conexão SPP e tempo limite de 15 s, sem
release separada) e corrige a falha da issue #15 (`device_not_recognized`,
v0.3.5, Samsung SM-G780G com Android 13, outra instalação — aparelho do
proprietário do analisador).

O que a #15 mostrou:

- O socket SPP **conectou** ao módulo Bluetooth do analisador (o problema de
  permissão e o de conexão já não apareceram).
- Quando o celular conecta, o módulo Bluetooth (HC-06/BC04) envia "+CONNECTED"
  ao UART do analisador. O analisador responde
  `>> Command <+CONNECTED> not found >>`.
- O app leu essa resposta como se fosse a resposta ao `imp`, não reconheceu o
  ponto e desistiu: "O equipamento não respondeu ao teste de protocolo do
  MINI60S/SARK100".

Ou seja: a comunicação Bluetooth com o analisador funciona; faltava tolerar o
ruído de conexão do módulo.

## 2. Correções

- **Identificação (`Sark100Analyzer.identify`):**
  - normaliza as linhas, removendo os prompts `>>` que chegam juntos;
  - descarta o ruído do módulo ("+CONNECTED", "CONNECTED", "+DISCONNECTED",
    "Command <+CONNECTED> not found") do banner e da resposta;
  - se a resposta ao `imp` for desconhecida por causa do ruído, ou se chegar o
    prompt `>>` sem ponto, reenvia o `imp` (até 2 vezes, com 120 ms de pausa e
    limpeza da fila) e continua lendo até o tempo limite.
- **Inclui a 0.3.7:** fallback de conexão SPP seguro → sem autenticação → canal
  RFCOMM 1 e tempo limite de 15 s.
- Versão 0.3.8 (código 11).

## 3. Arquivos

- `device/sark100/src/main/kotlin/br/org/antennalab/device/sark100/Sark100Analyzer.kt`
  (`normalizeLine`, `isModuleNoise`, `resendImp` e o laço do `imp`).
- `app/src/test/java/br/org/antennalab/BluetoothSppTransportTest.kt`
  (`identifyIgnoresBluetoothModuleConnectedNoise`).
- `app/build.gradle.kts` (0.3.8 / código 11), `README.md`,
  `docs/BLUETOOTH.md`, `docs/RELATORIO-0.3.7.md`, `docs/RELATORIO-0.3.8.md`.

## 4. Testes

- `./gradlew test :app:compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (local).
- Novo teste JVM: o módulo envia o ruído depois do primeiro `imp`; o app
  reenvia o `imp` e identifica o aparelho (comandos `["imp", "imp"]`, banner sem
  "CONNECTED").
- CI, emuladores e release: a preencher.
- Teste no POCO F2 Pro (0.3.8): a preencher.
- Falta a confirmação do proprietário do analisador (Samsung SM-G780G) na
  0.3.8: com o ruído filtrado, o `imp` deve retornar o ponto.

## 5. Limitações

- Continua sem teste um MINI60S com módulo Bluetooth físico no POCO; a única
  observação real é a da outra instalação (0.3.5), que mostrou o socket
  conectado e o analisador respondendo ao ruído.
- O aplicativo não pareia dispositivos e não entra no modo PC Link.
- O MINI60S físico (USB ou Bluetooth) continua sem teste no POCO.

## 6. Release

A preencher após a publicação da tag `v0.3.8`.
