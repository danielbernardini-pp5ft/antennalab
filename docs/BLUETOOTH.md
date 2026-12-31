# Conexão Bluetooth com o MINI60S (módulo opcional)

A partir da versão 0.3.4 o AntennaLab pode conversar com o MINI60S/SARK100 pelo
módulo Bluetooth opcional (por exemplo HC-06/BC04), usando o perfil SPP (porta
serial) e o mesmo protocolo PC Link do cabo USB. A partir da 0.3.6 a tela
**Conexão** tem a seção **Conexão Bluetooth com o analizador (módulo opcional)**
com os dispositivos já pareados e o botão **Conectar por Bluetooth: <nome>**. A
tela de teste (**Teste de conexão Bluetooth com o analizador**, que testa os
pareados com o comando `imp`) fica na mesma seção e também no assistente de
conexão.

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

## Como conectar e testar

1. Ligue o MINI60S e ponha em PC Link (`Waiting Link`).
2. No Bluetooth do Android, pareie o módulo do analisador (PIN habitual 1234).
3. No AntennaLab: tela inicial → **Conexão**. Na seção **Conexão Bluetooth com o
   analizador (módulo opcional)** toque em **Atualizar dispositivos Bluetooth
   pareados**. No Android 12 ou mais novo, o Android pergunta se o AntennaLab
   pode acessar "dispositivos próximos" (Bluetooth). Permita.
4. Escolha o módulo na lista e toque em **Conectar por Bluetooth: <nome>**. O app
   abre o socket SPP e envia o comando de leitura `imp` para identificar o
   analisador. Se ele responder, a tela mostra "Conectado por Bluetooth com
   <nome>: MINI60S/SARK100 (PC Link)" e a conexão fica ativa para Varredura,
   calibração e resultados, como no cabo USB.
5. Para testar todos os pareados em sequência (até um responder), use **Teste de
   conexão Bluetooth com o analizador** (na tela Conexão ou no assistente de
   conexão). Na tela de teste, **Verificar dispositivos Bluetooth pareados** e
   **Testar conexão Bluetooth: <nome>** fazem o mesmo por dispositivo.
6. Se o aparelho não tem Bluetooth, se falta a permissão ou se o Bluetooth está
   desligado, a seção na tela Conexão mostra o aviso e o que fazer (botões
   **Atualizar dispositivos Bluetooth pareados** e **Abrir Bluetooth do Android
   para parear**).

## Resultados e o que significam

| Mensagem | Significado / o que fazer |
| --- | --- |
| "Bluetooth não disponível neste aparelho" | O Android não informou adaptador Bluetooth. Use o cabo USB com OTG. |
| "Permissão de Bluetooth negada" | Permita "dispositivos próximos" nas configurações do app (Android 12+). |
| "Bluetooth desligado" | Ligue o Bluetooth e teste de novo. |
| "Nenhum dispositivo Bluetooth pareado" | Pareie o módulo no Bluetooth do Android primeiro. |
| "Não foi possível conectar pelo Bluetooth: o dispositivo pareado recusou ou fechou a conexão SPP (detalhe: read failed...)" | O dispositivo pareado não abriu o perfil SPP (porta serial). Ele pode não ser o módulo do analisador: fones, relógios e outros pareados não respondem ao protocolo do MINI60S/SARK100. Confira se o módulo está ligado e pareado; se o pareamento pedia senha, o PIN habitual é 1234. |
| "Não foi possível conectar pelo Bluetooth: o Android bloqueou o Bluetooth (detalhe: ... lacks permission ...)" | O Android bloqueou o acesso ao Bluetooth. Permita "dispositivos próximos" nas configurações do app (Android 12+) e use a versão mais recente (0.3.5 ou mais nova). |
| "Não foi possível conectar pelo Bluetooth: ..." (outros) | O socket SPP foi recusado ou caiu. Confira se o módulo está ligado e pareado; se o pareamento pedia senha, o PIN habitual é 1234. |
| "O equipamento não respondeu ao teste de protocolo do MINI60S/SARK100..." | O SPP conectou, mas o analisador não respondeu ao `imp`. Confirme o modo PC Link (Waiting Link), se o módulo está no UART do analisador e se o baud do módulo é 57.600. Se o dispositivo pareado for um fone ou outro aparelho, ele não responde ao protocolo. |
| "Tempo esgotado ao conectar o Bluetooth (15000 ms)" | O módulo não completou a conexão em 15 s. Confira se está ligado, no alcance, pareado, em PC Link (Waiting Link) e se não está conectado a outro celular ou computador (alguns módulos aceitam só uma conexão por vez). |

## Fallback de conexão (0.3.7)

Alguns módulos SPP (HC-05/HC-06 antigos e clones) não respondem ao SDP ou
recusam o socket seguro. Desde a 0.3.7, para cada dispositivo pareado o app
tenta em sequência, até um conectar, com tempo total de 15 s:

1. SPP seguro (UUID SPP padrão);
2. SPP sem autenticação (`createInsecureRfcommSocketToServiceRecord`);
3. canal RFCOMM 1 (`createRfcommSocket(1)`), quando disponível no aparelho.

Se todos falharem, a mensagem mostra o detalhe técnico da última tentativa.

## Ruído "+CONNECTED" do módulo (0.3.8)

Alguns módulos Bluetooth SPP (HC-06/BC04) enviam "+CONNECTED" ao UART do
analisador quando o celular conecta. O analisador responde
`>> Command <+CONNECTED> not found >>`. Desde a 0.3.8 o aplicativo descarta
esse ruído e, se necessário, reenvia o comando `imp` (até 2 vezes) para
identificar o analisador. A resposta real ao `imp` é um ponto `SWR,R,X,Z`
(por exemplo `1.20,50,0,50`).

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
