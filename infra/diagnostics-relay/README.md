# Relay de diagnóstico do AntennaLab (Cloudflare Worker + GitHub App)

Este Worker recebe relatórios do aplicativo, valida e limpa os dados e registra o
relatório como issue no repositório `danielbernardini-pp5ft/antennalab`.
O APK não contém token do GitHub: só conhece o endereço HTTPS do Worker.

Guias passo a passo com os comandos exatos: [`docs/DEPLOY-WORKER.md`](../../docs/DEPLOY-WORKER.md)
(Cloudflare) e [`docs/GITHUB-APP.md`](../../docs/GITHUB-APP.md) (GitHub App).

**Instância de produção:** `https://antennalab-diagnostics.antennalab.workers.dev`
(endpoint `/v1/reports`; saúde `/health`).

## Endpoints

| Método | Caminho | Resposta |
| --- | --- | --- |
| `GET` | `/health` | `200 {"status":"ok"}` |
| `POST` | `/v1/reports` | `200 {"status":"received","issue_number":N,"issue_url":"..."}` ou `{"status":"duplicate",...}` |
| outros | qualquer | `404`, `405` ou `415` |

Erros: `400` relatório inválido, `413` grande demais, `429` limite de taxa (com `Retry-After`),
`502` falha no GitHub (o app tenta de novo), `503` configuração ausente.

## Como o relatório vira issue

1. Valida o esquema (`antennalab.diagnostic_report`, versão 1), categoria conhecida,
   `report_id` e `fingerprint` (SHA-256 de 64 hex).
2. Aplica um segundo filtro de privacidade (tokens, e-mails, senhas, caminhos pessoais).
3. Limita tamanhos (descrição 5 mil caracteres, 60 eventos, 20 trocas de protocolo, pilha 20 mil).
4. Limita taxa por instalação (ou IP), padrão 20 relatórios por hora.
5. Autentica no GitHub com um GitHub App (JWT RS256 → token de instalação).
6. Procura issue **aberta** com rótulo `diagnostics` que contenha
   `<!-- antennalab-fingerprint: ... -->`.
   - Se existir: adiciona um comentário "Relatório repetido".
   - Se não existir: cria a issue `[diagnóstico] <categoria> · <módulo> · v<versão>`.

## Configuração (uma vez)

1. **Rótulo**: no GitHub, crie o rótulo `diagnostics` no repositório.
2. **GitHub App** (Settings → Developer settings → GitHub Apps → New GitHub App):
   - Homepage: `https://github.com/danielbernardini-pp5ft/antennalab`
   - Webhook: desmarque "Active" (não é usado).
   - Permissões do repositório: **Issues: Read and write**, **Metadata: Read-only**.
   - "Only on this account" → criar.
   - Anote o **App ID**. Gere uma **private key** e guarde o arquivo `.pem` fora do repositório.
   - Instale o App no repositório `antennalab`. Anote o **Installation ID**
     (aparece no endereço `https://github.com/settings/installations/<ID>`).
3. **Cloudflare** (conta com Workers):
   ```bash
   cd infra/diagnostics-relay
   npx wrangler login
   ```
   Edite `wrangler.toml` com `GITHUB_APP_ID`, `GITHUB_INSTALLATION_ID` e `GITHUB_REPO`.
   Configure a chave privada como segredo (cole o conteúdo do `.pem`):
   ```bash
   npx wrangler secret put GITHUB_APP_PRIVATE_KEY
   npx wrangler deploy
   ```
   Opcional: crie um KV e descomente `[[kv_namespaces]]` para limite de taxa
   consistente entre isolates (sem KV, o limite vale por isolate).
4. **Teste de fumaça**:
   ```bash
   curl https://antennalab-diagnostics.<seu-subdominio>.workers.dev/health
   ```
   Deve responder `{"status":"ok","service":"antennalab-diagnostics"}`.
5. **Ligar o app ao Worker**: use `-PantennalabDiagnosticsUrl=https://.../v1/reports`
   no Gradle ou defina a variável de repositório `DIAGNOSTICS_URL` no GitHub Actions.
   Sem essa configuração, os relatórios ficam guardados no aparelho como pendentes.

## Testes locais

```bash
cd infra/diagnostics-relay
node --test
```

Os testes usam um GitHub simulado (substituem `fetch`), geram um JWT RS256 real e
cobrem validação, filtro de privacidade, criação de issue, deduplicação, limite de
taxa, tamanho máximo, 405/415/404, 502 e fallback de rótulo inexistente.

## Limitações conhecidas

- Não há token de ingestão no APK por decisão de segurança; a proteção é validação
  estrita, limites de tamanho, limite de taxa e o filtro de privacidade.
- O limite de taxa sem KV é aproximado.
- A busca de duplicidade olha as 100 issues abertas mais recentes com o rótulo.
- O deploy real e a criação do GitHub App dependem das contas do mantenedor.
