# Baixar automaticamente os relatórios de diagnóstico

Os relatórios enviados pelo AntennaLab viram issues no GitHub com o rótulo
`diagnostics` em `danielbernardini-pp5ft/antennalab`. A ferramenta
`tools/diagnostics/fetch-reports.mjs` baixa essas issues para arquivos locais,
de forma incremental e somente leitura (não altera nada no GitHub).

## Requisitos

- Node.js 18 ou mais novo (recomendado 24).
- Acesso de leitura às issues do repositório:
  - com o GitHub CLI autenticado (`gh auth login`), o script usa `gh auth token`; ou
  - defina a variável `GITHUB_TOKEN` ou `GH_TOKEN` com permissão de leitura em Issues.

## Uso rápido

Na raiz do projeto:

```bash
# Uma vez: baixa o que mudou para relatorios-diagnostico/
node tools/diagnostics/fetch-reports.mjs

# Automático: baixa a cada 5 minutos, até você parar com Ctrl+C
node tools/diagnostics/fetch-reports.mjs --watch --interval 300

# Grava em outra pasta
node tools/diagnostics/fetch-reports.mjs --out C:/AntennaLab-relatorios
```

## Opções

| Opção | Padrão | O que faz |
| --- | --- | --- |
| `--out <pasta>` | `relatorios-diagnostico` | Pasta de destino dos arquivos |
| `--repo <owner/name>` | `danielbernardini-pp5ft/antennalab` | Repositório das issues |
| `--label <rótulo>` | `diagnostics` | Rótulo que marca os relatórios |
| `--state <estado>` | `all` | `all`, `open` ou `closed` |
| `--watch` | desligado | Fica rodando e baixa periodicamente |
| `--interval <segundos>` | `300` | Intervalo do `--watch` (mínimo 5) |
| `-h`, `--help` | — | Mostra a ajuda |

## O que é salvo

- `issue-0007.json`: número, título, estado, rótulos, datas, URL, corpo (o
  relatório) e todos os comentários da issue.
- `issue-0007.md`: a mesma issue em Markdown legível, com o relatório e os
  comentários.
- `index.json`: índice com a data da última atualização; é usado para baixar
  somente as issues novas ou que mudaram (`updated_at`).

O diretório padrão `relatorios-diagnostico/` está no `.gitignore`. Os relatórios
contêm dados técnicos do aparelho (já filtrados pelo app e pelo Worker); não os
commite.

## Reenvios e incremental

Cada relatório novo vira uma issue; um reenvio do mesmo problema (mesmo
fingerprint) vira comentário na issue aberta. A ferramenta baixa de novo a issue
quando o `updated_at` muda, então comentários novos também são baixados. Issues
apagadas no GitHub não são removidas automaticamente da pasta local.

## Rodar sempre (agendamento)

O modo `--watch` mantém a ferramenta rodando. Para baixar sem deixar um terminal
aberto, agende uma execução periódica com `--watch` desligado:

### Windows (Tarefa Agendada)

Exemplo com `schtasks` (ajuste os caminhos do `node` e da pasta):

```bat
schtasks /Create /TN "AntennaLabRelatorios" /SC MINUTE /MO 15 ^
  /TR "node \"C:\AntennaLab\tools\diagnostics\fetch-reports.mjs\" --out \"C:\AntennaLab-relatorios\""
```

Ou no Task Scheduler: criar tarefa básica, iniciar `node` com os argumentos
`"C:\AntennaLab\tools\diagnostics\fetch-reports.mjs" --out "C:\AntennaLab-relatorios"`
e "Iniciar em" na pasta do projeto.

### Linux/macOS (cron)

```cron
*/15 * * * * cd /caminho/AntennaLab && node tools/diagnostics/fetch-reports.mjs --out /caminho/AntennaLab-relatorios >> /caminho/relatorios.log 2>&1
```

## Solução de problemas

- `token do GitHub não encontrado`: rode `gh auth login` ou defina
  `GITHUB_TOKEN`.
- `GitHub respondeu HTTP 401/403`: confira o token e a permissão de leitura em
  Issues.
- A pasta de destino pode ser qualquer uma com permissão de escrita; ela é
  criada automaticamente.
