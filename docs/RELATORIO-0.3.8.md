# Relatório da versão 0.3.8 — ruído "+CONNECTED" do módulo Bluetooth na identificação
> **Nota (0.3.9):** o MINI60S tem Bluetooth integrado ao aparelho; onde se lê "módulo Bluetooth opcional", leia "Bluetooth integrado do MINI60S".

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
- CI (run `52990903001`) e 3 emuladores (run `52990902971`, API 31 celular e
  API 34 celular/tablet): sucesso.
- Release (run `52991943785`): sucesso; APK `antennalab-0.3.8.apk` com
  4.782.489 bytes, `versionCode` 10 (número do run), `versionName` 0.3.8,
  SHA-256 `e7704a9ac29451e3c926badfd9ebef5108ada8d8b476d14e43cf7fc0a20c7335`,
  assinatura `9c1230c2...` (a mesma das versões anteriores).
- POCO F2 Pro (0.3.8): atualização pelo app 0.3.6 → 0.3.8 instalada na 2ª
  tentativa (1ª barrada pelo Play Protect, "O app não foi instalado"; a 2ª
  passou pelo MIUI Scan, "Passou nos testes de segurança"/"Nenhum risco
  detectado"). A tela Conexão abriu a seção Bluetooth com 2 pareados e os
  botões; a conexão com W600_3AFB (fone, não é o analisador) executou o
  fallback SPP e terminou em 15 s com a mensagem e a dica esperadas (issue #16,
  criada pelo app e fechada como teste); o simulador conectou ("Conectado ao
  SIMULADOR...").
- Falta a confirmação do proprietário do analisador (Samsung SM-G780G) na
  0.3.8: com o ruído filtrado, o `imp` deve retornar o ponto.

## 5. Limitações

- Continua sem teste um MINI60S com módulo Bluetooth físico no POCO; a única
  observação real é a da outra instalação (0.3.5), que mostrou o socket
  conectado e o analisador respondendo ao ruído.
- O aplicativo não pareia dispositivos e não entra no modo PC Link.
- O MINI60S físico (USB ou Bluetooth) continua sem teste no POCO.

## 6. Release

- Tag `v0.3.8` no commit `6d90774`; run `52991943785` (sucesso).
- Assets: `antennalab-0.3.8.apk` (4.782.489 bytes), `antennalab-0.3.8.apk.sha256`,
  `update.json` (versionCode 10, versionName 0.3.8, SHA-256 `e7704a9a...`,
  publicado em 2026-12-31T15:45:10Z).
- Baixados e conferidos em `release-0.3.8`; assinatura igual à das versões
  anteriores (`9c1230c2...`).
- Issue #15 fechada com a explicação; issue #16 (teste no POCO) fechada.
