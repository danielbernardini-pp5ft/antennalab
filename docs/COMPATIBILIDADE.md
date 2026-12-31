# Matriz de compatibilidade Android

Este documento separa o que foi **testado de fato** do que **ainda depende de
teste real**. Testes em emulador e simulador não comprovam o funcionamento em
celulares/tablets físicos nem com o MINI60S físico.

## Configuração do aplicativo

| Item | Valor |
| --- | --- |
| minSdk | 26 (Android 8.0) |
| targetSdk / compileSdk | 34 (Android 14) |
| Tipos suportados | celular e tablet, retrato e paisagem |
| USB | USB Host (OTG) opcional (`uses-feature required="false"`) |
| Chips seriais | FTDI, CH340, CP210x, PL2303, CDC-ACM (`usb-serial-for-android` 3.8.1) |
| Bluetooth | Bluetooth clássico SPP opcional (`uses-feature required="false"`); `BLUETOOTH`/`BLUETOOTH_ADMIN` em todas as versões (normais) e `BLUETOOTH_CONNECT` no Android 12+ (runtime) |
| Layout | largura máxima de 720 dp centralizada; rolagem vertical; rotação mantém a atividade (configChanges) |
| Acessibilidade | rótulos em controles, alvos ≥ 48 dp, cabeçalhos, região "live" para estado, textos para TalkBack |

## O que foi testado

| Versão Android | Dispositivo/emulador | Perfil | Testes | Resultado |
| --- | --- | --- | --- | --- |
| API 31 (Android 12) | Emulador (CI, KVM) | Pixel 5 (celular) | 11 instrumentados (simulador, acessibilidade, compatibilidade, assistentes) | Passou na GitHub Actions |
| API 34 (Android 14) | Emulador (CI, KVM) | Pixel 5 (celular) | 11 instrumentados (simulador, acessibilidade, rotação, diagnóstico, assinatura, assistentes) | Passou após corrigir a permissão `ACCESS_NETWORK_STATE` |
| API 34 (Android 14) | Emulador (CI, KVM) | Pixel C (tablet) | 11 instrumentados | Passou na GitHub Actions |
| Android 12 (API 31) | POCO F2 Pro (real, MIUI 13) | Celular | Simulador (0.3.5), tela Bluetooth com 2 dispositivos pareados, permissão de dispositivos próximos, atualização automática pelo app (0.3.3 → 0.3.4 e 0.3.4 → 0.3.5) | Passou com ressalvas: o Play Protect apareceu na 1ª tentativa de atualização e ela falhou ("O app não foi instalado"); a 2ª tentativa passou pela verificação Xiaomi e instalou. O teste Bluetooth com os pareados (que não são o analisador) falhou na conexão (`read failed, socket might closed or timeout`) sem erro de permissão |
| Android 12 (API 31) | POCO F2 Pro (real, MIUI 13) | Celular | 0.3.6: atualização pelo app (0.3.5 → 0.3.6), seção "Conexão Bluetooth com o analizador" na tela Conexão (estado, pareados, botões, teste de conexão), simulador | Passou: a atualização instalou na 4ª tentativa (3 barradas pelo Play Protect); a seção mostrou 2 pareados e a mensagem nova ao conectar; o simulador conectou |
| Android 12 (API 31) | POCO F2 Pro (real, MIUI 13) | Celular | 0.3.8: atualização pelo app (0.3.6 → 0.3.8), seção Bluetooth, conexão com W600_3AFB (não é o analisador), simulador | Passou: atualização instalada na 2ª tentativa (1ª barrada pelo Play Protect; depois MIUI Scan "Passou nos testes de segurança"); a conexão com W600_3AFB executou o fallback (SPP seguro → sem autenticação → canal RFCOMM 1) e terminou em 15 s com a mensagem e a dica esperadas; o simulador conectou. Issue #16 (teste) criada e fechada |
| Android 12 (API 31) | POCO F2 Pro (real, MIUI 13) | Celular | 0.3.9: atualização pelo app (0.3.8 → 0.3.9), textos corrigidos nas telas Conexão e Teste de conexão Bluetooth, simulador | Passou: atualização instalada na 2ª tentativa (1ª barrada pelo Play Protect; depois MIUI Scan); os textos novos apareceram ("O MINI60S tem Bluetooth integrado ao aparelho", seção "Conexão Bluetooth com o analizador"); o simulador conectou |
| Android 13 (API 33) | Samsung SM-G780G (real, do proprietário do analisador) | Celular | 0.3.5: conexão Bluetooth com o MINI60S (Waiting Link) | O socket SPP conectou e o analisador respondeu `>> Command <+CONNECTED> not found >>` (ruído que o Bluetooth integrado do MINI60S envia ao UART ao conectar). O app não reconheceu o ponto e deu `device_not_recognized` (issue #15). Corrigido na 0.3.8: o ruído é filtrado e o `imp` é reenviado (até 2 vezes). Falta a confirmação do proprietário na 0.3.9 |

Na primeira execução em API 34, os dois emuladores falharam porque o JobScheduler com
rede exige `ACCESS_NETWORK_STATE` no Android 14 e o app fechava na abertura. A
permissão foi adicionada e a execução seguinte passou nos 3 emuladores.

Testes instrumentados cobrem: fluxo completo do simulador pela interface,
rótulos/altura dos controles nas 12 telas, rotação com campo preenchido,
identificação do aparelho Android/ABI/USB Host no relatório, prévia e exclusão de
relatórios, verificação de assinatura do próprio APK, fila local persistente,
assistente de conexão (passos e simulador), assistente de calibração (aviso de
que o app não calibra, passos e conferência com carga de 50 Ω no simulador) e
tela de conexão Bluetooth (textos e caminho de Bluetooth indisponível no emulador).

## O que NÃO foi testado (pendente de dispositivo real)

| Cenário | Status |
| --- | --- |
| Instalação e uso em celulares/tablets de fabricantes variados (Xiaomi, Samsung, Motorola, etc.) | Pendente — testes do proprietário do MINI60S |
| Implementações USB Host/OTG de cada fabricante | Pendente — testes reais |
| Adaptadores OTG, hubs e cabos diferentes | Pendente — testes reais |
| Reconexão após desconexão física | Lógica implementada e testada em simulação; falta teste físico |
| Permissão USB negada no diálogo do Android | Caminho de erro implementado; falta teste físico |
| Dispositivo USB desconhecido (VID/PID fora da lista) | Relatado no diagnóstico com VID/PID/interfaces; falta teste físico |
| Falha de inicialização serial (driver/porta) | Classificada como `serial_error`; falta teste físico |
| Varredura real no MINI60S (tempo, PC Link, respostas) | Pendente — hardware indisponível |
| Conexão Bluetooth com o MINI60S (Bluetooth integrado ao aparelho, perfil SPP) | Transporte SPP e protocolo testados com socket falso (JVM), tela no emulador e socket real no POCO F2 Pro com 2 dispositivos pareados que não são o analisador (0.3.5: `read failed, socket might closed or timeout`; 0.3.8: fallback SPP com tempo esgotado de 15 s e dica). Na outra instalação (Samsung SM-G780G, Android 13, 0.3.5) o socket conectou ao Bluetooth do MINI60S e o analisador respondeu ao ruído `+CONNECTED`; a identificação falhou e foi corrigida na 0.3.8 (filtro do ruído e reenvio do `imp`). Falta confirmação do proprietário na 0.3.9 |
| Pareamento Bluetooth (PIN conforme o manual do MINI60S) e permissão `BLUETOOTH_CONNECT` concedida/negada em aparelho real | Permissão pedida e concedida no Android 12 (POCO F2 Pro); falha da permissão legada `BLUETOOTH` no socket SPP corrigida na 0.3.5; falta o teste com o MINI60S |
| Calibração real do MINI60S (menu do aparelho) e conferência com carga de 50 Ω real | Pendente — hardware indisponível; o assistente apenas orienta e avalia o ponto medido |
| Assistentes com leitor de tela TalkBack em aparelho real | Pendente — revisão manual |
| TalkBack ligado por uma pessoa em aparelho real | Pendente — revisão manual |
| Instalação do APK release sobre versão anterior e preservação de dados | Testado no POCO F2 Pro pelo app: 0.3.3 → 0.3.4, 0.3.4 → 0.3.5, 0.3.5 → 0.3.6 (4 tentativas) e 0.3.6 → 0.3.8 (2 tentativas), com dados preservados. O Google Play Protect pode aparecer ("Este app ainda não foi analisado") e a 1ª tentativa pode falhar; as tentativas seguintes instalaram após a verificação Xiaomi |
| Fontes e tamanhos de tela extremos (fonte grande, tablet pequeno) | Layout usa dp/sp e rolagem; falta revisão visual real |

## Como o app lida com diferenças de aparelho

- Registra fabricante, modelo, versão do Android, API, arquiteturas (ABIs),
  suporte a USB Host e dados USB (VID, PID, fabricante/produto USB, interfaces,
  endpoints, permissão, driver e parâmetros seriais) no relatório.
- Se o aparelho não informar USB Host, mostra aviso claro na tela Conexão em vez
  de falhar em silêncio.
- Se o dispositivo USB não tem driver serial compatível, explica o motivo e
  guarda VID/PID/interfaces no diagnóstico.
- Ao reconectar o mesmo dispositivo previamente autorizado, tenta reconectar
  automaticamente; caso contrário, atualiza a lista e pede para tocar em Conectar.
- Rotação de tela não recria a atividade: campos e varredura em andamento são
  mantidos.
- Em tablets, o conteúdo fica centralizado com largura máxima de 720 dp.

## Como contribuir com a matriz

Depois de testar em um aparelho real, envie o relatório de diagnóstico com o
resultado (funcionou ou falhou). O relatório inclui os dados do aparelho e do
adaptador USB, que serão usados para atualizar esta matriz.
