# Relatório da Fase 2 — AntennaLab

Data: 28/12/2026. Base: aprovação da Fase 1 e decisões registradas pelo mantenedor
(`br.org.antennalab`, diretório `C:\Users\Daniel\Documents\AntennaLab`, repositório
`danielbernardini-pp5ft/antennalab`, Cloudflare Worker + GitHub App, chave de
assinatura própria fora do repositório).

## 1. O que foi entregue

### Arquitetura multi-módulo

`settings.gradle.kts` com `:core:domain`, `:core:protocol-sark100`, `:device:api`,
`:device:sark100`, `:device:simulator`, `:feature:diagnostics`, `:feature:updater` e `:app`.
Kotlin 1.9.24, AGP 8.5.2, Gradle 8.7, minSdk 26, targetSdk/compileSdk 34.

- `:core:domain` — modelos, `RfMath`, `Analyzer` (menor ROE, largura de banda,
  perda de retorno), `Formatting`.
- `:core:protocol-sark100` — comandos (`scan`, `imp`, `freq`, `on`, `off`, `raw`, `scanr`),
  parser do streaming `Start`/linhas `SWR,R,X,Z`/`End`, erros e prompt `>>`.
- `:device:api` e `:device:sark100` — transporte (USB real ou simulador) e driver único.
- `:device:simulator` — `SimulatedSark100Transport`, modelos de antena (carga 50 Ω,
  aberta, curto, dipolo), atraso por ponto e injeção de falhas (resposta de erro,
  comando desconhecido, falha no meio, linha malformada, desconexão, ausência de `End`,
  ausência de `Start`, pontos extras, zero pontos, sem resposta).
- `:feature:diagnostics` — categorias, relatório, filtro de privacidade, fingerprint,
  política de nova tentativa (backoff), formatação.
- `:feature:updater` — manifesto de atualização, validador, verificador e SHA-256.

### Aplicativo Android (`:app`)

- **Telas** (Views nativas, Material 3, sem XML de layout, construídas por `ScreenBuilder`):
  principal, conexão, varredura, resultados, marcadores, histórico, ferramentas,
  diagnóstico, atualização e configurações.
- **Acessibilidade**: títulos como cabeçalho, botões com texto visível, campos com
  rótulo associado (`labelFor`), estado em região "live" anunciada, alvos de toque com
  altura mínima de 48 dp, modo simulação anunciado por extenso.
- **Conexão**: USB serial via `usb-serial-for-android` 3.8.1 (FTDI, CH340, CP210x,
  PL2303, CDC-ACM) com permissão do Android por dispositivo, detecção de desconexão,
  e simulador pelo mesmo driver. Mensagem clara sobre PC Link manual no MINI60S.
- **Varredura**: faixa + passo, estimativa de pontos e tempo, progresso anunciado,
  interrupção, aviso de simulação, salvamento automático no histórico.
- **Resultados e marcadores**: análise (menor ROE, largura de banda, perda de retorno
  calculada), limite de ROE ajustável, marcador por frequência ou na ressonância,
  exportação CSV, TXT e JSON via seletor de arquivos do Android (FileProvider).
- **Histórico**: listar, abrir, editar observações, excluir com confirmação, exportar.
- **Ferramentas**: calculadoras de RF (comprimento de onda, dipolo de meia onda,
  vertical de quarto de onda, radiais), ROE a partir de R/X e conversão de unidades,
  sempre marcadas como `[calculado]`.
- **Diagnóstico**: tela com versão, Android, aparelho, instalação, estado, relatórios e
  eventos; envio automático opt-in (desligado por padrão), envio manual, remoção de enviados.
- **Atualizador**: verificação a cada 12 h via JobScheduler (`updateAutoCheck` ligado por
  padrão), verificação manual, download HTTPS, conferência de tamanho e SHA-256,
  instalação pelo instalador oficial do Android com permissão de "apps desconhecidos".
  `UPDATE_MANIFEST_URL` aponta para `releases/latest/download/update.json`.
- **Assinatura**: `app/build.gradle.kts` lê `keystore.properties` (ignorado pelo Git) ou
  variáveis `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
  Debug usa `br.org.antennalab.debug`; release usa `br.org.antennalab`.

### Diagnóstico remoto e GitHub

Aplicativo:
- `DiagnosticsManager`: eventos e trocas de protocolo em memória (buffers circulares),
  log JSONL, relatórios em `filesDir/diagnostics/reports` (até 60), estados
  PENDING/SENT/FAILED, número e endereço da issue, nenhum relatório pendente é descartado.
- `DiagnosticsUploader`: POST HTTPS, limite de 64 KB com redução automática do relatório,
  2xx = sucesso, 408/429/5xx = nova tentativa, outros 4xx = falha permanente.
- `DiagnosticsUploadJobService`: JobScheduler com rede, backoff exponencial e reenvio periódico.
- `PrivacyFilter`: remove tokens, Bearer, password/senha/token/secret/api_key, e-mails e
  caminhos pessoais antes de gravar ou enviar.
- Nenhum token do GitHub no APK. Endpoint por `BuildConfig.DIAGNOSTICS_ENDPOINT`
  (vazio no build atual → relatórios ficam pendentes e a tela informa "não configurado").

Infraestrutura (`infra/diagnostics-relay`, Node ESM, sem dependências externas):
- `POST /v1/reports` e `GET /health`.
- Validação estrita do esquema, categoria e IDs; limite de 128 KB; limites de passos,
  protocolo e pilha; segundo filtro de privacidade no servidor.
- Limite de taxa por instalação/IP (KV opcional; memória do isolate sem KV).
- JWT RS256 do GitHub App, token de instalação com cache, criação de issue com rótulo
  `diagnostics`, deduplicação por fingerprint (comenta em issue aberta), fallback quando
  o rótulo não existe.
- Wrangler config e README com o passo a passo de GitHub App e deploy.

### CI/CD (GitHub Actions)

- `ci.yml`: testes unitários de todos os módulos + APK debug; testes do Worker (Node 24).
- `instrumented.yml`: emulador API 31 (perfil Pixel 5) executando `SimulatorUiTest`
  (fluxo simulado de ponta a ponta pela interface) e `AccessibilityUiTest` (controles
  clicáveis com rótulo e altura mínima de 48 dp nas 10 telas).
- `release.yml`: disparado por tag `vX.Y.Z`. Executa `ci.yml` + `instrumented.yml` como
  portas obrigatórias; depois compila release assinado, verifica com `apksigner`, gera
  `antennalab-<versão>.apk`, `.sha256` e `update.json`, e publica a GitHub Release.
  Se qualquer teste falhar, a release não é publicada.
- `tools/release/generate-update-json.sh`: gera o manifesto com tamanho, SHA-256 e URL
  do APK.

### Documentação

`README.md`, `docs/INSTALACAO.md`, `docs/ATUALIZACOES.md`, `docs/DIAGNOSTICO.md`,
`docs/PRIVACIDADE.md`, `infra/diagnostics-relay/README.md` e este relatório.

## 2. Chave de assinatura

- Criada com `keytool` (JDK 17), RSA 4096, PKCS12, alias `antennalab`, validade 10.000 dias.
- Guardada fora do repositório: `C:\Users\Daniel\Documents\AntennaLab-secrets\antennalab-release.p12`,
  com credenciais em `CREDENCIAIS-KEYSTORE.txt` na mesma pasta.
- Certificado SHA-256: `9c1230c2b06cdf52a9e6710d49ff1311eeb370427a0dcc306713aaa3b9d116ee`.
- Procedimento de backup e de configuração dos segredos do GitHub descrito em `docs/ATUALIZACOES.md`.

## 3. Verificações executadas nesta máquina

| Verificação | Resultado |
| --- | --- |
| Testes unitários `:core:domain` | 16 testes, 0 falhas |
| Testes unitários `:core:protocol-sark100` | 10 testes, 0 falhas |
| Testes unitários `:device:simulator` (inclui driver) | 20 testes, 0 falhas |
| Testes unitários `:feature:diagnostics` | 8 testes, 0 falhas |
| Testes unitários `:feature:updater` | 9 testes, 0 falhas |
| Testes unitários `:app` (codec, exportação, parser, uploader HTTP local, SHA-256) | 13 testes, 0 falhas |
| Testes do Worker (`node --test`) | 20 testes, 0 falhas |
| Compilação dos testes instrumentados (`:app:compileDebugAndroidTestKotlin`) | compilou |
| APK debug (`:app:assembleDebug`) | gerado |
| APK release assinado (`:app:assembleRelease`) | gerado, 4.734.325 bytes, `apksigner verify` OK (v2, RSA 4096) |
| Geração de `update.json` por `tools/release/generate-update-json.sh` | JSON válido, SHA-256 conferido com `sha256sum` |
| GitHub Actions `CI` no push da `main` (commit `95af242`) | sucesso: testes unitários + APK debug + Worker; APK debug como artefato |
| GitHub Actions `Testes instrumentados (emulador)` no push da `main` (commit `95af242`) | sucesso no emulador API 31 (Pixel 5): `AccessibilityUiTest` (10 telas) e `SimulatorUiTest` (fluxo simulado completo, marcador e histórico) |
| GitHub Actions `Release assinada` na tag `v0.1.0` | sucesso: CI + instrumentados + APK assinado + `apksigner verify` + publicação da GitHub Release |
| Release `v0.1.0` publicada | assets `antennalab-0.1.0.apk` (4.734.441 bytes), `antennalab-0.1.0.apk.sha256` e `update.json`; SHA-256 `8dcf671869cd1784fb24d36d4982160e0390df1d56ce03f259778958a66ba3b8` igual ao manifesto; certificado do APK `9c1230c2...` igual à chave local |

Observação: a primeira execução dos testes instrumentados falhou por ambiguidade do
matcher do Espresso (status e prévia continham o mesmo texto). A espera de texto no
`SimulatorUiTest` foi trocada por UiAutomator e a execução seguinte passou.

## 4. O que NÃO foi verificado

- **MINI60S físico**: indisponível por decisão do projeto. Driver, protocolo e simulador
  foram testados; isso **não comprova** o funcionamento com o equipamento real.
- **Instalação e execução do APK no POCO F2 Pro**: não havia aparelho ADB conectado
  nesta máquina. O fluxo visual foi exercitado no emulador API 31 pela GitHub Actions;
  a instalação e a revisão no aparelho ainda devem ser feitas pelo mantenedor.
- **TalkBack real**: os testes instrumentados verificam rótulos e alvos de toque, não
  substituem a revisão manual com TalkBack ligado no aparelho.
- **Deploy real do Worker / GitHub App**: o código e os testes locais estão prontos, mas
  o deploy depende de conta Cloudflare, criação do GitHub App e configuração de segredos
  (passo a passo documentado). O endpoint de diagnóstico do release atual está vazio:
  os relatórios ficam pendentes no aparelho até configurar `DIAGNOSTICS_URL`.

## 5. Próximos passos

1. Configurar o GitHub App, o Worker e a variável `DIAGNOSTICS_URL` para ativar o
   recebimento de relatórios no GitHub Issues.
2. Instalar o APK release no POCO F2 Pro, percorrer as telas com TalkBack e registrar
   achados (usando o próprio diagnóstico manual).
3. Quando houver MINI60S físico, validar o PC Link, o chip serial e uma varredura real;
   relatórios de erro chegarão como issues para correção com testes.
4. Evoluir nas fases seguintes (mais ferramentas de RF, gráficos acessíveis, comparação de
   medições, suporte a outros equipamentos), mantendo o diagnóstico e o atualizador ativos.
