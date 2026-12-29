# Relatório da versão 0.3.0 — assistentes de conexão e de calibração

## 1. Resumo

A versão 0.3.0 acrescenta dois assistentes passo a passo ao AntennaLab:

- **Assistente de conexão:** guia o usuário para colocar o MINI60S em PC Link,
  conectar o cabo com adaptador OTG, escolher o dispositivo USB, permitir o
  acesso e confirmar a conexão. Em falhas, mostra a orientação prática e permite
  registrar o problema no diagnóstico.
- **Assistente de calibração:** explica que o app **não calibra** o MINI60S pelo
  protocolo PC Link (a calibração é feita no menu do próprio aparelho), orienta
  o procedimento manual com as cargas de referência (50 Ω, 150 Ω e 274 Ω; siga o
  LCD) e oferece uma conferência opcional com carga de 50 Ω (ROE ≤ 1.20 e
  resistência entre 45 e 55 Ω).

Nada foi validado com o MINI60S físico. Os testes usam emuladores Android e o
simulador interno.

## 2. O que foi implementado

- `ConnectionAssistant` (lógica dos 5 passos e dicas por categoria de falha) e
  `ConnectionAssistantActivity` (tela acessível). Passos: preparar o MINI60S em
  PC Link; conectar o cabo/OTG com verificação de USB Host; escolher o
  dispositivo USB e pedir permissão; conferir a conexão; conclusão com atalhos.
  Inclui o botão **Usar o simulador (sem hardware)**, a lista de dispositivos
  USB, orientação quando não há dispositivo, tratamento de permissão negada e
  de desconexão do cabo, e o botão **Registrar este problema no diagnóstico**
  (relatório manual `manual_report`, módulo `ui.connection_assistant`).
- `CalibrationAssistant` (lógica dos 7 passos e avaliação da carga de 50 Ω) e
  `CalibrationAssistantActivity` (tela acessível). Passos: quando calibrar;
  cargas de referência; entrar no menu CALIBRATION do MINI60S; seguir as cargas
  pedidas pelo LCD; sair e voltar ao PC Link; conferência opcional com carga de
  50 Ω usando `LabController.measureAt`; resumo final. O assistente não envia
  nenhum comando novo ao aparelho e deixa explícito que o app não calibra o
  MINI60S. O resultado da conferência pode ser registrado como relatório manual
  (`manual_report`, módulo `ui.calibration_assistant`).
- Botões na tela inicial: **Assistente de conexão** e **Assistente de calibração**.
  A tela Conexão ganhou o botão **Abrir assistente de conexão (passo a passo)**.
- Duas novas activities registradas no Manifest com `configChanges` (rotação não
  recria a tela).
- Versão padrão do app atualizada para 0.3.0 (código 3).
- Documentação: `docs/ASSISTENTES.md` (novo), atualizados `README.md`,
  `docs/GUIA-PROPRIETARIO-MINI60S.md` (nova seção 7 de calibração e problemas
  comuns), `docs/INSTALACAO.md`, `docs/ARQUITETURA.md`, `docs/COMPATIBILIDADE.md`.

## 3. Arquivos principais

- `app/src/main/java/br/org/antennalab/assistant/ConnectionAssistant.kt` (novo)
- `app/src/main/java/br/org/antennalab/assistant/CalibrationAssistant.kt` (novo)
- `app/src/main/java/br/org/antennalab/ui/ConnectionAssistantActivity.kt` (novo)
- `app/src/main/java/br/org/antennalab/ui/CalibrationAssistantActivity.kt` (novo)
- `app/src/main/java/br/org/antennalab/ui/MainActivity.kt`
- `app/src/main/java/br/org/antennalab/ui/ConnectionActivity.kt`
- `app/src/main/AndroidManifest.xml`
- `app/build.gradle.kts`
- `app/src/test/java/br/org/antennalab/AssistantUnitTest.kt` (novo)
- `app/src/androidTest/java/br/org/antennalab/AssistantUiTest.kt` (novo)
- `app/src/androidTest/java/br/org/antennalab/AccessibilityUiTest.kt`
- `docs/ASSISTENTES.md`, `docs/RELATORIO-0.3.md` (novos)
- `docs/GUIA-PROPRIETARIO-MINI60S.md`, `docs/INSTALACAO.md`,
  `docs/ARQUITETURA.md`, `docs/COMPATIBILIDADE.md`, `README.md`

## 4. Testes

Locais (máquina de desenvolvimento):
- `:app` (JVM): `AppUnitTest` 14 testes + `AssistantUnitTest` 5 testes, 0 falhas.
- `:app:assembleDebug`: sucesso.
- `:app:compileDebugAndroidTestKotlin`: sucesso.

GitHub Actions (`main`, commit `1bb1c56`):
- `CI`: sucesso (testes unitários, APK debug e Worker).
- `Testes instrumentados (emulador)`: sucesso nos 3 emuladores (API 31 celular,
  API 34 celular, API 34 tablet), 10 testes instrumentados cada, incluindo
  `AssistantUiTest` (3 testes), `AccessibilityUiTest` nas 12 telas e os testes
  existentes do simulador e de compatibilidade.
- Falhas encontradas e corrigidas no caminho:
  1. Na primeira execução, o teste do assistente de conexão procurava o texto
     "Conexão confirmada", mas a tela do passo 4 mostra "Confira a conexão". O
     teste foi corrigido.
  2. Na execução seguinte, o emulador API 34 celular perdeu o foco da janela no
     meio da classe `AssistantUiTest` (um diálogo do sistema cobriu o app) e os
     testes seguintes falharam. Correção: o workflow e o `TestSupport.kt` passaram
     a definir `hide_error_dialogs=1`, desligar animações, acordar/desbloquear a
     tela e fechar diálogos do sistema antes de cada teste. A execução seguinte
     passou nos 3 emuladores.

Os testes NÃO comprovam o funcionamento com o MINI60S físico nem com um
aparelho real. O assistente de calibração foi testado com o simulador; a
calibração real no menu do MINI60S e a conferência com carga de 50 Ω real
continuam pendentes.

## 5. Limitações e pendências

- O MINI60S físico não foi testado: o procedimento de calibração no menu do
  aparelho e a conferência com carga real de 50 Ω dependem do proprietário.
- O assistente de calibração não calibra o aparelho: o protocolo PC Link não tem
  esse comando. Ele orienta o procedimento manual e confere um ponto com 50 Ω.
- Cloudflare Worker e GitHub App continuam pendentes de implantação; a variable
  `DIAGNOSTICS_URL` segue vazia, então relatórios ficam pendentes no aparelho.
- Revisão manual com TalkBack ligado em aparelho real continua necessária.

## 6. Release

- Tag: `v0.3.0` (commit `eaa3c59`)
- URL: https://github.com/danielbernardini-pp5ft/antennalab/releases/tag/v0.3.0
- APK: https://github.com/danielbernardini-pp5ft/antennalab/releases/download/v0.3.0/antennalab-0.3.0.apk
  (4.763.405 bytes; SHA-256 `e7a1e09951d6d7e60a3a76b54c12196b234c47e514fdd052958cffc739e04749`)
- Manifesto: https://github.com/danielbernardini-pp5ft/antennalab/releases/latest/download/update.json
  (`versionCode` 3, `versionName` 0.3.0, mesmo SHA-256, tamanho e notas da tag)
- Verificações no APK baixado: `apksigner` confirma signatário único
  `CN=AntennaLab, OU=PP5FT, O=AntennaLab, C=BR`, certificado SHA-256
  `9c1230c2b06cdf52a9e6710d49ff1311eeb370427a0dcc306713aaa3b9d116ee` (o mesmo das
  versões 0.1.0 e 0.2.0); `sha256sum` e o asset `.sha256` batem com o `update.json`.
- Workflow `Release assinada` da tag `v0.3.0`: sucesso em CI, Worker, 3 emuladores
  (API 31 celular, API 34 celular, API 34 tablet) e publicação. O commit `eaa3c59`
  também passou em CI e nos 3 emuladores no `main`.
- Observação: a primeira tag `v0.3.0` apontou para um commit com `[skip ci]` na
  mensagem e o GitHub não iniciou o workflow; a tag foi recriada no commit
  `eaa3c59`, sem `[skip ci]`, e o release rodou normalmente.
