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
- Local: `:app:testDebugUnitTest` e `:app:compileDebugAndroidTestKotlin`
  terminaram com sucesso (testes JVM e compilação dos testes instrumentados).
- GitHub Actions no commit `569f107`: CI (testes unitários, APK debug e Worker)
  e os 3 emuladores passaram. O workflow `Release assinada` da tag `v0.3.2`
  repetiu tudo com sucesso (execução número 5).
- Ferramenta de relatórios: execução real contra o GitHub, download das issues
  #1–#3 (JSON, Markdown e índice) e segunda execução com 0 downloads e 3 issues
  sem mudança.
- APK 0.3.2: `aapt` confirma `versionCode` 5 e `versionName` 0.3.2; `apksigner`
  confirma o mesmo certificado das versões anteriores; o `classes.dex` contém o
  endpoint de diagnóstico e o texto "sempre", e não contém "opt-in".

Os testes NÃO comprovam o funcionamento com o MINI60S físico.

## 6. Limitações e pendências

- O envio automático não tem opção de desligar no aplicativo nesta versão.
- O JobScheduler é controlado pelo Android; fabricantes como a Xiaomi podem
  atrasar a execução periódica. Ao criar um relatório, o app também agenda um
  envio imediato.
- O MINI60S físico continua sem teste.
- O teste no aparelho real com a 0.3.2 (envio automático sem toque) não foi
  feito; o POCO F2 Pro está com a 0.3.1 instalada.
- Revisão manual com TalkBack ligado em aparelho real continua necessária.

## 7. Release

- Tag: `v0.3.2` (commit `569f107`)
- URL: https://github.com/danielbernardini-pp5ft/antennalab/releases/tag/v0.3.2
- APK: https://github.com/danielbernardini-pp5ft/antennalab/releases/download/v0.3.2/antennalab-0.3.2.apk
  (4.763.461 bytes; SHA-256 `78f65f3e9b2b3621e59cab0dbe4c4c3e1a3b63396cfca4343780c5a78ae08361`)
- Manifesto: https://github.com/danielbernardini-pp5ft/antennalab/releases/latest/download/update.json
  (`versionCode` 5, `versionName` 0.3.2, mesmo SHA-256, tamanho e notas da tag)
- Verificações no APK baixado: `sha256sum` e o asset `.sha256` batem com o
  `update.json`; `aapt` confirma `versionCode` 5 e `versionName` 0.3.2;
  `apksigner` confirma signatário único
  `CN=AntennaLab, OU=PP5FT, O=AntennaLab, C=BR`, certificado SHA-256
  `9c1230c2b06cdf52a9e6710d49ff1311eeb370427a0dcc306713aaa3b9d116ee` (o mesmo das
  versões 0.1.0, 0.2.0, 0.3.0 e 0.3.1); o `classes.dex` contém
  `https://antennalab-diagnostics.antennalab.workers.dev/v1/reports` e não
  contém o texto "opt-in".
- Workflow `Release assinada` da tag `v0.3.2` (execução número 5): sucesso em CI
  e Worker, 3 emuladores (API 31 celular, API 34 celular, API 34 tablet) e
  publicação.
