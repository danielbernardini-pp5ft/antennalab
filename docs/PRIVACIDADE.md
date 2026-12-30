# Privacidade do AntennaLab

## Resumo

- O aplicativo funciona sem conta e sem login.
- As medições ficam armazenadas apenas no aparelho, em armazenamento privado do app.
- O diagnóstico nunca envia dados pessoais. A partir da 0.3.2, o envio automático fica sempre ligado; o usuário pode ver e apagar relatórios locais em Diagnóstico.
- O aplicativo não contém token do GitHub nem de qualquer serviço.
- Toda comunicação externa usa HTTPS.

## Dados guardados no aparelho

- Medições (frequência, ROE, R, |X|, |Z|, marcadores, observações): `filesDir/measurements`.
- Configurações (verificação de atualizações, último estado): SharedPreferences privadas.
- Diagnóstico: eventos em `filesDir/diagnostics/events` e relatórios em `filesDir/diagnostics/reports`.
- Backup do Android desativado (`android:allowBackup="false"`); exportação só por ação do usuário
  (CSV, TXT, JSON via seletor de arquivos do Android).

## Diagnóstico remoto

- A partir da 0.3.2, o envio automático fica sempre ligado: os relatórios pendentes são enviados sozinhos quando o aparelho tem internet. Antes da 0.3.2 era opt-in, desligado por padrão.
- Também é possível gerar e enviar um relatório manual.
- Antes de gravar ou enviar, o app remove: tokens (`ghp_...`, `github_pat_...`), cabeçalhos
  `Bearer`, campos `password/senha/token/secret/api_key`, e-mails, endereços MAC e caminhos
  pessoais (`C:\Users\<nome>`, `/home/<nome>`, `/Users/<nome>`).
- O conteúdo de campos de texto do usuário e arquivos de medição não entra no relatório.
- O Cloudflare Worker aplica o mesmo filtro novamente, limita tamanhos e registra o
  relatório como issue no repositório público `danielbernardini-pp5ft/antennalab`.

## O que o relatório do diagnóstico contém

Versão e data de compilação do app, fabricante e modelo do aparelho, versão e API do
Android, arquiteturas (ABIs), suporte a USB Host, dados do USB (VID, PID, fabricante e
produto USB, interfaces, endpoints, permissão, driver serial, parâmetros seriais e
timeouts), comando e resposta recentes do protocolo PC Link, eventos recentes,
descrição do erro, pilha de erro e um identificador aleatório da instalação.
No transporte Bluetooth, o relatório inclui o perfil SPP, o baud do módulo e os timeouts,
mas não inclui o nome nem o endereço MAC do dispositivo pareado. O número de série do
aparelho não é coletado. O usuário pode ver o relatório completo
de cada relatório guardado e apagar relatórios locais quando quiser (o relatório manual
ainda mostra a prévia antes de enviar).

## Permissões usadas

| Permissão | Motivo |
| --- | --- |
| `INTERNET` | diagnóstico, atualização e verificação de versão por HTTPS |
| `BLUETOOTH` e `BLUETOOTH_ADMIN` (todas as versões; no Android 12+ são normais, concedidas na instalação) | listar e conectar aos dispositivos Bluetooth já pareados (módulo Bluetooth opcional do MINI60S); alguns aparelhos Android 12+ ainda exigem `BLUETOOTH` no serviço Bluetooth para abrir o socket SPP (corrigido na 0.3.5) |
| `BLUETOOTH_CONNECT` (Android 12+) | permissão de runtime pedida somente na tela de teste de conexão Bluetooth, para acessar dispositivos próximos |
| `ACCESS_NETWORK_STATE` | exigida pelo Android 14 para agendar tarefas que esperam rede (JobScheduler) |
| `REQUEST_INSTALL_PACKAGES` | abrir o instalador do Android para atualizações baixadas pelo app |
| `POST_NOTIFICATIONS` | avisos do serviço de atualização/diagnóstico (Android 13+) |
| `RECEIVE_BOOT_COMPLETED` | reagendar verificações periódicas após reiniciar |

Acesso USB é concedido pelo Android por dispositivo, com confirmação do usuário.
O Bluetooth é usado somente para listar dispositivos já pareados e abrir o socket SPP do
módulo escolhido; o app não faz pareamento nem busca (descoberta) de dispositivos.
Não são pedidas permissões de localização, contatos, câmera, microfone ou armazenamento externo.

## Remoção

Desinstalar o aplicativo remove todos os dados locais. Relatórios já enviados viram
issues no GitHub e podem ser removidos pelo mantenedor do repositório.
