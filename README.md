# AntennaLab — RF & Antenna Analyzer

Aplicativo Android independente e acessível para análise de antenas e radiofrequência.
Primeiro equipamento suportado: **MINI60S HF Antenna Analyzer** (1–60 MHz, protocolo PC Link do SARK100).

Projeto independente do VNA Acessível. Nenhum arquivo dos projetos anteriores é reutilizado ou alterado.

## Estado

- **Fase 1** concluída: auditoria, pesquisa do MINI60S, protocolo e arquitetura — [`docs/RELATORIO-FASE-1.md`](docs/RELATORIO-FASE-1.md).
- **Fase 2** implementada: aplicativo multi-módulo, interface acessível, simulador, diagnóstico remoto
  (Cloudflare Worker + GitHub App → GitHub Issues), atualizador com SHA-256, assinatura própria
  e GitHub Actions — [`docs/RELATORIO-FASE-2.md`](docs/RELATORIO-FASE-2.md).

## Módulos

| Módulo | Conteúdo |
| --- | --- |
| `:core:domain` | modelos, cálculos de RF, análise de ressonância e formatação |
| `:core:protocol-sark100` | comandos e parser do protocolo PC Link (57600 8N1) |
| `:device:api` | interfaces de transporte e analisador |
| `:device:sark100` | driver do SARK100/MINI60S |
| `:device:simulator` | transporte simulado com modelo de antena e injeção de falhas |
| `:feature:diagnostics` | relatório, filtro de privacidade, fingerprint, novas tentativas |
| `:feature:updater` | manifesto, validação, SHA-256 |
| `:app` | telas, USB serial, JobScheduler, histórico, exportação, diagnóstico e atualização |
| `infra/diagnostics-relay` | Cloudflare Worker + testes Node que transformam relatórios em issues |
| `tools/release` | geração do manifesto `update.json` |

## Documentação

- [`docs/INSTALACAO.md`](docs/INSTALACAO.md) — instalar o APK, TalkBack, simulador e uso com o MINI60S.
- [`docs/ATUALIZACOES.md`](docs/ATUALIZACOES.md) — atualizador, chave de assinatura, backup e publicação de releases.
- [`docs/DIAGNOSTICO.md`](docs/DIAGNOSTICO.md) — diagnóstico remoto, privacidade e fluxo até o GitHub Issues.
- [`docs/PRIVACIDADE.md`](docs/PRIVACIDADE.md) — dados guardados, permissões e filtro de privacidade.
- [`infra/diagnostics-relay/README.md`](infra/diagnostics-relay/README.md) — configuração do Worker e do GitHub App.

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

## Limites desta fase

- O MINI60S físico não está disponível: driver e simulador foram testados de forma
  automatizada, mas **isso não comprova o funcionamento com o equipamento físico**.
- O protocolo não fornece sinal de reatância, S11 complexo, S21, calibração pelo app, bateria ou SD.
- O deploy real do Worker e a criação do GitHub App dependem das contas do mantenedor
  (passo a passo em `infra/diagnostics-relay/README.md`).
- A revisão manual com TalkBack ligado no aparelho ainda é recomendada.

## Versão e releases

Releases assinadas: aba **Releases** do repositório. O aplicativo se atualiza pelo
manifesto `update.json` publicado em cada release, conferindo tamanho e SHA-256.
