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

- `:app:testDebugUnitTest` e `:app:compileDebugAndroidTestKotlin`: a preencher.
- CI e 3 emuladores: a preencher.
- Repetição no POCO F2 Pro com o simulador: a preencher (instalar a 0.3.3,
  gerar relatório manual pendente, reabrir o app e conferir que abre uma única
  issue).
- APK e release: a preencher.

## 5. Limitações

- O MINI60S físico continua sem teste.
- O envio automático não tem opção de desligar no aplicativo.
- O teste do envio automático foi feito no POCO F2 Pro com o simulador interno;
  a conexão USB com o MINI60S físico não foi testada.

## 6. Release

A preencher após a publicação da tag `v0.3.3`.
