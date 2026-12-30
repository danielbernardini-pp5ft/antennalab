# Manual de implantação do Cloudflare Worker

O Worker (`infra/diagnostics-relay`) recebe os relatórios do AntennaLab em
`POST /v1/reports`, valida os dados, aplica filtro de privacidade e limite de
taxa, e cria ou comenta uma issue no GitHub usando o GitHub App.

## Instância de produção (29/12/2026; atualizada em 30/12/2026)

- Endpoint: `https://antennalab-diagnostics.antennalab.workers.dev/v1/reports`
- Saúde: `https://antennalab-diagnostics.antennalab.workers.dev/health`
- Subdomínio `workers.dev` da conta: `antennalab`
- GitHub App `antennalab-diagnostics`: App ID `6454314`, instalação `199117950` no repositório `danielbernardini-pp5ft/antennalab`
- Limite de taxa em KV: namespace `ANTENNALAB_RATE_LIMIT`, binding `RATE_LIMIT_KV`
- Segredo `GITHUB_APP_PRIVATE_KEY` configurado no Worker; variable `DIAGNOSTICS_URL` definida no repositório
- Atualização de 30/12/2026: aceita as categorias `bluetooth_connect` e `bluetooth_permission` (versão `6bcce797-14e0-4181-afa4-27b55411d733`; `node --test` com 22 testes passando). Antes, o app 0.3.4 recebeu HTTP 400 "category desconhecida"
- Teste de fumaça: `/health` com `configured: true`; o POST de teste criou uma issue e o reenvio foi tratado como duplicado

Os passos abaixo reinstalam ou alteram o Worker.

Pré-requisitos: conta Cloudflare com Workers, GitHub App criado e instalado
(`docs/GITHUB-APP.md`), Node.js 24 no computador.

## 1. Testar localmente (não precisa de conta)

```bash
cd infra/diagnostics-relay
node --test
```

## 2. Configurar o `wrangler.toml`

Edite `infra/diagnostics-relay/wrangler.toml`:

```toml
[vars]
GITHUB_REPO = "danielbernardini-pp5ft/antennalab"
GITHUB_APP_ID = "<App ID do GitHub App>"
GITHUB_INSTALLATION_ID = "<Installation ID>"
ISSUE_LABELS = "diagnostics"
RATE_LIMIT_MAX = "20"
```

## 3. Fazer login e publicar

```bash
cd infra/diagnostics-relay
npx wrangler login
npx wrangler secret put GITHUB_APP_PRIVATE_KEY
```

Quando o `wrangler` pedir o valor do segredo, cole o **conteúdo completo** do
arquivo `.pem` (inclusive as linhas `-----BEGIN ...-----` e `-----END ...-----`).

```bash
npx wrangler deploy
```

O deploy imprime a URL pública, por exemplo:
`https://antennalab-diagnostics.<seu-subdominio>.workers.dev`.

## 4. Conferir

```bash
curl https://antennalab-diagnostics.<seu-subdominio>.workers.dev/health
```

Resposta esperada: `{"status":"ok","service":"antennalab-diagnostics","configured":true}`.

Se `configured` for `false`, confira as variáveis e o segredo acima.

## 5. Teste de ponta a ponta (opcional, sem o app)

Crie um relatório mínimo e envie com `curl`:

```bash
curl -X POST "https://antennalab-diagnostics.<seu-subdominio>.workers.dev/v1/reports" \
  -H "Content-Type: application/json" \
  -d '{
    "schema": "antennalab.diagnostic_report",
    "schema_version": 1,
    "report_id": "teste-manual-0001",
    "created_at_ms": 1798459200000,
    "category": "manual_report",
    "module": "teste.manual",
    "description": "Teste de implantação do Worker.",
    "simulated": true,
    "fingerprint": "'"$(printf 'a%.0s' {1..64})"'",
    "app": {"version_name": "0.2.0", "version_code": 2, "build_date": "2026-12-28T00:00:00Z"},
    "device": {"manufacturer": "Teste", "model": "Curl", "android": "Linux"},
    "usb": {},
    "protocol": [],
    "steps": [],
    "stack_trace": "",
    "install_id": "install-teste-0001"
  }'
```

Resposta esperada: `{"status":"received","issue_number":N,"issue_url":"..."}`.
Enviar o mesmo relatório de novo deve responder `"status":"duplicate"` e
adicionar um comentário na issue existente.

## 6. Ligar o aplicativo ao Worker

Sem alterar o código-fonte, o endpoint entra por configuração de build:

- Local (Gradle): `-PantennalabDiagnosticsUrl=https://.../v1/reports`
  ou variável de ambiente `ANTENNALAB_DIAGNOSTICS_URL`.
- GitHub Actions (release): variável de repositório `DIAGNOSTICS_URL`:
  ```bash
  gh variable set DIAGNOSTICS_URL --repo danielbernardini-pp5ft/antennalab \
    --body "https://antennalab-diagnostics.<seu-subdominio>.workers.dev/v1/reports"
  ```
- Depois publique uma nova release (tag `vX.Y.Z`). O app mostra o endpoint na tela
  Diagnóstico. Sem endpoint, os relatórios ficam guardados como pendentes.

## 7. Limite de taxa entre isolates (recomendado)

Sem KV, o limite é contado por isolate do Worker. Para contar de forma
consistente:

```bash
npx wrangler kv namespace create ANTENNALAB_RATE_LIMIT
```

Copie o `id` gerado e descomente `[[kv_namespaces]]` no `wrangler.toml` com
`binding = "RATE_LIMIT_KV"`. Depois rode `npx wrangler deploy` novamente.

## 8. Solução de problemas

| Sintoma | Causa provável | Ação |
| --- | --- | --- |
| `configured:false` no `/health` | variável ou segredo ausente | conferir passos 2 e 3 |
| `502` `github_error` no app | token/App sem permissão de Issues ou instalação errada | revisar permissões e Installation ID |
| `503 service_not_configured` | Worker sem configuração | completar `wrangler.toml` e segredo |
| `429 rate_limited` | muitos relatórios por hora | normal; o app tenta de novo depois |
| `400 invalid_report` | relatório fora do esquema | atualizar o app; investigar o campo citado em `message` |

## Segurança

- A chave privada do App fica apenas no segredo do Worker (`GITHUB_APP_PRIVATE_KEY`).
- O APK não contém token, PAT nem chave do GitHub.
- O Worker aplica validação de esquema, limite de 128 KB, limites de texto,
  filtro de privacidade e limite de requisições.
- Logs do Worker não incluem tokens nem conteúdo sensível.
