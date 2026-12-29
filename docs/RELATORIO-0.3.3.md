# Relatório da versão 0.3.3 — envio automático sem duplicatas

## 1. Resumo

A versão 0.3.3 corrige um envio duplicado encontrado no teste real da 0.3.2 no
POCO F2 Pro. Ao reabrir o app com um relatório pendente, o Job periódico
(JobScheduler, a cada 6 h) e o envio imediato agendado no início do app rodaram
ao mesmo tempo. As duas execuções leram o mesmo relatório como pendente e o
enviaram duas vezes; o Worker criou duas issues (#4 e #5) do mesmo relatório
(`manual_report`, ID `61e93427-e63c-4602-b94c-b33e706c3a6e`).

A correção serializa o envio: `DiagnosticsManager.uploadPending` e
`DiagnosticsManager.uploadReport` agora são `@Synchronized`, usando o mesmo
bloqueio do `DiagnosticsManager`. A segunda execução só começa depois que a
primeira termina, relê o estado (já `SENT`) e não reenvia o relatório.

## 2. Arquivos

- `app/src/main/java/br/org/antennalab/diagnostics/DiagnosticsManager.kt`
- `app/build.gradle.kts`
- `docs/RELATORIO-0.3.3.md`, `README.md`

## 3. Testes manuais no POCO F2 Pro com o simulador (0.3.2)

Antes da correção, a 0.3.2 foi instalada e testada com o simulador interno:

- App aberto com "Versão 0.3.2 (código 5)".
- Assistente de conexão: conectar o simulador levou ao passo 4 com
  "Conectado: MINI60S/SARK100 (PC Link). Modo: SIMULAÇÃO".
- Assistente de calibração: conferência com carga de 50 Ω em 7.1 MHz deu
  "MODO SIMULAÇÃO — ROE 1.00:1, resistência 50 Ω, reatância módulo 0 Ω,
  impedância módulo 50 Ω".
- Varredura de 7.0 a 7.3 MHz, passo 25 kHz: "SIMULAÇÃO concluída com 12
  pontos"; resultados com menor ROE 1.00:1 em 7 MHz e análise estimada.
- Diagnóstico: "Envio automático: ligado (sempre)", endpoint
  `https://antennalab-diagnostics.antennalab.workers.dev/v1/reports`,
  estado "conectado ao simulador". O checkbox de opt-in não existe mais.
- Envio automático: um relatório manual ficou "Aguardando envio (tentativas:
  0)"; ao fechar e reabrir o app (sem tocar em enviar), o relatório foi enviado
  sozinho. Esse teste expôs a duplicação (#4 e #5), corrigida nesta versão.

## 4. Testes da 0.3.3

### 4.1 Testes automáticos

- `:app:testDebugUnitTest` e `:app:compileDebugAndroidTestKotlin`: BUILD
  SUCCESSFUL (local, commit `3b4b1db`).
- CI e Testes instrumentados (emulador) no commit `3b4b1db`: sucesso nos três
  emuladores (API 31 celular, API 34 celular, API 34 tablet).
- Release assinada (run 6): todos os jobs com sucesso (Worker, testes unitários
  e APK debug, três emuladores e compilação/assinatura/publicação).

### 4.2 Repetição no POCO F2 Pro com o simulador

POCO F2 Pro, Android 12 (API 31); 0.3.3 instalada por cima da 0.3.2 (dados
preservados):

- Tela inicial: "Versão 0.3.3 (código 6)".
- Conexão: o simulador conectou ("Conectado: MINI60S/SARK100 (PC Link) ...
  Modo: SIMULAÇÃO — os dados NÃO vêm do equipamento físico").
- Configurações: o texto diz que o envio automático de diagnósticos fica sempre
  ligado; não há checkbox de opt-in.
- Diagnóstico: "Envio automático: ligado (sempre)", endpoint correto.
- Relatório manual `df487b5d-ffa4-47d3-8964-ac972f40a2b5` criado em
  2026-12-29T22:41:33Z no modo SIMULAÇÃO, "Aguardando envio (tentativas: 0)".
  O app foi forçado a fechar e reaberto sem tocar em "Enviar".
- O relatório foi enviado sozinho. Foi criada **uma única issue**: #6
  (`manual_report`, v0.3.3, SIMULAÇÃO). O app mostra "Enviado — problema número
  6 no GitHub". O mesmo teste na 0.3.2 criou duas issues (#4 e #5); na 0.3.3
  criou uma. A issue #6 foi fechada como teste.
- As telas de varredura, calibração e resultados não mudaram entre 0.3.2 e
  0.3.3 (a única mudança de código foi a serialização do envio); esses fluxos
  foram validados com o simulador na 0.3.2 no mesmo aparelho.

## 5. Limitações

- O MINI60S físico continua sem teste.
- O envio automático não tem opção de desligar no aplicativo.
- O teste do envio automático foi feito no POCO F2 Pro com o simulador interno;
  a conexão USB com o MINI60S físico não foi testada.

## 6. Release

- Tag: `v0.3.3` (commit `3b4b1db`).
- URL: https://github.com/danielbernardini-pp5ft/antennalab/releases/tag/v0.3.3
- Run "Release assinada" 6, publicado em 2026-12-29T22:31:58Z.
- APK: `antennalab-0.3.3.apk`, 4.763.445 bytes, SHA-256
  `23a6c6f07759e55ec611d7cfdbba63089f5eaf62126b5012b429875d530f3226`.
- `update.json`: versionCode 6, versionName 0.3.3.
- Assinatura: mesma chave (`9c1230c2...`). Endpoint de diagnósticos presente no
  dex; o texto "opt-in" está ausente do APK.
