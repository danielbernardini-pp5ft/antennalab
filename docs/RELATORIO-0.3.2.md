# Relatório da versão 0.3.2 — envio automático sempre ligado e download dos relatórios

## 1. Resumo

A versão 0.3.2 muda o envio de diagnósticos para **sempre ligado**, por decisão
do proprietário. O opt-in e o interruptor de ligar/desligar foram removidos do
aplicativo: os relatórios pendentes são enviados sozinhos quando o aparelho tem
internet.

A versão também acrescenta uma ferramenta para baixar automaticamente os
relatórios do GitHub: `tools/diagnostics/fetch-reports.mjs`.

Nada foi validado com o MINI60S físico.

## 2. O que mudou no aplicativo

- Removido o opt-in: `SettingsStore` não guarda mais a preferência
  `diagnostics_auto_send`; instalações anteriores passam a enviar
  automaticamente ao atualizar para a 0.3.2.
- `AntennaLabApp.onCreate`: agenda sempre o Job periódico de envio e um envio
  imediato quando o endpoint está configurado.
- `DiagnosticsManager.report`: agenda o envio imediato sempre que há endpoint.
- `DiagnosticsUploadJobService.schedule(context)`: não recebe mais o parâmetro
  `autoSend` e não cancela mais o Job; o envio periódico (a cada 6 h, com rede)
  fica sempre agendado.
- `DiagnosticsActivity` e `SettingsActivity`: removido o checkbox "Enviar
  diagnósticos automaticamente (opt-in)". O texto informa que o envio automático
  fica sempre ligado; a tela Diagnóstico mostra "Envio automático: ligado
  (sempre)" e avisa que os relatórios pendentes são enviados sozinhos quando há
  internet.
- O envio manual continua disponível: "Enviar relatórios pendentes agora",
  "Enviar relatório de ... agora" e "Gerar relatório manual (ver antes de
  enviar)".
- Documentação atualizada (`README.md`, `docs/DIAGNOSTICO.md`,
  `docs/PRIVACIDADE.md`, `docs/GUIA-PROPRIETARIO-MINI60S.md`,
  `docs/ARQUITETURA.md`, `docs/ASSISTENTES.md`, `docs/RELATORIOS-AUTOMATICOS.md`).

## 3. Ferramenta para baixar os relatórios

- `tools/diagnostics/fetch-reports.mjs` (novo): baixa as issues com o rótulo
  `diagnostics` (abertas e fechadas), com todos os comentários, e grava
  `issue-NNNN.json`, `issue-NNNN.md` e `index.json`. É incremental: usa o
  `updated_at` para baixar só o que mudou. Modo `--watch --interval <segundos>`
  para baixar automaticamente; opções `--out`, `--repo`, `--label`, `--state`.
  Usa `GITHUB_TOKEN`/`GH_TOKEN` ou o token do `gh` CLI; é somente leitura no
  GitHub.
- `docs/RELATORIOS-AUTOMATICOS.md` (novo): uso, opções, saída, agendamento no
  Windows e no cron.
- `.gitignore`: pasta padrão `relatorios-diagnostico/` ignorada.
- Teste local: baixou as issues #1, #2 e #3 (29/12/2026); a segunda execução
  baixou 0 e pulou as 3 sem mudança.

## 4. Arquivos principais

- `app/src/main/java/br/org/antennalab/AntennaLabApp.kt`
- `app/src/main/java/br/org/antennalab/data/SettingsStore.kt`
- `app/src/main/java/br/org/antennalab/diagnostics/DiagnosticsManager.kt`
- `app/src/main/java/br/org/antennalab/diagnostics/DiagnosticsUploadJobService.kt`
- `app/src/main/java/br/org/antennalab/ui/DiagnosticsActivity.kt`
- `app/src/main/java/br/org/antennalab/ui/SettingsActivity.kt`
- `app/build.gradle.kts`
- `tools/diagnostics/fetch-reports.mjs` (novo)
- `docs/RELATORIOS-AUTOMATICOS.md`, `docs/RELATORIO-0.3.2.md` (novos)
- `README.md`, `docs/DIAGNOSTICO.md`, `docs/PRIVACIDADE.md`,
  `docs/GUIA-PROPRIETARIO-MINI60S.md`, `docs/ARQUITETURA.md`,
  `docs/ASSISTENTES.md`, `.gitignore`

## 5. Testes

- Worker (`node --test` em `infra/diagnostics-relay`): 22 testes, 0 falhas
  (código do Worker não mudou nesta versão).
- Aplicativo: testes JVM e instrumentados executados no CI e nos 3 emuladores.
- Ferramenta de relatórios: execução real contra o GitHub, download das issues
  #1–#3 e teste de execução incremental.

Os testes NÃO comprovam o funcionamento com o MINI60S físico.

## 6. Limitações e pendências

- O envio automático não tem opção de desligar no aplicativo nesta versão.
- O JobScheduler é controlado pelo Android; fabricantes como a Xiaomi podem
  atrasar a execução periódica. Ao criar um relatório, o app também agenda um
  envio imediato.
- O MINI60S físico continua sem teste.
- Revisão manual com TalkBack ligado em aparelho real continua necessária.

## 7. Release

A preencher após a publicação da tag `v0.3.2`.
