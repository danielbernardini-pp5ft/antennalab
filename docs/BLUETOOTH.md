# Conexão Bluetooth com o MINI60S (módulo opcional)

A partir da versão 0.3.4 o AntennaLab pode conversar com o MINI60S/SARK100 pelo
módulo Bluetooth opcional (por exemplo HC-06/BC04), usando o perfil SPP (porta
serial) e o mesmo protocolo PC Link do cabo USB. O teste de conexão fica em
**Conexão → Teste de conexão Bluetooth com o analizador** e também no assistente
de conexão, passo 2.

## Requisitos

- MINI60S com módulo Bluetooth. O módulo é opcional; nem toda unidade tem.
- O módulo precisa estar configurado no UART do analisador a 57.600 baud, 8N1
  (o mesmo UART do PC Link). O perfil SPP entrega os bytes sem mudar o baud.
- Celular ou tablet com Bluetooth clássico (SPP). Bluetooth LE (BLE) não é usado.
- Android 8.0 ou mais novo.
- Pareamento feito no Bluetooth do Android: Configurações → Bluetooth → parear o
  módulo. O PIN habitual dos módulos HC-06 é 1234; consulte o manual do seu módulo.
- MINI60S em PC Link: SET até `PC Link`, depois DOWN; o LCD deve mostrar
  `Waiting Link`. O aplicativo não entra no PC Link sozinho.

## Como testar

1. Ligue o MINI60S e ponha em PC Link (`Waiting Link`).
2. No Bluetooth do Android, pareie o módulo do analisador (PIN habitual 1234).
3. No AntennaLab: tela inicial → **Conexão** (ou **Assistente de conexão**, passo 2)
   → **Teste de conexão Bluetooth com o analizador**.
4. Leia as instruções e toque em **Verificar dispositivos Bluetooth pareados** ou
   em **Testar conexão Bluetooth com o analizador**.
   No Android 12 ou mais novo, o Android pergunta se o AntennaLab pode acessar
   "dispositivos próximos" (Bluetooth). Permita.
5. Se houver vários aparelhos pareados, escolha o do módulo na lista
   (**Testar conexão Bluetooth: <nome>**) ou toque em **Testar conexão Bluetooth
   com o analizador** para testar todos em sequência até um responder.
6. O teste abre o socket SPP e envia somente o comando `imp` (leitura; não altera
   frequência nem estado do analisador). Se o analisador responder, a tela mostra
   "Conectado por Bluetooth com <nome>: MINI60S/SARK100 (PC Link)" e a conexão
   fica ativa para Varredura, calibração e resultados, como no cabo USB.

## Resultados e o que significam

| Mensagem | Significado / o que fazer |
| --- | --- |
| "Bluetooth não disponível neste aparelho" | O Android não informou adaptador Bluetooth. Use o cabo USB com OTG. |
| "Permissão de Bluetooth negada" | Permita "dispositivos próximos" nas configurações do app (Android 12+). |
| "Bluetooth desligado" | Ligue o Bluetooth e teste de novo. |
| "Nenhum dispositivo Bluetooth pareado" | Pareie o módulo no Bluetooth do Android primeiro. |
| "Não foi possível conectar pelo Bluetooth: ..." | O socket SPP foi recusado ou caiu. Confira se o módulo está ligado e pareado; se o pareamento pedia senha, o PIN habitual é 1234. Se a mensagem citar `lacks permission android.permission.BLUETOOTH`, atualize para a 0.3.5 ou mais nova (a 0.3.4 limitava a permissão legada ao Android 11). |
| "O equipamento não respondeu ao teste de protocolo do MINI60S/SARK100..." | O SPP conectou, mas o analisador não respondeu ao `imp`. Confirme o modo PC Link (Waiting Link), se o módulo está no UART do analisador e se o baud do módulo é 57.600. Se o dispositivo pareado for um fone ou outro aparelho, ele não responde ao protocolo. |
| "Tempo esgotado ao conectar o Bluetooth" | O módulo não completou a conexão em 8 s. Confira se está ligado, no alcance e pareado. |

## Limites

- O Bluetooth do MINI60S não foi testado em unidade física. O transporte SPP,
  o protocolo sobre ele e a tela foram testados com socket falso (JVM) e no
  emulador; o teste real depende de um MINI60S com módulo Bluetooth.
- O modo PC Link continua manual.
- Outros dispositivos pareados (fones, relógios, caixas de som) não respondem ao
  protocolo; o teste mostra a falha de cada um.
- O endereço MAC e o nome do dispositivo Bluetooth não são enviados no relatório
  de diagnóstico. O relatório registra somente dados do transporte (perfil SPP,
  baud do módulo, timeouts). O filtro de privacidade também remove endereços MAC
  de qualquer texto.
- O aplicativo não pareia nem altera configurações do Bluetooth; isso é feito no
  Android.
- A partir da 0.3.5, `BLUETOOTH` e `BLUETOOTH_ADMIN` são declaradas em todas as
  versões (no Android 12+ são permissões normais, concedidas na instalação, e não
  pedem confirmação). Isso é necessário porque alguns aparelhos Android 12+ ainda
  exigem `BLUETOOTH` no serviço Bluetooth para abrir o socket SPP; a permissão de
  runtime continua sendo `BLUETOOTH_CONNECT`.
