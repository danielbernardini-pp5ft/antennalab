# Diagnóstico remoto do AntennaLab

## Objetivo

Permitir manutenção e evolução remotas: o aplicativo registra o que aconteceu
(versão, aparelho, Android, USB, protocolo PC Link, eventos e pilhas de erro),
filtra dados pessoais, guarda o relatório no aparelho e o envia por HTTPS para
um Cloudflare Worker. O Worker cria ou comenta uma issue no GitHub, onde o
erro é analisado e corrigido com testes.

## Fluxo

```
App Android
  ├─ Diagnóstico local (eventos + trocas de protocolo, em memória e em JSONL)
  ├─ Relatório (DiagnosticsManager) ──► filesDir/diagnostics/reports/<id>.json
  │      estado: PENDING → SENT (com nº da issue) | FAILED (erro permanente)
  ├─ Filtro de privacidade (app) ──► remove tokens, e-mails, senhas, caminhos pessoais
  ├─ Envio HTTPS (DiagnosticsUploader) ──► POST <DIAGNOSTICS_ENDPOINT>
  │      falha de rede/5xx/429 → PENDING com nova tentativa (backoff)
  ▼
Cloudflare Worker (infra/diagnostics-relay)
  ├─ valida esquema, categoria, tamanho e IDs
  ├─ segundo filtro de privacidade + limites de texto
  ├─ limite de taxa por instalação (ou IP)
  ├─ JWT do GitHub App → token de instalação
  ├─ procura issue aberta com o mesmo fingerprint
  │     ├─ existe → adiciona comentário "Relatório repetido"
  │     └─ não existe → cria issue com rótulo diagnostics
  ▼
GitHub Issues (danielbernardini-pp5ft/antennalab) → análise pelo mantenedor/BlindPilot
```

## O que o relatório contém

- Identificador único do relatório e fingerprint (SHA-256 de categoria + módulo + descrição + pilha).
- Categoria, módulo, descrição, se a execução foi **simulação** ou equipamento físico.
  Categorias: `crash`, `usb_connect`, `usb_permission`, `usb_open`, `bluetooth_connect`, `bluetooth_permission`, `device_not_recognized`,
  `serial_error`, `protocol_timeout`, `protocol_response`, `scan_error`, `calculation_error`,
  `update_error`, `export_error`, `diagnostics_upload`, `history_error`, `manual_report`.
- Versão do AntennaLab, código de versão e data de compilação.
- Fabricante e modelo do celular/tablet, versão do Android, API, arquiteturas (ABIs)
  e suporte a USB Host (OTG) informado pelo aparelho.
- Dados USB: VID, PID, fabricante e produto USB, interfaces e endpoints detectados,
  estado da permissão, driver serial selecionado, baud 57600, formato 8N1 e timeouts.
- Últimas trocas de protocolo (comando, resposta, duração) e eventos recentes.
- Pilha de erro, quando existir.
- Identificador aleatório da instalação (gerado no primeiro uso; não é dado pessoal).

O relatório destina-se a identificar incompatibilidades por fabricante, modelo,
versão Android, USB OTG e adaptador. O número de série do aparelho não é coletado.

## O que nunca é registrado ou enviado

- Conteúdo de campos de texto do usuário (observações de medições, nomes de arquivos).
- Arquivos de medição, listas de contatos, localização, IMEI, número de telefone.
- Tokens, senhas, e-mails e caminhos pessoais: removidos no app e novamente no Worker.
- O APK **não contém** token do GitHub.

## Modos de envio

- **Automático (sempre ligado a partir da 0.3.2)**: o app agenda o JobScheduler
  (a cada 6 horas) e ao criar um relatório; os pendentes são enviados sozinhos
  quando há rede, com backoff. Antes da 0.3.2 era opt-in, desligado por padrão.
- **Manual com prévia**: "Gerar relatório manual (ver antes de enviar)" cria o relatório,
  mostra o conteúdo completo em uma janela acessível (com "Enviar agora" e "Fechar").
- **Por relatório**: na lista, "Ver relatório de ..." mostra o conteúdo completo;
  "Enviar relatório de ... agora" envia só aquele; "Apagar relatório de ..." apaga.
- Relatórios nunca são descartados por falha de envio; "Remover relatórios já enviados"
  e "Apagar todos os relatórios locais" (com confirmação) limpam manualmente.
- Estado de cada relatório: Aguardando envio (com tentativas), Enviado (com número da
  issue) ou Falha no envio (com o motivo).

## Configuração do endpoint

**Estado atual (29/12/2026):** o Worker está publicado em
`https://antennalab-diagnostics.antennalab.workers.dev/v1/reports`, com limite de
taxa em KV, e o GitHub App `antennalab-diagnostics` está instalado no repositório.
A variable `DIAGNOSTICS_URL` do repositório aponta para esse endereço; a partir da
versão 0.3.1, o APK oficial já é compilado com o endpoint configurado. Os passos
abaixo servem para reinstalar ou montar outro ambiente.

1. Faça o deploy do Worker seguindo [`DEPLOY-WORKER.md`](DEPLOY-WORKER.md) e crie o
   GitHub App seguindo [`GITHUB-APP.md`](GITHUB-APP.md).
2. Informe o endereço completo (termina em `/v1/reports`) de uma destas formas:
   - Local: `./gradlew :app:assembleDebug -PantennalabDiagnosticsUrl=https://.../v1/reports`
     ou variável de ambiente `ANTENNALAB_DIAGNOSTICS_URL`.
   - GitHub Actions: variável de repositório `DIAGNOSTICS_URL`
     (`gh variable set DIAGNOSTICS_URL --body "https://.../v1/reports"`).
3. Sem endpoint configurado, o app mostra "não configurado neste build" e mantém
   os relatórios pendentes no aparelho.

Detalhes do Worker e do GitHub App: [`infra/diagnostics-relay/README.md`](../infra/diagnostics-relay/README.md).

## Onde analisar

As issues ficam em `https://github.com/danielbernardini-pp5ft/antennalab/issues`,
com o rótulo `diagnostics`. Cada issue traz o marcador de fingerprint no início do
corpo; issues fechadas não recebem novos comentários (uma reincidência abre nova issue).

## Diagnóstico local no aparelho

Tela Diagnóstico: versão, data de compilação, fabricante/modelo, Android (versão e API),
arquiteturas, suporte a USB Host, datas de primeira abertura e última abertura,
identificador da instalação, estado da conexão, estado do serviço, lista de relatórios
com estado, prévia, envio individual e exclusão, e eventos recentes.

## Baixar os relatórios automaticamente

A ferramenta `tools/diagnostics/fetch-reports.mjs` baixa as issues com o rótulo
`diagnostics` (abertas e fechadas) para arquivos JSON e Markdown, de forma
incremental e sem alterar nada no GitHub:

```bash
node tools/diagnostics/fetch-reports.mjs
node tools/diagnostics/fetch-reports.mjs --watch --interval 300
```

Detalhes, opções e agendamento em [`RELATORIOS-AUTOMATICOS.md`](RELATORIOS-AUTOMATICOS.md).
