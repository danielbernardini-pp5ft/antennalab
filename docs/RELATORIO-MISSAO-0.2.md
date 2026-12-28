# Relatório final da missão — AntennaLab 0.2.0

Data: 28/12/2026. Escopo: concluir a infraestrutura de diagnóstico remoto, auditar
compatibilidade Android, reforçar testes e documentação, e publicar a versão
0.2.0. **Nenhum teste físico com o MINI60S foi realizado**; o objetivo foi deixar
o sistema pronto para receber testes reais de diferentes celulares e tablets.

## 1. O que foi implementado

### Diagnóstico remoto (app + Worker + GitHub)

App (`app`, `:feature:diagnostics`):
- Relatório técnico com: versão/código/data de compilação do app; fabricante,
  modelo, versão e API do Android; arquiteturas (ABIs); suporte a USB Host (OTG);
  VID/PID, fabricante e produto USB, interfaces e endpoints, estado da permissão,
  driver serial selecionado, baud 57600, formato 8N1 e timeouts; comandos e
  respostas do protocolo com duração; eventos recentes; descrição do erro e pilha.
- Categorias específicas: `crash`, `usb_connect`, `usb_permission`, `usb_open`,
  `device_not_recognized`, `serial_error`, `protocol_timeout`, `protocol_response`,
  `scan_error`, `calculation_error`, `update_error`, `export_error`,
  `diagnostics_upload`, `history_error`, `manual_report`.
- Classificação automática de falhas de conexão/varredura pela mensagem.
- Envio automático opt-in (desligado por padrão), fila local persistente com
  backoff (1 min até 12 h, até 12 tentativas), envio manual e envio individual.
- Tela Diagnóstico: prévia completa do relatório antes do envio (janela rolável
  e acessível com "Enviar agora"/"Fechar"), "Ver relatório", "Enviar relatório
  agora", "Apagar relatório", "Remover enviados" e "Apagar todos os relatórios
  locais" com confirmação.
- Filtro de privacidade no app e no Worker; nenhum token do GitHub no APK.
- Endpoint configurável sem alterar código: `-PantennalabDiagnosticsUrl`,
  variável `ANTENNALAB_DIAGNOSTICS_URL` ou variável de repositório `DIAGNOSTICS_URL`.

Worker (`infra/diagnostics-relay`):
- `GET /health` agora informa `configured` (sem expor segredos).
- Validação de esquema, tamanho (128 KB), categorias alinhadas ao app, limites de
  texto, filtro de privacidade adicional e limite de taxa (KV opcional).
- GitHub App (JWT RS256 → token de instalação com cache), criação de issue com
  rótulo `diagnostics`, deduplicação por fingerprint com comentário em issue
  aberta, fallback quando o rótulo não existe, `502` em falha do GitHub para o app
  tentar de novo, logs sem tokens nem conteúdo sensível.
- Testes Node ampliados para 22 casos.

### Compatibilidade Android
- Correção real encontrada pelos testes em API 34: adicionada a permissão
  `ACCESS_NETWORK_STATE`, exigida pelo JobScheduler com rede no targetSdk 34.
  Sem ela o app fechava na abertura no Android 14.
- Rotação de tela mantém campos e varredura em andamento (`configChanges`).
- Telas limitadas a 720 dp e centralizadas em tablets.
- Aviso claro quando o aparelho não informa USB Host (OTG).
- Reconexão automática do dispositivo USB já autorizado ao reconectar; lista
  atualizada em conexão/desconexão; eventos registrados no diagnóstico.
- Relatório guarda os dados do aparelho e do USB para identificar
  incompatibilidades por fabricante/modelo/Android/OTG/adaptador.
- Matriz de compatibilidade em [`COMPATIBILIDADE.md`](COMPATIBILIDADE.md).

### Atualizador
- Auditoria confirmou: manifesto remoto, comparação de `versionCode`, download
  HTTPS, verificação de tamanho e SHA-256, instalação pelo instalador oficial do
  Android via FileProvider.
- Novo: verificação de **pacote e assinatura** do APK baixado contra a versão
  instalada antes de abrir o instalador; bloqueio com mensagem clara e relatório
  `update_error` se a chave for diferente.
- Novo: aviso de atualização disponível na tela inicial.
- Falhas registradas e mensagens acessíveis; mesma chave de assinatura mantida.

### Testes
- Simulador/driver: 3 testes novos (falha ao abrir porta serial, timeout na
  identificação sem resposta, reconexão após fechar e abrir de novo).
- Diagnóstico: 3 testes novos (classificação de erros de conexão/varredura e prévia).
- App: novo teste de round-trip JSON dos dados Android/USB Host e mapeamento de
  HTTP 408/429 como nova tentativa.
- Instrumentados novos: rotação com campo preenchido; identificação do aparelho
  Android/ABI/USB Host no relatório; prévia e exclusão na tela Diagnóstico;
  verificação de assinatura do próprio APK; tela principal.
- A CI agora testa emuladores: API 31 celular, API 34 celular e API 34 tablet
  (perfil Pixel C), todos com os 7 testes instrumentados.

### Documentação
Criados: `docs/ARQUITETURA.md`, `docs/DEPLOY-WORKER.md`, `docs/GITHUB-APP.md`,
`docs/GUIA-PROPRIETARIO-MINI60S.md`, `docs/COMPATIBILIDADE.md`, este relatório.
Atualizados: `README.md`, `docs/DIAGNOSTICO.md`, `docs/INSTALACAO.md`,
`docs/ATUALIZACOES.md`, `docs/PRIVACIDADE.md`, `infra/diagnostics-relay/README.md`.

## 2. O que foi corrigido

1. **Crash no Android 14** (encontrado pelo emulador API 34): permissão
   `ACCESS_NETWORK_STATE` adicionada.
2. **Categorias divergentes entre app e Worker**: `history_error`, `serial_error`,
   `protocol_timeout`, `protocol_response` passam a ser aceitas; categoria antiga
   inexistente removida.
3. **Atualização sem verificar origem**: agora confere pacote e assinatura do APK.
4. **Relatórios sem prévia ou exclusão individual**: adicionadas prévia, envio
   individual e exclusão por relatório; exclusão total com confirmação.
5. **Endereço do serviço só por propriedade Gradle**: agora aceita variável de
   ambiente (e `DIAGNOSTICS_URL` no CI).
6. **Rotação e tablets**: rotação mantém estado; largura limitada em telas grandes.
7. **Reconexão USB**: dispositivo autorizado reconecta sozinho; eventos e lista
   atualizados em conexão/desconexão.
8. **`/health` sem diagnóstico de configuração**: agora informa `configured`.

## 3. Arquivos criados e modificados

Criados:
- `app/src/main/java/br/org/antennalab/transport/UsbDiagnostics.kt`
- `app/src/androidTest/java/br/org/antennalab/CompatibilityUiTest.kt`
- `docs/ARQUITETURA.md`, `docs/DEPLOY-WORKER.md`, `docs/GITHUB-APP.md`,
  `docs/GUIA-PROPRIETARIO-MINI60S.md`, `docs/COMPATIBILIDADE.md`,
  `docs/RELATORIO-MISSAO-0.2.md`

Modificados:
- `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- `app/src/main/java/br/org/antennalab/LabController.kt`
- `app/src/main/java/br/org/antennalab/diagnostics/DiagnosticsManager.kt`
- `app/src/main/java/br/org/antennalab/transport/UsbSerialTransport.kt`
- `app/src/main/java/br/org/antennalab/ui/ConnectionActivity.kt`
- `app/src/main/java/br/org/antennalab/ui/DiagnosticsActivity.kt`
- `app/src/main/java/br/org/antennalab/ui/MainActivity.kt`
- `app/src/main/java/br/org/antennalab/ui/UiKit.kt`
- `app/src/main/java/br/org/antennalab/ui/UpdateActivity.kt`
- `app/src/main/java/br/org/antennalab/updater/UpdateManager.kt`
- `app/src/test/java/br/org/antennalab/AppUnitTest.kt`
- `device/simulator/src/test/kotlin/br/org/antennalab/device/simulator/DriverAndSimulatorTest.kt`
- `feature/diagnostics/src/main/kotlin/br/org/antennalab/diagnostics/DiagnosticsCore.kt`
- `feature/diagnostics/src/test/kotlin/br/org/antennalab/diagnostics/DiagnosticsTest.kt`
- `infra/diagnostics-relay/README.md`, `src/validation.js`, `src/worker.js`,
  `test-support/helpers.js`, `test/validation.test.js`, `test/worker.test.js`
- `.github/workflows/instrumented.yml`, `.github/workflows/release.yml`
- `app/src/androidTest/java/br/org/antennalab/TestSupport.kt` (novo)
- `README.md`, `docs/ATUALIZACOES.md`, `docs/DIAGNOSTICO.md`, `docs/INSTALACAO.md`,
  `docs/PRIVACIDADE.md`

## 4. Testes executados e resultados

Locais (máquina de desenvolvimento):
- `:core:domain`: 16 testes, 0 falhas
- `:core:protocol-sark100`: 10 testes, 0 falhas
- `:device:simulator` (com driver): 23 testes, 0 falhas
- `:feature:diagnostics`: 11 testes, 0 falhas
- `:feature:updater`: 9 testes, 0 falhas
- `:app` (unitários): 14 testes, 0 falhas
- Worker (`node --test`): 22 testes, 0 falhas
- `:app:assembleDebug` e `:app:assembleRelease` assinado: sucesso
- `:app:compileDebugAndroidTestKotlin`: sucesso

GitHub Actions (`main`, commit `f8e0e00`):
- `CI`: sucesso (testes unitários + APK debug + Worker).
- `Testes instrumentados (emulador)`: sucesso nos 3 emuladores (API 31 celular,
  API 34 celular, API 34 tablet), 7 testes instrumentados cada.
- Na primeira execução em API 34, os dois emuladores falharam com o crash de
  `ACCESS_NETWORK_STATE`; a correção foi aplicada e a execução seguinte passou.
- Em uma execução de docs em `main`, os emuladores API 34 falharam de forma
  intermitente com `RootViewWithoutFocusException` (a tela do emulador perdeu o
  foco para um diálogo/bloqueio do sistema). Correção: o workflow acorda a tela,
  remove o bloqueio e fixa a rotação antes dos testes, e cada teste (@Before)
  chama `prepareDeviceForUiTests()` (`TestSupport.kt`) para acordar a tela,
  remover o keyguard e fechar diálogos do sistema.
- Workflow `Release assinada` (tag `v0.2.0`): sucesso em CI, Worker, 3 emuladores
  e publicação; o mesmo commit também passou nos emuladores no `main` na
  execução seguinte (`7730dd5`).

## 5. Situação do Cloudflare Worker

- Código, testes e documentação prontos (`infra/diagnostics-relay`,
  `docs/DEPLOY-WORKER.md`).
- **Não implantado**: não há credenciais da conta Cloudflare nesta máquina nem
  acesso à conta. A implantação exige: `npx wrangler login`, preencher
  `wrangler.toml`, `npx wrangler secret put GITHUB_APP_PRIVATE_KEY`,
  `npx wrangler deploy`.

## 6. Situação do GitHub App

- **Não criado**: exige a interface web do GitHub e a chave privada. Passo a passo
  exato em `docs/GITHUB-APP.md`. Sem ele o Worker não consegue abrir issues.

## 7. Situação do recebimento de Issues

- Fluxo completo testado localmente com GitHub simulado (criação de issue,
  deduplicação com comentário, limites, erros, JWT RS256). Teste `curl` documentado
  em `docs/DEPLOY-WORKER.md`.
- Recebimento real no GitHub depende dos itens 5 e 6. A variável `DIAGNOSTICS_URL`
  ainda não está definida no repositório; portanto o APK 0.2.0 sai com endpoint
  vazio e os relatórios ficam guardados como pendentes no aparelho até nova
  publicação com a URL configurada.

## 8. Situação do atualizador

- Auditoria concluída; verificação de tamanho, SHA-256, pacote e assinatura
  implementada; mesmo keystore mantido (`9c1230c2...`).
- Publicação da 0.2.0 feita pelo workflow `Release assinada` (testes obrigatórios
  antes de publicar). `update.json` aponta para o APK 0.2.0 da release.
- A atualização real instalada sobre a 0.1.0 não foi exercitada em aparelho
  físico; o mecanismo é o instalador oficial do Android com preservação de dados.

## 9. Release

- Tag: `v0.2.0`
- URL: https://github.com/danielbernardini-pp5ft/antennalab/releases/tag/v0.2.0
- APK: https://github.com/danielbernardini-pp5ft/antennalab/releases/download/v0.2.0/antennalab-0.2.0.apk
  (4.745.441 bytes; SHA-256 `20aa97e5e536042bc55f10561c785bac63d504dea3c3635ed10d5a0461d6bea4`)
- Manifesto: https://github.com/danielbernardini-pp5ft/antennalab/releases/latest/download/update.json
  (`versionCode` 2, `versionName` 0.2.0, mesmo SHA-256 e tamanho)
- Verificações no APK baixado: `apksigner` confirma signatário único
  `CN=AntennaLab, OU=PP5FT, O=AntennaLab, C=BR`, certificado SHA-256
  `9c1230c2b06cdf52a9e6710d49ff1311eeb370427a0dcc306713aaa3b9d116ee` (o mesmo da 0.1.0);
  `sha256sum` e arquivo `.sha256` batem com o `update.json`.
- Notas da release: texto da tag anotada `v0.2.0` (corrigido também o workflow
  `release.yml` para rebuscar a tag anotada, pois o checkout do Actions a recria
  apontando para o commit).

## 10. Pendências que dependem do proprietário / intervenção humana

1. **Criar o GitHub App** e instalar no repositório (`docs/GITHUB-APP.md`).
2. **Implantar o Cloudflare Worker** com a chave privada do App (`docs/DEPLOY-WORKER.md`).
3. **Definir `DIAGNOSTICS_URL`** no repositório e publicar uma nova release (ex.: `v0.2.1`)
   para o app enviar relatórios ao Worker.
4. **Testar no(s) celular(es)/tablet(s) reais** do proprietário do MINI60S, seguindo
   `docs/GUIA-PROPRIETARIO-MINI60S.md`, enviando relatórios de cada falha/sucesso.
5. **Validar com o MINI60S físico**: PC Link, chip/adaptador serial detectado,
   permissão USB, varredura real e reconexão. Nada disso foi validado fisicamente.
6. **Revisão manual com TalkBack** ligado em um aparelho real.
7. **Teste real de atualização** de 0.1.0 para 0.2.x no aparelho.
