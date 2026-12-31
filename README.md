# AntennaLab — RF & Antenna Analyzer

Aplicativo Android independente e acessível para análise de antenas e radiofrequência.
Primeiro equipamento suportado: **MINI60S HF Antenna Analyzer** (1–60 MHz, protocolo PC Link do SARK100).

Projeto independente do VNA Acessível. Nenhum arquivo dos projetos anteriores é reutilizado ou alterado.

## Estado

- **Versão atual:** `0.3.9` — release em https://github.com/danielbernardini-pp5ft/antennalab/releases
- **Fase 1** concluída: [`docs/RELATORIO-FASE-1.md`](docs/RELATORIO-FASE-1.md)
- **Fase 2** concluída: [`docs/RELATORIO-FASE-2.md`](docs/RELATORIO-FASE-2.md)
- **Missão 0.2** (diagnóstico remoto completo, compatibilidade e guia do proprietário):
  [`docs/RELATORIO-MISSAO-0.2.md`](docs/RELATORIO-MISSAO-0.2.md)
- **Versão 0.3.0** (assistentes de conexão e de calibração):
  [`docs/RELATORIO-0.3.md`](docs/RELATORIO-0.3.md)
- **Versão 0.3.1** (diagnóstico remoto ativo: Worker no Cloudflare e GitHub App implantados):
  [`docs/RELATORIO-0.3.1.md`](docs/RELATORIO-0.3.1.md)
- **Versão 0.3.2** (envio automático de diagnósticos sempre ligado e ferramenta para baixar relatórios):
  [`docs/RELATORIO-0.3.2.md`](docs/RELATORIO-0.3.2.md)
- **Versão 0.3.3** (corrige envio duplicado no envio automático; validada no POCO F2 Pro com o simulador):
  [`docs/RELATORIO-0.3.3.md`](docs/RELATORIO-0.3.3.md)
- **Versão 0.3.4** (teste de conexão Bluetooth com o analisador; Bluetooth integrado do MINI60S):
  [`docs/RELATORIO-0.3.4.md`](docs/RELATORIO-0.3.4.md)
- **Versão 0.3.5** (permissão Bluetooth em Android 12+ e categorias Bluetooth no Worker):
  [`docs/RELATORIO-0.3.5.md`](docs/RELATORIO-0.3.5.md)
- **Versão 0.3.6** (correções dos relatórios de erro e conexão Bluetooth na tela Conexão):
  [`docs/RELATORIO-0.3.6.md`](docs/RELATORIO-0.3.6.md)
- **Versão 0.3.7** (fallback de conexão Bluetooth SPP e tempo limite de 15 s; incorporada na 0.3.8):
  [`docs/RELATORIO-0.3.7.md`](docs/RELATORIO-0.3.7.md)
- **Versão 0.3.8** (correção do ruído "+CONNECTED" do Bluetooth na identificação):
  [`docs/RELATORIO-0.3.8.md`](docs/RELATORIO-0.3.8.md)
- **Versão 0.3.9** (conceito corrigido: o MINI60S tem Bluetooth integrado ao aparelho; textos e documentos ajustados):
  [`docs/RELATORIO-0.3.9.md`](docs/RELATORIO-0.3.9.md)

O MINI60S físico não está disponível no desenvolvimento. Driver, protocolo e
simulador são testados de forma automatizada; **isso não comprova o
funcionamento com o equipamento físico**. Os testes reais são feitos pelo
proprietário do analisador, em celulares e tablets Android próprios.

## Guias principais

- [`docs/GUIA-PROPRIETARIO-MINI60S.md`](docs/GUIA-PROPRIETARIO-MINI60S.md) — passo a passo para instalar, conectar, diagnosticar, calibrar, varrer e enviar relatórios.
- [`docs/BLUETOOTH.md`](docs/BLUETOOTH.md) — teste de conexão Bluetooth com o analisador (Bluetooth integrado do MINI60S), requisitos, resultados e limites.
- [`docs/ASSISTENTES.md`](docs/ASSISTENTES.md) — assistentes de conexão (5 passos) e de calibração (7 passos), limites e testes.
- [`docs/INSTALACAO.md`](docs/INSTALACAO.md) — instalação, TalkBack, simulador e uso com o MINI60S.
- [`docs/COMPATIBILIDADE.md`](docs/COMPATIBILIDADE.md) — matriz do que foi testado e do que está pendente.
- [`docs/ARQUITETURA.md`](docs/ARQUITETURA.md) — arquitetura e fluxos.
- [`docs/DIAGNOSTICO.md`](docs/DIAGNOSTICO.md) — diagnóstico remoto, campos, privacidade e fluxo até o GitHub Issues.
- [`docs/RELATORIOS-AUTOMATICOS.md`](docs/RELATORIOS-AUTOMATICOS.md) — ferramenta para baixar automaticamente os relatórios de diagnóstico do GitHub.
- [`docs/DEPLOY-WORKER.md`](docs/DEPLOY-WORKER.md) — implantação do Cloudflare Worker.
- [`docs/GITHUB-APP.md`](docs/GITHUB-APP.md) — criação e configuração do GitHub App.
- [`docs/ATUALIZACOES.md`](docs/ATUALIZACOES.md) — atualizador, chave de assinatura, backup e publicação de releases.
- [`docs/PRIVACIDADE.md`](docs/PRIVACIDADE.md) — dados guardados, permissões e filtro de privacidade.

## Módulos

| Módulo | Conteúdo |
| --- | --- |
| `:core:domain` | modelos, cálculos de RF, análise de ressonância e formatação |
| `:core:protocol-sark100` | comandos e parser do protocolo PC Link (57600 8N1) |
| `:device:api` | interfaces de transporte e analisador |
| `:device:sark100` | driver do SARK100/MINI60S |
| `:device:simulator` | transporte simulado com modelo de antena e injeção de falhas |
| `:feature:diagnostics` | relatório, filtro de privacidade, fingerprint, novas tentativas, prévia |
| `:feature:updater` | manifesto, validação, SHA-256 |
| `:app` | telas, assistentes de conexão e calibração, USB serial e Bluetooth SPP, JobScheduler, histórico, exportação, diagnóstico e atualização |
| `infra/diagnostics-relay` | Cloudflare Worker + testes Node que transformam relatórios em issues |
| `tools/release` | geração do manifesto `update.json` |

## Compilar e testar localmente

Requisitos: JDK 17, Android SDK (platform 34, build-tools 34.0.0), Node.js 24 para o Worker.

```bash
# Testes unitários de todos os módulos + APK debug
./gradlew testDebugUnitTest test :app:assembleDebug --no-daemon

# APK release assinado (precisa de keystore.properties local, fora do Git)
./gradlew :app:assembleRelease --no-daemon

# Testes do Cloudflare Worker
cd infra/diagnostics-relay && node --test
```

## Configuração sem alterar o código

- `-PantennalabDiagnosticsUrl=...` ou `ANTENNALAB_DIAGNOSTICS_URL` → endereço do Worker (`https://.../v1/reports`).
- `-PantennalabUpdateUrl=...` ou `ANTENNALAB_UPDATE_URL` → manifesto de atualização.
- No GitHub Actions, a release usa a variável de repositório `DIAGNOSTICS_URL`, já definida com o endpoint de produção.

## Limites conhecidos

- O MINI60S físico não foi testado; driver e simulador não comprovam o hardware.
- A conexão Bluetooth usa o Bluetooth integrado do MINI60S (perfil SPP), pareado no Android (se pedir PIN, consulte o manual do aparelho); o modo PC Link continua manual. O transporte SPP foi testado com socket falso (JVM) e a tela no emulador, mas não com o MINI60S físico. Veja `docs/BLUETOOTH.md`.
- O protocolo não fornece sinal de reatância, S11 complexo, S21, bateria ou SD, e não tem comando de calibração: o assistente de calibração orienta o menu do próprio MINI60S e confere o resultado; o app não calibra o aparelho.
- O Worker de diagnóstico e o GitHub App estão implantados; o endpoint de produção está ativo nas builds oficiais a partir da 0.3.1. Alterações no Worker ainda exigem deploy manual pelas contas do mantenedor (`docs/DEPLOY-WORKER.md` e `docs/GITHUB-APP.md`).
- A revisão manual com TalkBack em aparelho real ainda é recomendada.

## Releases

Releases assinadas: aba **Releases** do repositório. O aplicativo se atualiza pelo
manifesto `update.json` publicado em cada release, conferindo tamanho, SHA-256 e
assinatura antes de abrir o instalador oficial do Android.
