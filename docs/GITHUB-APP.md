# Manual do GitHub App (diagnóstico remoto)

O Worker usa um **GitHub App** para abrir issues no repositório. Nenhum token
do GitHub fica no APK.

## 1. Criar o App

1. Abra https://github.com/settings/apps/new (na conta `danielbernardini-pp5ft`).
2. Preencha:
   - **GitHub App name**: `AntennaLab Diagnostics` (ou outro nome livre).
   - **Homepage URL**: `https://github.com/danielbernardini-pp5ft/antennalab`.
   - **Webhook**: desmarque **Active** (não é usado).
3. Em **Repository permissions**:
   - **Issues**: `Read and write`.
   - **Metadata**: `Read-only` (obrigatório, já selecionado).
   - Nenhuma outra permissão é necessária.
4. Em **Where can this GitHub App be installed?**: `Only on this account`.
5. Clique em **Create GitHub App**.
6. Anote o **App ID** mostrado na página do App (ex.: `123456`).
7. Em **Private keys**, clique em **Generate a private key**.
   O navegador baixa um arquivo `.pem`. Guarde-o fora do repositório
   (ex.: `C:\Users\Daniel\Documents\AntennaLab-secrets\github-app.private-key.pem`).
   **Nunca** faça commit do `.pem`.
8. Na seção **Install App**, clique em **Install** e instale o App no
   repositório `danielbernardini-pp5ft/antennalab`.
9. Depois de instalado, abra a URL de instalações:
   `https://github.com/settings/installations`. O **Installation ID** aparece no
   endereço do link de configuração da instalação
   (`https://github.com/settings/installations/<ID>`). Anote esse número.

## 2. Rótulo no repositório

Crie o rótulo usado nas issues (já criado no repositório):

```bash
gh label create diagnostics --repo danielbernardini-pp5ft/antennalab \
  --color 0e8a16 --description "Relatórios automáticos do AntennaLab"
```

Se o rótulo não existir, o Worker cria a issue sem rótulo (fallback automático).

## 3. Rotação da chave privada

1. Gere uma nova private key no App.
2. Atualize o segredo do Worker:
   ```bash
   cd infra/diagnostics-relay
   npx wrangler secret put GITHUB_APP_PRIVATE_KEY
   ```
3. Revogue a chave antiga na página do App.
4. Apague o `.pem` antigo do computador.

## 4. Verificação

Depois de configurar o Worker (`docs/DEPLOY-WORKER.md`):

```bash
curl https://<seu-worker>.workers.dev/health
# {"status":"ok","service":"antennalab-diagnostics","configured":true}
```

Se `configured` for `false`, falta alguma variável ou segredo no Worker
(`GITHUB_APP_ID`, `GITHUB_INSTALLATION_ID`, `GITHUB_REPO` ou `GITHUB_APP_PRIVATE_KEY`).
