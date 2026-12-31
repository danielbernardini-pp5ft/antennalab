# Relatório da versão 0.3.4 — teste de conexão Bluetooth com o analisador
> **Nota (0.3.9):** o MINI60S tem Bluetooth integrado ao aparelho; onde se lê "módulo Bluetooth opcional", leia "Bluetooth integrado do MINI60S".

## 1. Resumo

A versão 0.3.4 adiciona a conexão Bluetooth com o MINI60S/SARK100 para unidades
com o módulo Bluetooth opcional (HC-06/BC04 e similares). O app usa o perfil SPP
(porta serial, RFCOMM) e o mesmo protocolo PC Link do cabo USB; o driver
`Sark100Analyzer` é o mesmo. A nova tela **Conexão Bluetooth com o analizador**
lista os dispositivos já pareados no Android, testa a conexão enviando somente
o comando de leitura `imp` e, se o analisador responder, deixa a conexão ativa
para varredura, calibração e resultados.

O pareamento continua sendo feito pelo usuário no Bluetooth do Android (PIN
habitual 1234) e o modo PC Link continua manual no aparelho.

## 2. O que mudou

- **Transporte** `transport/BluetoothSppTransport.kt`: socket SPP abstrato
  (`SppSocket`) com leitura por thread dedicada, fila de linhas, timeout de
  conexão (8 s), timeout de leitura, reconhecimento do prompt `>>` mesmo sem
  quebra de linha e erros de conexão/leitura claros. Testável em JVM com um
  socket falso.
- **Android** `transport/AndroidBluetooth.kt`: adaptador Bluetooth, permissão
  `BLUETOOTH_CONNECT` (Android 12+), lista de dispositivos pareados, nome do
  dispositivo (sem MAC) e criação do socket RFCOMM via
  `createRfcommSocketToServiceRecord(00001101-0000-1000-8000-00805F9B34FB)`.
- **Controlador** `LabController.connectBluetooth`: cria o transporte com
  `LoggingTransport` (nota `bluetooth`), executa `identify()` e mantém
  `isBluetooth` para as telas. Diagnóstico registra eventos e relatórios nas
  categorias `bluetooth_connect`/`bluetooth_permission`.
- **Tela** `ui/BluetoothTestActivity.kt`: instruções (módulo, pareamento 1234,
  PC Link), **Testar conexão Bluetooth com o analizador** (testa todos os
  pareados em sequência até um responder), **Verificar dispositivos Bluetooth
  pareados**, **Abrir Bluetooth do Android para parear** e lista de pareados com
  **Testar conexão Bluetooth: <nome>**. Pedido de permissão no Android 12+ e
  mensagens de erro com dica (inclusive para permissão negada).
- **Entradas**: botão na tela Conexão e no passo 2 do assistente de conexão.
- **UI de estado**: tela inicial, Conexão e passo 4 do assistente mostram
  "Conectado por Bluetooth" e o nome do dispositivo; o modo físico indica
  Bluetooth ou USB.
- **Diagnóstico/privacidade**: categorias novas, classificação de erros de
  Bluetooth, rótulo "Bluetooth" na prévia do relatório e remoção de endereços
  MAC no filtro de privacidade. O relatório Bluetooth não inclui nome nem MAC do
  dispositivo pareado; inclui perfil SPP, baud do módulo e timeouts.
- **Permissões**: `BLUETOOTH` e `BLUETOOTH_ADMIN` (até Android 11),
  `BLUETOOTH_CONNECT` (Android 12+), `uses-feature android.hardware.bluetooth
  required=false`.
- **Modelo**: `DeviceInfo.bluetoothName` (também no JSON da medição).
- **Versão**: 0.3.4 (código 7).

## 3. Arquivos

- Novos: `app/src/main/java/br/org/antennalab/transport/BluetoothSppTransport.kt`,
  `app/src/main/java/br/org/antennalab/transport/AndroidBluetooth.kt`,
  `app/src/main/java/br/org/antennalab/ui/BluetoothTestActivity.kt`,
  `app/src/test/java/br/org/antennalab/BluetoothSppTransportTest.kt`,
  `app/src/androidTest/java/br/org/antennalab/BluetoothUiTest.kt`,
  `docs/BLUETOOTH.md`, `docs/RELATORIO-0.3.4.md`.
- Alterados: `core/domain/.../Models.kt`, `app/.../data/MeasurementCodec.kt`,
  `feature/diagnostics/.../DiagnosticsCore.kt`, `app/.../LabController.kt`,
  `app/.../ui/MainActivity.kt`, `ConnectionActivity.kt`,
  `ConnectionAssistantActivity.kt`, `assistant/ConnectionAssistant.kt`,
  `AndroidManifest.xml`, `app/build.gradle.kts`, `README.md`,
  `docs/GUIA-PROPRIETARIO-MINI60S.md`, `docs/COMPATIBILIDADE.md`,
  `docs/PRIVACIDADE.md`, `docs/ARQUITETURA.md`, `docs/ASSISTENTES.md`,
  `docs/DIAGNOSTICO.md`, testes `DiagnosticsTest.kt`, `AssistantUnitTest.kt`,
  `AccessibilityUiTest.kt`.

## 4. Testes

### 4.1 Testes automáticos

- `./gradlew test :app:compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (local).
- Novos testes JVM: `BluetoothSppTransportTest` (identificação por `imp` sobre
  SPP falso com banner e ponto; linha fragmentada e prompt `>>` sem newline;
  timeout e fechamento pelo outro lado; falha de conexão e tempo esgotado).
  `DiagnosticsTest` (classificação de erros Bluetooth, remoção de MAC, rótulo
  Bluetooth na prévia). `AssistantUnitTest` (dicas de permissão e conexão
  Bluetooth).
- Teste instrumentado `BluetoothUiTest`: abre a tela, verifica os textos e toca
  em "Verificar dispositivos Bluetooth pareados" no emulador (sem Bluetooth),
  conferindo a mensagem de indisponibilidade. `AccessibilityUiTest` passa a
  incluir a nova tela.
- CI e Testes instrumentados no commit `d9f3176`: sucesso nos três emuladores. Release assinada (run 7): todos os jobs com sucesso (Worker, testes unitários e APK debug, três emuladores, compilação/assinatura/publicação).

### 4.2 Teste no POCO F2 Pro

- Atualização automática (0.3.3 → 0.3.4): a tela Atualização mostrou "Versão
  instalada: 0.3.3 (código 6)"; "Verificar atualizações agora" encontrou
  "Atualização disponível: versão 0.3.4 (código 7)"; "Baixar e instalar
  atualização" baixou o APK, conferiu tamanho, SHA-256 e assinatura, abriu o
  instalador do Android ("Quer atualizar esse app?") e instalou a 0.3.4
  (código 7) após a "Verificação de segurança Xiaomi" ("Nenhum risco
  detectado"). Na primeira tentativa o Google Play Protect mostrou "Este app
  ainda não foi analisado pelo Play Protect"; na segunda a instalação seguiu até
  o fim e os dados foram preservados.
- Tela Bluetooth no Poco (Bluetooth real, sem módulo do analisador): a tela
  abriu, pediu a permissão de dispositivos próximos (concedida), mostrou
  "Bluetooth ligado." e listou os 2 dispositivos pareados (W600_3AFB e
  E03_872B). O teste dos dois falhou com `lacks permission
  android.permission.BLUETOOTH` no `BluetoothSocket.connect` (issues #7 e #8).
  Causa: `BLUETOOTH`/`BLUETOOTH_ADMIN` estavam limitadas à API 30 e o serviço
  Bluetooth do aparelho Android 12 ainda exige `BLUETOOTH`. Corrigido na 0.3.5.
- O Worker recusou a categoria nova (`bluetooth_connect`) com HTTP 400 "category
  desconhecida" até o deploy; após o deploy do Worker (0.3.5), aceitou e criou as
  issues #7 e #8 automaticamente.
- Simulador após a atualização: não testado na 0.3.4; validado na 0.3.3.

## 5. Limitações

- O módulo Bluetooth do MINI60S não foi testado em hardware real; o teste físico
  depende de uma unidade com módulo Bluetooth (pareamento e PC Link manuais).
- O aplicativo não pareia dispositivos e não entra no modo PC Link.
- Outros dispositivos Bluetooth pareados (fones, relógios) não respondem ao
  protocolo; o teste mostra a falha de cada um.
- O MINI60S físico (USB ou Bluetooth) continua sem teste.

## 6. Release

- Tag: `v0.3.4` (commit `d9f3176`), run 7, publicada em 2026-12-30T00:35:53Z.
- URL: https://github.com/danielbernardini-pp5ft/antennalab/releases/tag/v0.3.4
- APK: `antennalab-0.3.4.apk`, 4.775.713 bytes, SHA-256
  `dcbda770f6ca8ef9f9341b8b57536b6cf99cfeddba9c5b5d7a35ed7196766df0`.
- `update.json`: versionCode 7, versionName 0.3.4.
- Assinatura: mesma chave (`9c1230c2...`); permissões Bluetooth no APK.
