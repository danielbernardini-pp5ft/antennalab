# Relatório da versão 0.3.5 — permissão Bluetooth em Android 12+ e Worker
> **Nota (0.3.9):** o MINI60S tem Bluetooth integrado ao aparelho; onde se lê "módulo Bluetooth opcional", leia "Bluetooth integrado do MINI60S".

## 1. Resumo

A 0.3.5 corrige a falha encontrada no teste real da 0.3.4 no POCO F2 Pro
(Android 12/MIUI): ao tocar em **Testar conexão Bluetooth com o analizador**, o
socket SPP falhava com `SecurityException: ... lacks permission
android.permission.BLUETOOTH` (pilhas nas issues #7 e #8). A permissão de runtime
`BLUETOOTH_CONNECT` estava concedida (`granted=true`), mas o serviço Bluetooth
do aparelho ainda exige a permissão legada `BLUETOOTH` (`IBluetoothSocketManager.connectSocket`
→ `BluetoothSocket.connect`). O APK 0.3.4 declarava `BLUETOOTH` e `BLUETOOTH_ADMIN`
somente até a API 30 (`maxSdkVersion="30"`), então no Android 12+ elas não
estavam no pacote.

A 0.3.5 declara `BLUETOOTH` e `BLUETOOTH_ADMIN` em todas as versões (no Android
12+ são permissões normais, concedidas na instalação, e não pedem confirmação;
a permissão de runtime continua sendo `BLUETOOTH_CONNECT`).

Também nesta versão:

- O Worker de diagnóstico passou a aceitar as categorias `bluetooth_connect` e
  `bluetooth_permission`. Antes do deploy ele respondia `HTTP 400
  {"error":"invalid_report","message":"category desconhecida."}`, e os relatórios
  de Bluetooth ficavam em falha. O Worker foi implantado (versão
  `6bcce797-14e0-4181-afa4-27b55411d733`, `/health` com `configured: true`) e os
  relatórios pendentes da 0.3.4 foram aceitos, criando as issues #7 e #8.
- A classificação de erros passou a reconhecer `lacks permission` + `bluetooth`
  como `bluetooth_permission`.

## 2. Arquivos

- `app/src/main/AndroidManifest.xml` (permissões sem `maxSdkVersion`).
- `feature/diagnostics/src/main/kotlin/br/org/antennalab/diagnostics/DiagnosticsCore.kt`
  e `DiagnosticsTest.kt` (classificação `lacks permission`).
- `infra/diagnostics-relay/src/validation.js` e `test/validation.test.js`
  (categorias Bluetooth; 22 testes do Worker passando).
- `app/build.gradle.kts` (0.3.5 / código 8), `README.md`, `docs/BLUETOOTH.md`,
  `docs/PRIVACIDADE.md`, `docs/COMPATIBILIDADE.md`, `docs/RELATORIO-0.3.5.md`.

## 3. Teste real da 0.3.4 no POCO F2 Pro (antes da correção)

- **Atualização automática pelo app (0.3.3 → 0.3.4):** a tela Atualização mostrou
  "Versão instalada: 0.3.3 (código 6)"; ao tocar em **Verificar atualizações
  agora**, apareceu "Atualização disponível: versão 0.3.4 (código 7). Tamanho:
  4.55 MB. SHA-256: dcbda770...". **Baixar e instalar atualização** baixou o APK,
  conferiu tamanho, SHA-256 e assinatura, abriu o instalador do Android ("Quer
  atualizar esse app?") e instalou a 0.3.4 (código 7) após a "Verificação de
  segurança Xiaomi" ("Passou nos testes de segurança", "Nenhum risco detectado").
  Na primeira tentativa o Google Play Protect mostrou "Este app ainda não foi
  analisado pelo Play Protect"; na segunda tentativa a instalação seguiu até o
  fim. Os dados foram preservados (a instalação identificada é a mesma).
- **Tela Bluetooth:** tocar em **Teste de conexão Bluetooth com o analizador**
  pediu a permissão "dispositivos próximos" (Android 12); ao conceder, a tela
  mostrou "Bluetooth ligado.", listou os 2 dispositivos já pareados no aparelho
  (W600_3AFB e E03_872B) com os botões **Testar conexão Bluetooth: <nome>** e o
  botão **Testar conexão Bluetooth com o analizador**.
- Ao testar, os dois dispositivos falharam com `Não foi possível conectar pelo
  Bluetooth: UID 10037 / PID 11612 lacks permission android.permission.BLUETOOTH`.
  A pilha mostra `SecurityException` em `IBluetoothSocketManager.connectSocket`
  (`BluetoothSocket.connect`). Os relatórios foram criados e, após o deploy do
  Worker, enviados automaticamente como issues #7 e #8 (categoria
  `bluetooth_connect`, módulo `application.controller`, v0.3.4).
- O simulador não foi testado na 0.3.4; foi validado na 0.3.3 e os testes
  instrumentados passaram.

## 4. Testes da 0.3.5

- `./gradlew test :app:compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (local).
- Worker (`node --test`): 22 testes, 22 passando; deploy em 30/12/2026
  (`6bcce797-14e0-4181-afa4-27b55411d733`; `/health` com `configured: true`).
- CI (`52650050315`) e Testes instrumentados (`52650050232`, API 31 celular,
  API 34 celular, API 34 tablet): sucesso. Release assinada (run
  `52765142232`): todos os 6 jobs com sucesso.
- Teste no POCO F2 Pro (0.3.4 → 0.3.5 pelo app): a tela Atualização mostrou
  "Versão instalada: 0.3.4 (código 7)"; "Verificar atualizações agora" mostrou
  "Atualização disponível: versão 0.3.5 (código 8)", tamanho 4,55 MB, SHA-256
  `7e5041c5...`, publicada em 2026-12-30T14:06:41Z; "Baixar e instalar
  atualização" abriu "Quer atualizar esse app?". Na primeira tentativa o Google
  Play Protect mostrou "Este app ainda não foi analisado pelo Play Protect" e a
  instalação falhou ("O app não foi instalado", status 3; no log,
  `VerifyApps AdvancedProtection: ALLOW`). Na segunda tentativa o instalador
  passou direto pela verificação Xiaomi ("Passou nos testes de segurança",
  "Nenhum risco detectado") e instalou a 0.3.5 (código 8), com dados
  preservados. O app abriu com "Versão 0.3.5 (código 8)".
- Teste Bluetooth na 0.3.5: a tela mostrou "Bluetooth ligado." e os 2 pareados
  (W600_3AFB, E03_872B). "Testar conexão Bluetooth com o analizador" mostrou
  "Nenhum dispositivo Bluetooth pareado respondeu ao teste de protocolo do
  MINI60S/SARK100. Resultados: W600_3AFB: Não foi possível conectar pelo
  Bluetooth: read failed, socket might closed or timeout, read ret: -1... |
  E03_872B: ... read failed...". Não aparece mais o erro de permissão: o socket
  SPP tenta conectar de verdade; os dois dispositivos pareados não são o
  analisador. O relatório automático foi aceito pelo Worker e criou a issue #10
  (categoria `bluetooth_connect`, v0.3.5), fechada como teste.
- Simulador na 0.3.5: "Conectar simulador (sem hardware)" mostraram "Conectado:
  MINI60S/SARK100 (PC Link). Banner do aparelho: SARK SWR Analyzer V05. ...
  Modo: SIMULAÇÃO — os dados NÃO vêm do equipamento físico."
- Issues #7 e #8 (0.3.4) e #9 (falha de DNS da 0.3.3, sem conectividade) foram
  fechadas como teste; nenhuma issue aberta.

## 5. Limitações

- Continua sem teste um MINI60S com módulo Bluetooth físico; no Poco os dois
  dispositivos pareados não são o analisador. O teste real com o módulo depende
  do proprietário do MINI60S.
- O aplicativo não pareia dispositivos e não entra no modo PC Link.
- O MINI60S físico (USB ou Bluetooth) continua sem teste.

## 6. Release

- Tag: `v0.3.5` (commit `f7929fd`), run 8 (`52765142232`), publicada em
  2026-12-30T14:06:41Z.
- URL: https://github.com/danielbernardini-pp5ft/antennalab/releases/tag/v0.3.5
- APK: `antennalab-0.3.5.apk`, 4.775.709 bytes, SHA-256
  `7e5041c5d67512e7cd17a89f7cba0439b8fe83f7eb25b064494d2909b6c2dde7`.
- `update.json`: versionCode 8, versionName 0.3.5.
- Assinatura: mesma chave (`9c1230c2...`).
- Permissões Bluetooth no APK: `BLUETOOTH`, `BLUETOOTH_ADMIN` e
  `BLUETOOTH_CONNECT`, sem `maxSdkVersion`.
- Release conferida em `C:\Users\Daniel\Documents\AntennaLab-secrets\release-0.3.5\`.

## 7. Próximos passos

- Testar com um MINI60S que tenha o módulo Bluetooth físico (parear no Android
  com o PIN habitual 1234, colocar o analisador em PC Link e usar Testar conexão
  Bluetooth com o analizador).
