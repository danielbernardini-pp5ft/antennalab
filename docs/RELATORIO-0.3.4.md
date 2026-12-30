# Relatório da versão 0.3.4 — teste de conexão Bluetooth com o analisador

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

- `./gradlew test :app:compileDebugAndroidTestKotlin`: a preencher.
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
- CI e emuladores (API 31 celular, API 34 celular, API 34 tablet): a preencher.

### 4.2 Teste no POCO F2 Pro

- Atualização automática (0.3.3 → 0.3.4): a preencher.
- Tela Bluetooth no Poco (Bluetooth real, sem módulo do analisador): a preencher.
- Simulador após a atualização: a preencher.

## 5. Limitações

- O módulo Bluetooth do MINI60S não foi testado em hardware real; o teste físico
  depende de uma unidade com módulo Bluetooth (pareamento e PC Link manuais).
- O aplicativo não pareia dispositivos e não entra no modo PC Link.
- Outros dispositivos Bluetooth pareados (fones, relógios) não respondem ao
  protocolo; o teste mostra a falha de cada um.
- O MINI60S físico (USB ou Bluetooth) continua sem teste.

## 6. Release

A preencher após a publicação da tag `v0.3.4`.
