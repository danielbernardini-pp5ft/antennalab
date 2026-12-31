# Relatório da versão 0.3.6 — correções dos relatórios de erro e conexão Bluetooth na tela Conexão
> **Nota (0.3.9):** o MINI60S tem Bluetooth integrado ao aparelho; onde se lê "módulo Bluetooth opcional", leia "Bluetooth integrado do MINI60S".

## 1. Resumo

A 0.3.6 corrige as falhas apontadas pelos relatórios de diagnóstico baixados
das issues do GitHub (issues #1 a #10, cópias em
`C:\Users\Daniel\Documents\AntennaLab-secrets\relatorios-erros\`) e garante que
a opção de conectar ao analisador pelo Bluetooth apareça na tela **Conexão**.

## 2. Relatórios de erro baixados

| Issue | Versão | Categoria | O que apontou | Situação na 0.3.6 |
| --- | --- | --- | --- | --- |
| #1 e #2 | 0.3.1 | `scan_error` | Teste de implantação do Worker; issues de teste | Sem ação |
| #3 a #6 | 0.3.1–0.3.3 | `manual_report` | Relatórios manuais de teste | Sem ação |
| #7 e #8 | 0.3.4 | `bluetooth_connect` | `lacks permission android.permission.BLUETOOTH` no socket SPP (Android 12/MIUI) | Corrigido na 0.3.5 |
| #9 | 0.3.3 | `update_error` | `Unable to resolve host "github.com"` mostrado em inglês na verificação de atualização | Mensagem em linguagem simples (sem conexão com a internet) mantendo o detalhe técnico |
| #10 | 0.3.5 | `bluetooth_connect` | `read failed, socket might closed or timeout, read ret: -1` em inglês | Mensagem em linguagem simples; o app explica que o dispositivo pareado pode não ser o módulo do analisador |
| #11 | 0.3.3 | `manual_report` | Relatório manual (simulador), outra instalação | Sem ação |
| #12 e #13 | 0.3.5 | `bluetooth_connect` | Outra instalação (aparelho do proprietário do analisador): `read failed, socket might closed or timeout` e `Tempo esgotado ao conectar o Bluetooth (8000 ms)` | Corrigido na 0.3.7 (fallback SPP seguro → sem autenticação → canal RFCOMM 1 e tempo limite de 15 s) |
| — (teste no POCO) | 0.3.5 | `update_error` (não criou issue) | 1ª tentativa de atualização barrada pelo Google Play Protect ("O app não foi instalado") | Dica na tela Atualização: tocar em Verificar app e tentar de novo (a 2ª tentativa costuma instalar) |

## 3. Correções

- **Atualização (#9):** `UpdaterCore` traduz erros de rede (sem internet/DNS,
  tempo esgotado, falha de conexão) para linguagem simples e mantém o detalhe
  técnico entre parênteses para o diagnóstico. Erros HTTP e outros continuam
  como antes.
- **Atualização (Play Protect):** a tela Atualização explica que o Google Play
  Protect pode mostrar "Este app ainda não foi analisado" e que, se a
  instalação falhar, deve-se tocar em **Baixar e instalar atualização** de novo.
- **Bluetooth (#10):** `BluetoothSppTransport` traduz os erros conhecidos do
  Android: `read failed`/`socket might closed`/`connection refused` → "o
  dispositivo pareado recusou ou fechou a conexão SPP ... fones, relógios e
  outros dispositivos pareados não respondem ao protocolo do MINI60S/SARK100";
  `lacks permission`/`SecurityException` → "o Android bloqueou o Bluetooth ...".
  O detalhe técnico vai entre parênteses.
- **Diagnóstico:** a classificação reconhece "bloqueou" + "bluetooth" como
  `bluetooth_permission`.
- **Opção Bluetooth na tela Conexão:** nova seção **Conexão Bluetooth com o
  analizador (módulo opcional)** com o estado do Bluetooth, botão **Atualizar
  dispositivos Bluetooth pareados**, botão **Abrir Bluetooth do Android para
  parear**, lista dos dispositivos pareados com botões **Conectar por
  Bluetooth: <nome>** e o botão **Teste de conexão Bluetooth com o analizador**.
  A seção aparece sempre: mostra aviso quando o aparelho não tem Bluetooth,
  quando falta a permissão de dispositivos próximos (pedida ao atualizar a lista
  ou ao conectar) ou quando o Bluetooth está desligado. O assistente de conexão
  também ganhou o botão de teste Bluetooth no passo 1, e a tela inicial cita
  "USB ou Bluetooth".
- **#7 e #8:** já corrigidas na 0.3.5 (`BLUETOOTH`/`BLUETOOTH_ADMIN` em todas as
  versões).

## 4. Arquivos

- `feature/updater/src/main/kotlin/br/org/antennalab/updater/UpdaterCore.kt`
  e `UpdaterTest.kt`.
- `app/src/main/java/br/org/antennalab/transport/BluetoothSppTransport.kt` e
  `app/src/test/java/br/org/antennalab/BluetoothSppTransportTest.kt`.
- `feature/diagnostics/.../DiagnosticsCore.kt` e `DiagnosticsTest.kt`.
- `app/src/main/java/br/org/antennalab/ui/UpdateActivity.kt`,
  `ConnectionActivity.kt`, `ConnectionAssistantActivity.kt`, `MainActivity.kt`.
- `app/src/androidTest/java/br/org/antennalab/BluetoothUiTest.kt` (teste da
  seção Bluetooth na tela Conexão).
- `app/build.gradle.kts` (0.3.6 / código 9), `README.md`,
  `docs/BLUETOOTH.md`, `docs/RELATORIO-0.3.6.md`.

## 5. Testes

- `./gradlew test :app:compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (local).
- Worker (`node --test`): 22 testes passando (inalterado).
- Novos testes: tradução de erros de rede (DNS e tempo esgotado), tradução de
  erros de Bluetooth (`read failed` e permissão), classificação de permissão
  Bluetooth, seção Bluetooth na tela Conexão (instrumentado).
- CI e emuladores: o primeiro run falhou no teste instrumentado novo
  (`telaDeConexaoMostraASecaoDeConexaoBluetooth`); depois de usar Espresso para
  rolar até os textos, os 3 emuladores passaram (run `52821820606`).
- Release assinada (run `52822974300`): todos os 6 jobs com sucesso.
- Teste no POCO F2 Pro (0.3.5 → 0.3.6 pelo app): a tela Atualização mostrou
  "Versão instalada: 0.3.5 (código 8)" e, ao verificar, "Atualização
  disponível: versão 0.3.6 (código 9)", tamanho 4,56 MB, SHA-256 `7897a86f...`,
  publicada em 2026-12-30T19:32:24Z. "Baixar e instalar atualização" abriu
  "Quer atualizar esse app?". Nas três primeiras tentativas o Google Play
  Protect apareceu ("Este app ainda não foi analisado pelo Play Protect"); ao
  tocar em "Verificar app" a instalação terminou em "O app não foi instalado"
  (status 3). Na tentativa seguinte o instalador passou direto pela verificação
  Xiaomi ("Passou nos testes de segurança", "Nenhum risco detectado") e
  instalou a 0.3.6 (código 9). Dados preservados.
- Tela Conexão na 0.3.6: a seção **Conexão Bluetooth com o analizador (módulo
  opcional)** apareceu com "Bluetooth ligado. 2 dispositivo(s) pareado(s)...",
  “Pareado: W600_3AFB” e “Pareado: E03_872B” com botões **Conectar por
  Bluetooth: <nome>**, **Atualizar dispositivos Bluetooth pareados**, **Abrir
  Bluetooth do Android para parear** e **Teste de conexão Bluetooth com o
  analizador**.
- Ao tocar em **Conectar por Bluetooth: W600_3AFB**, a tela mostrou "Falha na
  conexão Bluetooth com W600_3AFB: Não foi possível conectar pelo Bluetooth: o
  dispositivo pareado recusou ou fechou a conexão SPP (detalhe: read failed,
  socket might closed or timeout, read ret: -1). Verifique se ele é o módulo
  Bluetooth do analisador..." e a dica do assistente. O relatório automático
  criou a issue #14 (v0.3.6), fechada como teste.
- Simulador na 0.3.6: "Conectado ao SIMULADOR (MINI60S/SARK100 (PC Link)).
  Atenção: os dados são simulados, não vêm do equipamento físico."
- Issues #11 a #14 fechadas como teste; #12 e #13 (outra instalação, 0.3.5)
  deram origem à 0.3.7.

## 6. Limitações

- Continua sem teste um MINI60S com módulo Bluetooth físico; no POCO os
  dispositivos pareados (W600_3AFB e E03_872B) não são o analisador.
- O aplicativo não pareia dispositivos e não entra no modo PC Link.
- O MINI60S físico (USB ou Bluetooth) continua sem teste.

## 7. Release

- Tag: `v0.3.6` (commit `6e88f3e`), run 9 (`52822974300`), publicada em
  2026-12-30T19:32:24Z.
- URL: https://github.com/danielbernardini-pp5ft/antennalab/releases/tag/v0.3.6
- APK: `antennalab-0.3.6.apk`, 4.780.369 bytes, SHA-256
  `7897a86f7d767d98ab5ade2a307dad4c8a63b024c28356e3e6fee857e3895656`.
- `update.json`: versionCode 9, versionName 0.3.6.
- Assinatura: mesma chave (`9c1230c2...`).
- Permissões Bluetooth no APK: `BLUETOOTH`, `BLUETOOTH_ADMIN` e
  `BLUETOOTH_CONNECT`, sem `maxSdkVersion`.
- Release conferida em `C:\Users\Daniel\Documents\AntennaLab-secrets\release-0.3.6\`.
