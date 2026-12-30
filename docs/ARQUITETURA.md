# Arquitetura do AntennaLab

## Visão geral

```
app Android (br.org.antennalab)
 ├─ UI acessível (Views nativas, Material 3, sem XML de layout)
 ├─ :feature:updater   ── manifesto update.json → SHA-256 → instalador Android
 ├─ :feature:diagnostics ── relatório + filtro de privacidade + fila local
 │      └─ HTTPS POST ──► Cloudflare Worker ── GitHub App ──► GitHub Issues
 ├─ :device:sark100 ── driver do protocolo PC Link (um só para USB, Bluetooth SPP e simulador)
 ├─ :device:simulator ── transporte simulado (AntennaModel + ScanFaults)
 ├─ :device:api ── Transport/Analyzer
 ├─ :core:protocol-sark100 ── comandos e parser do streaming
 └─ :core:domain ── modelos, RfMath, Analyzer, Formatting
```

## Módulos

| Módulo | Responsabilidade | Testes |
| --- | --- | --- |
| `:core:domain` | modelos, cálculos de RF, análise de ressonância/largura de banda, formatação | JVM |
| `:core:protocol-sark100` | comandos `scan/imp/freq/on/off/raw/scanr`, parser `Start/linhas/End` | JVM |
| `:device:api` | interfaces `Transport`, `Analyzer`, exceções, `SweepResult` | compilação |
| `:device:sark100` | driver do MINI60S/SARK100 (identificação por banner + `imp`, varredura, timeout, cancelamento) | via simulador |
| `:device:simulator` | transporte simulado com falhas injetáveis e modelo de antena | JVM |
| `:feature:diagnostics` | categorias, relatório, `PrivacyFilter`, `Fingerprint`, `RetryPolicy`, `ReportFormat` | JVM |
| `:feature:updater` | `UpdateManifest`, `UpdateChecker`, `Sha256`, `ManifestValidator` | JVM |
| `:app` | telas, assistentes de conexão/calibração, USB serial, JobScheduler, histórico, exportação, diagnóstico, atualização | JVM + instrumentados |
| `infra/diagnostics-relay` | Worker Cloudflare + testes | Node |

## Fluxo de uma varredura

1. `ConnectionActivity` pede permissão USB ao Android e abre a porta serial
   (57600 8N1) via `UsbSerialTransport`, ou conecta ao simulador. Para o módulo
   Bluetooth opcional, `BluetoothTestActivity` pede `BLUETOOTH_CONNECT` (Android 12+)
   e abre o socket SPP via `BluetoothSppTransport`/`AndroidBluetooth`.
2. `LabController` executa `Sark100Analyzer.identify()` (lê banner, envia `imp`).
3. `SweepActivity` valida faixa/passo, calcula pontos e chama `scan`.
4. Cada linha `SWR,R,X,Z` vira `SweepPoint` (frequência calculada por
   `início + índice × passo`; `X` é módulo, sem sinal).
5. `ResultsActivity`/`HistoryActivity` analisam, marcam e exportam (CSV, TXT, JSON).

## Fluxo dos assistentes

- **Assistente de conexão** (`ConnectionAssistantActivity` + `ConnectionAssistant`):
  5 passos (PC Link → cabo OTG → seleção/permissão USB → confirmação → conclusão).
  Reutiliza o mesmo `LabController`/`UsbSerialTransport` da tela Conexão e oferece
  no passo 2 o botão para o teste de conexão Bluetooth (`BluetoothTestActivity`); o
  aparelho não é colocado em PC Link pelo app. Em falha, mostra a dica da
  categoria (`DiagnosticsCategory.classifyConnectError`) e pode criar um relatório
  manual `manual_report` pelo módulo `ui.connection_assistant`.
- **Assistente de calibração** (`CalibrationAssistantActivity` +
  `CalibrationAssistant`): 7 passos. O protocolo PC Link não tem comando de
  calibração; o assistente orienta o menu do próprio MINI60S (cargas 50 Ω, 150 Ω,
  274 Ω; siga o LCD) e faz uma conferência opcional com carga de 50 Ω via
  `LabController.measureAt`, avaliando ROE ≤ 1.20 e R entre 45 e 55 Ω. Nenhum
  comando novo é enviado ao aparelho. O resultado pode virar relatório manual
  `manual_report` pelo módulo `ui.calibration_assistant`.

## Fluxo de diagnóstico

1. Eventos e trocas de protocolo ficam em memória (buffers circulares) e em
   JSONL local.
2. Falhas criam relatório em `filesDir/diagnostics/reports/<id>.json` com estado
   `PENDING`, tentativas, erro e, após envio, número/URL da issue.
3. `DiagnosticsUploader` envia por HTTPS (limite 64 KB, redução automática).
   2xx = sucesso; 408/429/5xx/rede = nova tentativa com backoff; outro 4xx = falha.
4. `DiagnosticsUploadJobService` (JobScheduler, a cada 6 h) reenvia quando há
   rede e ao criar um relatório. A partir da 0.3.2 o envio automático fica
   sempre ligado (antes era opt-in, desligado por padrão).
5. O Worker valida, limpa, limita taxa e cria/comenta issue. Duplicatas são
   detectadas pelo marcador `<!-- antennalab-fingerprint: ... -->`.

## Fluxo de atualização

1. `UpdateJobService` (a cada 12 h, ligado por padrão) e o botão da tela
   Atualização consultam `UPDATE_MANIFEST_URL` (`update.json` da última release).
2. `UpdateChecker` exige HTTPS, valida campos e compara `versionCode`.
3. `UpdateManager` baixa para `filesDir/updates`, confere tamanho e SHA-256,
   confere pacote e assinatura com a versão instalada, e abre o instalador
   oficial do Android via FileProvider. A instalação preserva os dados do app.

## Decisões de projeto

- Kotlin, Views nativas, Material 3; minSdk 26, targetSdk 34; AGP 8.5.2,
  Kotlin 1.9.24, Gradle 8.7.
- USB serial com `usb-serial-for-android` 3.8.1 (FTDI, CH340, CP210x, PL2303,
  CDC-ACM).
- Bluetooth clássico SPP (RFCOMM, `00001101-0000-1000-8000-00805F9B34FB`) para o
  módulo Bluetooth opcional do MINI60S; `BLUETOOTH_CONNECT` no Android 12+ e
  `BLUETOOTH`/`BLUETOOTH_ADMIN` até Android 11; sem BLE; sem pareamento pelo app.
- JobScheduler para atualização e diagnóstico (sem WorkManager).
- Sem token do GitHub no APK; GitHub App + Worker como intermediários.
- Chave de assinatura fora do repositório; segredos do CI via GitHub Secrets.
- Compatibilidade: `configChanges` evita recriação na rotação; telas com largura
  máxima de 720 dp centralizada em tablets; campos com rótulo e alvos de 48 dp.
