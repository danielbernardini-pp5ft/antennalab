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
emulador), executados de novo no CI e nos 3 emuladores para o commit da tag
`v0.3.1`.

## 5. Limitações e pendências

- O MINI60S físico continua sem teste; driver e simulador não comprovam o
  hardware.
- A deduplicação por fingerprint depende da listagem de issues do GitHub; há uma
  janela curta (segundos) após a criação em que um reenvio pode duplicar a issue.
- Alterações futuras no Worker exigem `wrangler deploy` manual pelas contas do
  mantenedor; a chave privada do App deve continuar fora do repositório.
- Revisão manual com TalkBack em aparelho real continua recomendada.

## 6. Release

A preencher após a publicação da tag `v0.3.1`.
