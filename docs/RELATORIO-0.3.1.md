# Relatório da versão 0.3.1 — diagnóstico remoto ativo

## 1. Resumo

A versão 0.3.1 liga o diagnóstico remoto de ponta a ponta. O Cloudflare Worker
foi publicado, o GitHub App foi criado e instalado no repositório, a chave
privada ficou somente no segredo do Worker e a variable `DIAGNOSTICS_URL` foi
definida no GitHub. O APK oficial passa a ser compilado com o endpoint do
Worker, então o envio de relatórios deixa de mostrar "não configurado neste
build". O envio automático continua desligado por padrão (opt-in).

O código do aplicativo não ganhou recursos novos em relação à 0.3.0; a mudança
principal é de infraestrutura e de versão. Nada foi validado com o MINI60S
físico.

## 2. O que foi feito

- **Cloudflare Worker**: publicado no subdomínio `workers.dev` `antennalab` da
  conta Cloudflare, em `https://antennalab-diagnostics.antennalab.workers.dev`
  (endpoint `/v1/reports`, saúde `/health`).
- **Limite de taxa**: criado o namespace KV `ANTENNALAB_RATE_LIMIT` e o binding
  `RATE_LIMIT_KV` no `infra/diagnostics-relay/wrangler.toml`.
- **GitHub App**: criado o App `antennalab-diagnostics` (App ID `6454314`) e
  instalado no repositório `danielbernardini-pp5ft/antennalab` (Installation ID
  `199117950`). O `wrangler.toml` recebeu os dois IDs.
- **Chave privada**: enviada ao Worker como segredo `GITHUB_APP_PRIVATE_KEY`,
  sem passar por argumentos de linha de comando, logs ou commits. O arquivo
  `.pem` e o `github-app.json` ficam fora do repositório, em
  `Documentos/AntennaLab-secrets`.
- **Correção do nome do segredo**: o Worker lia `GITHUB_PRIVATE_KEY`, enquanto a
  documentação e o `wrangler.toml` usavam `GITHUB_APP_PRIVATE_KEY`. O código
  (`worker.js`, `github.js`) e os testes foram padronizados em
  `GITHUB_APP_PRIVATE_KEY`. Sem essa correção, `/health` responderia
  `configured: false` e o envio falharia com configuração ausente.
- **Variable do GitHub**: `DIAGNOSTICS_URL` definida com
  `https://antennalab-diagnostics.antennalab.workers.dev/v1/reports`; o workflow
  de release já a repassa ao Gradle (`-PantennalabDiagnosticsUrl`).
- **Versão**: padrão do app atualizado para 0.3.1 (código 4).
- **Documentação**: `docs/DIAGNOSTICO.md`, `docs/DEPLOY-WORKER.md`,
  `infra/diagnostics-relay/README.md`, `docs/GUIA-PROPRIETARIO-MINI60S.md` e
  `README.md` atualizados com o estado da implantação.

## 3. Arquivos principais

- `infra/diagnostics-relay/wrangler.toml`
- `infra/diagnostics-relay/src/worker.js`
- `infra/diagnostics-relay/src/github.js`
- `infra/diagnostics-relay/test/worker.test.js`
- `app/build.gradle.kts`
- `README.md`, `docs/DIAGNOSTICO.md`, `docs/DEPLOY-WORKER.md`,
  `docs/GUIA-PROPRIETARIO-MINI60S.md`, `docs/RELATORIO-0.3.1.md` (novo),
  `infra/diagnostics-relay/README.md`

## 4. Testes e verificação do Worker

- `node --test` em `infra/diagnostics-relay`: 22 testes, 0 falhas.
- `wrangler deploy --dry-run`: empacotamento e bindings conferidos.
- `wrangler deploy` e `wrangler secret put GITHUB_APP_PRIVATE_KEY`: publicação
  concluída.
- `GET /health`: `{"status":"ok","service":"antennalab-diagnostics","configured":true}`.
- `POST /v1/reports` com relatório de teste: issue criada no GitHub com o rótulo
  `diagnostics`; um reenvio posterior do mesmo relatório retornou
  `{"status":"duplicate",...}` e foi registrado como comentário. As duas issues
  de teste foram fechadas depois da validação.
- Observação: um reenvio imediatamente após a criação da issue (na mesma
  sequência de milissegundos) ainda pode abrir uma segunda issue, porque a
  listagem de issues do GitHub levou alguns segundos para incluir a issue
  recém-criada. Reenvios com alguns segundos de intervalo foram deduplicados.

Testes do aplicativo: os mesmos da 0.3.0 (JVM e 10 testes instrumentados por
emulador), executados de novo no CI e nos 3 emuladores. No commit `ca06900`, o
CI (testes unitários, APK debug e Worker) e os 3 emuladores passaram; o workflow
`Release assinada` da tag `v0.3.1` repetiu tudo com sucesso.

Teste no aparelho real (29/12/2026): POCO F2 Pro (Xiaomi lmi, Android 12, API
31), com o APK oficial 0.3.1 instalado via USB. O app abriu com "Versão 0.3.1
(código 4)"; as telas Diagnóstico e Configurações mostraram o serviço
`https://antennalab-diagnostics.antennalab.workers.dev/v1/reports` e o envio
automático desligado. Um relatório manual (`manual_report`) foi gerado e enviado
pelo app; o app mostrou "Enviado — problema número 3 no GitHub" e a issue #3 foi
criada com o rótulo `diagnostics`, os dados do aparelho e os eventos recentes,
sem dados pessoais. A issue de teste foi fechada depois da validação. O MINI60S
físico não estava conectado; a conexão USB com o equipamento não foi testada.

## 5. Limitações e pendências

- O MINI60S físico continua sem teste; driver e simulador não comprovam o
  hardware.
- A deduplicação por fingerprint depende da listagem de issues do GitHub; há uma
  janela curta (segundos) após a criação em que um reenvio pode duplicar a issue.
- Alterações futuras no Worker exigem `wrangler deploy` manual pelas contas do
  mantenedor; a chave privada do App deve continuar fora do repositório.
- Revisão manual com TalkBack em aparelho real continua recomendada.

## 6. Release

- Tag: `v0.3.1` (commit `ca06900`)
- URL: https://github.com/danielbernardini-pp5ft/antennalab/releases/tag/v0.3.1
- APK: https://github.com/danielbernardini-pp5ft/antennalab/releases/download/v0.3.1/antennalab-0.3.1.apk
  (4.763.549 bytes; SHA-256 `79870a6ec5a6ba84de6a1cb0b312fb9322041cab9c8533ab33fdbfcf18a45502`)
- Manifesto: https://github.com/danielbernardini-pp5ft/antennalab/releases/latest/download/update.json
  (`versionCode` 4, `versionName` 0.3.1, mesmo SHA-256, tamanho e notas da tag)
- Verificações no APK baixado: `aapt` confirma `versionCode` 4 e `versionName`
  0.3.1; `apksigner` confirma signatário único
  `CN=AntennaLab, OU=PP5FT, O=AntennaLab, C=BR`, certificado SHA-256
  `9c1230c2b06cdf52a9e6710d49ff1311eeb370427a0dcc306713aaa3b9d116ee` (o mesmo das
  versões 0.1.0, 0.2.0 e 0.3.0); `sha256sum` e o asset `.sha256` batem com o
  `update.json`; o `classes.dex` contém
  `https://antennalab-diagnostics.antennalab.workers.dev/v1/reports`, então o
  endpoint de diagnóstico está embutido no APK oficial.
- Workflow `Release assinada` da tag `v0.3.1` (execução número 4): sucesso em CI
  e Worker, 3 emuladores (API 31 celular, API 34 celular, API 34 tablet) e
  publicação.
