# Conexão Bluetooth com o MINI60S

O MINI60S tem Bluetooth integrado ao próprio aparelho (não é um módulo opcional
comprado à parte). A partir da 0.3.4 o AntennaLab pode conversar com o
MINI60S/SARK100 pelo Bluetooth do aparelho, usando o perfil SPP (porta serial) e
o mesmo protocolo PC Link do cabo USB. A partir da 0.3.6 a tela **Conexão** tem
a seção **Conexão Bluetooth com o analizador** com os dispositivos já pareados e
o botão **Conectar por Bluetooth: <nome>**. A tela de teste (**Teste de conexão
Bluetooth com o analizador**, que testa os pareados com o comando `imp`) fica na
mesma seção e também no assistente de conexão.

## Requisitos

- MINI60S (o Bluetooth é integrado ao aparelho).
- O Bluetooth integrado usa o UART do analisador a 57.600 baud, 8N1 (o mesmo
  UART do PC Link). O perfil SPP entrega os bytes sem mudar o baud.
- Celular ou tablet com Bluetooth clássico (SPP). Bluetooth LE (BLE) não é usado.
- Android 8.0 ou mais novo.
- Pareamento feito no Bluetooth do Android: Configurações → Bluetooth → parear o
  MINI60S. Se o Android pedir PIN, consulte o manual do aparelho.
- MINI60S em PC Link: SET até `PC Link`, depois DOWN; o LCD deve mostrar
  `Waiting Link`. O aplicativo não entra no PC Link sozinho.

## Como conectar e testar

1. Ligue o MINI60S e ponha em PC Link (`Waiting Link`).
2. No Bluetooth do Android, pareie o MINI60S (se pedir PIN, consulte o manual do
   aparelho).
3. No AntennaLab: tela inicial → **Conexão**. Na seção **Conexão Bluetooth com o
   analizador** toque em **Atualizar dispositivos Bluetooth pareados**. No
   Android 12 ou mais novo, o Android pergunta se o AntennaLab pode acessar
   "dispositivos próximos" (Bluetooth). Permita.
4. Escolha o MINI60S na lista e toque em **Conectar por Bluetooth: <nome>**. O
   app abre o socket SPP e envia o comando de leitura `imp` para identificar o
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
| "Nenhum dispositivo Bluetooth pareado" | Pareie o MINI60S no Bluetooth do Android primeiro. |
| "Não foi possível conectar pelo Bluetooth: o dispositivo pareado recusou ou fechou a conexão SPP (detalhe: read failed...)" | O dispositivo pareado não abriu o perfil SPP (porta serial). Ele pode não ser o Bluetooth do MINI60S: fones, relógios e outros dispositivos pareados não respondem ao protocolo do MINI60S/SARK100. Confira se o MINI60S está ligado e pareado; se o pareamento pedir PIN, consulte o manual do MINI60S. |
| "Não foi possível conectar pelo Bluetooth: o Android bloqueou o Bluetooth (detalhe: ... lacks permission ...)" | O Android bloqueou o acesso ao Bluetooth. Permita "dispositivos próximos" nas configurações do app (Android 12+) e use a versão mais recente (0.3.5 ou mais nova). |
| "Não foi possível conectar pelo Bluetooth: ..." (outros) | O socket SPP foi recusado ou caiu. Confira se o MINI60S está ligado e pareado; se o pareamento pedir PIN, consulte o manual do MINI60S. |
| "O equipamento não respondeu ao teste de protocolo do MINI60S/SARK100..." | O SPP conectou, mas o analisador não respondeu ao `imp`. Confirme o modo PC Link (Waiting Link), se o analisador está ligado e se o UART dele é 57.600 8N1. Se o dispositivo pareado for um fone ou outro aparelho, ele não responde ao protocolo. |
| "Tempo esgotado ao conectar o Bluetooth (15000 ms)" | O MINI60S não completou a conexão em 15 s. Confira se está ligado, no alcance, pareado, em PC Link (Waiting Link) e se não está conectado a outro celular ou computador (o Bluetooth do MINI60S aceita só uma conexão por vez). |

## Fallback de conexão (0.3.7)

Alguns aparelhos SPP antigos (como o Bluetooth integrado do MINI60S) não
respondem ao SDP ou recusam o socket seguro. Desde a 0.3.7, para cada
dispositivo pareado o app tenta em sequência, até um conectar, com tempo total
de 15 s:

1. SPP seguro (UUID SPP padrão);
2. SPP sem autenticação (`createInsecureRfcommSocketToServiceRecord`);
3. canal RFCOMM 1 (`createRfcommSocket(1)`), quando disponível no aparelho.

Se todos falharem, a mensagem mostra o detalhe técnico da última tentativa.

## Ruído "+CONNECTED" do Bluetooth (0.3.8)

Quando o celular conecta, o Bluetooth integrado do MINI60S envia "+CONNECTED"
ao UART do analisador. O analisador responde `>> Command <+CONNECTED> not found
>>`. Desde a 0.3.8 o aplicativo descarta esse ruído e, se necessário, reenvia o
comando `imp` (até 2 vezes) para identificar o analisador. A resposta real ao
`imp` é um ponto `SWR,R,X,Z` (por exemplo `1.20,50,0,50`).

## Textos corrigidos (0.3.9)

Até a 0.3.8 os textos do app e a documentação tratavam o Bluetooth como um
"módulo opcional". Isso estava errado: o Bluetooth é do próprio MINI60S. A 0.3.9
corrige os textos da tela Conexão, da tela de teste, do assistente de conexão,
das mensagens de erro e da documentação. Também deixa de afirmar que o PIN é
1234: o app manda consultar o manual do aparelho. Nenhuma mudança foi feita na
lógica do transporte SPP.

## Limites

- O Bluetooth do MINI60S não foi testado em unidade física no desenvolvimento. O
  transporte SPP, o protocolo sobre ele e a tela foram testados com socket falso
  (JVM) e no emulador; o teste real é feito pelo proprietário do analisador.
- O modo PC Link continua manual.
- Outros dispositivos pareados (fones, relógios, caixas de som) não respondem ao
  protocolo; o teste mostra a falha de cada um.
- O endereço MAC e o nome do dispositivo Bluetooth não são enviados no relatório
  de diagnóstico. O relatório registra somente dados do transporte (perfil SPP,
  baud do UART do analisador, timeouts). O filtro de privacidade também remove
  endereços MAC de qualquer texto.
- O aplicativo não pareia nem altera configurações do Bluetooth; isso é feito no
  Android.
- A partir da 0.3.5, `BLUETOOTH` e `BLUETOOTH_ADMIN` são declaradas em todas as
  versões (no Android 12+ são permissões normais, concedidas na instalação, e não
  pedem confirmação). Isso é necessário porque alguns aparelhos Android 12+ ainda
  exigem `BLUETOOTH` no serviço Bluetooth para abrir o socket SPP; a permissão de
  runtime continua sendo `BLUETOOTH_CONNECT`.
