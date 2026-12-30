# Guia do proprietário do MINI60S — testar o AntennaLab

Este guia é para quem tem o analisador **MINI60S** em mãos. O aplicativo foi
preparado para funcionar em diferentes celulares e tablets Android. Você não
precisa entender de programação.

O AntennaLab não foi testado com um MINI60S físico até agora. Seus testes e
relatórios são o que permitem corrigir problemas e publicar novas versões.

## Antes de começar

- Um celular ou tablet Android 8.0 ou mais novo, com suporte a **USB OTG**.
- Um adaptador OTG compatível com o conector do celular/tablet.
- Cabo USB do MINI60S (o mesmo usado para carregar/conectar ao PC).
- O MINI60S carregado.
- Internet no celular/tablet (Wi-Fi ou dados móveis) para enviar relatórios e
  verificar atualizações.

## 1. Instalar o AntennaLab

1. Abra a página de Releases:
   https://github.com/danielbernardini-pp5ft/antennalab/releases/latest
   e baixe o APK mais recente (arquivo `antennalab-<versão>.apk`).
2. Abra o arquivo baixado. O Android vai pedir permissão para "instalar
   aplicativos desconhecidos" para o navegador ou gerenciador de arquivos.
   Toque em **Configurações**, permita e volte.
3. Toque em **Instalar**. No Xiaomi/MIUI, se aparecer bloqueio, desative
   temporariamente "Otimização MIUI" ou use outro gerenciador de arquivos.
4. Abra o **AntennaLab**.

## 2. Conceder as permissões necessárias

- **USB**: é pedida quando você toca em Conectar para o MINI60S. Toque em
  **OK/Permitir**.
- **Bluetooth / dispositivos próximos** (Android 12 ou mais novo): só é pedida
  ao tocar em **Teste de conexão Bluetooth com o analizador**. Permita para o
  app listar o módulo Bluetooth já pareado.
- **Notificações** (Android 13 ou mais novo): permita se o Android perguntar.
- **Instalar atualizações**: o app pede somente na hora de instalar uma nova
  versão.
- O app não pede localização, contatos, câmera nem acesso a arquivos pessoais.

## 3. Ligar o MINI60S no modo PC Link

1. Ligue o MINI60S.
2. Pressione o botão **SET** até o LCD mostrar **PC Link**.
3. Pressione **DOWN**. O LCD deve mostrar **Waiting Link**.
4. O aplicativo não consegue entrar no PC Link sozinho; esse passo é manual.

## 4. Conectar o MINI60S ao celular ou tablet

1. Conecte o adaptador OTG no celular/tablet e o cabo do MINI60S no adaptador.
2. Abra o AntennaLab → **Conexão**.
3. Toque em **Atualizar lista de dispositivos USB**.
4. Na lista aparece um botão com VID/PID e o nome do adaptador serial.
   Toque em **Conectar: ...**.
5. Confirme a permissão USB do Android.
6. Leia o estado na tela **Estado da conexão**:
   - "Conectado: MINI60S/SARK100 (PC Link)." = deu certo.
   - Se aparecer falha, veja **Problemas comuns** abaixo.

**Atalho recomendado — Assistente de conexão:** na tela inicial, toque em
**Assistente de conexão** (ou em **Abrir assistente de conexão (passo a passo)**
na tela Conexão). Ele mostra os mesmos passos um por vez, verifica o USB Host,
lista os dispositivos, pede a permissão e, se algo falhar, explica o motivo e o
que verificar. Também tem o botão **Usar o simulador (sem hardware)** para testar
sem o aparelho. Detalhes em `docs/ASSISTENTES.md`.

## 4-A. Conexão por Bluetooth (somente se o seu MINI60S tiver módulo Bluetooth)

O módulo Bluetooth é **opcional**; a maioria das unidades usa o cabo USB. Se o
seu MINI60S tiver esse módulo (por exemplo HC-06 ou BC04) e você quiser testar:

1. Ligue o MINI60S e ponha em **PC Link** (`Waiting Link`), como na seção 3.
2. No **Bluetooth do Android** (Configurações → Bluetooth), procure o módulo e
   faça o pareamento. O PIN habitual dos módulos HC-06 é **1234**; consulte o
   manual do seu módulo.
3. No AntennaLab, abra **Conexão** → **Teste de conexão Bluetooth com o
   analizador** (ou **Assistente de conexão**, passo 2 → mesmo botão).
4. Leia as instruções e toque em **Verificar dispositivos Bluetooth pareados**
   ou em **Testar conexão Bluetooth com o analizador**. Se o Android pedir
   permissão para acessar dispositivos próximos, toque em **Permitir**.
5. Se houver mais de um aparelho pareado, escolha o do módulo na lista
   (**Testar conexão Bluetooth: <nome>**) ou teste todos de uma vez.
6. Se o analisador responder, o app mostra "Conectado por Bluetooth com
   <nome>: MINI60S/SARK100 (PC Link)". A partir daí, Varredura, assistente de
   calibração e Resultados funcionam como no cabo USB.

O módulo Bluetooth precisa estar configurado a 57.600 baud, 8N1 (o mesmo UART do
PC Link). O app não pareia nem entra no PC Link sozinho. Outros aparelhos
pareados (fone, relógio, caixa de som) não respondem ao protocolo do analisador.
Detalhes em `docs/BLUETOOTH.md`.

## 5. Executar o diagnóstico técnico

1. Na tela inicial, abra **Diagnóstico**.
2. Confira as informações do aparelho (fabricante, modelo, Android, USB Host).
3. Se quiser enviar um relatório sem erro (para testar o envio), toque em
   **Gerar relatório manual (ver antes de enviar)**.
4. O relatório completo abre na tela. Leia com calma. Nada de senha, e-mail ou
   arquivo pessoal é incluído; tokens e caminhos pessoais são removidos.
5. Para enviar, toque em **Enviar agora**. O app envia o relatório direto para
   o serviço de diagnóstico. Quando o envio termina, você vê o número da issue
   no GitHub na lista de relatórios.
6. **Envio automático:** a partir da versão 0.3.2, o envio automático fica sempre
   ligado. Os relatórios de erro são enviados sozinhos quando o aparelho tem
   internet. Você pode ver e apagar os relatórios locais em Diagnóstico.

## 6. Fazer uma varredura

1. Na tela inicial, abra **Varredura**.
2. Confira a faixa: inicial `7.0` MHz, final `7.3` MHz, passo `25` kHz (exemplo).
   Ajuste para a sua antena.
3. Toque em **Calcular estimativa** para ver a quantidade de pontos e o tempo
   estimado.
4. Toque em **Iniciar varredura** e aguarde (cerca de 1 segundo por ponto; a
   varredura é lenta).
5. Ao terminar, toque em **Abrir resultados da última varredura**.
   Você pode ver análise, criar marcadores e exportar CSV, TXT ou JSON.
6. O histórico fica em **Histórico** no aparelho.

## 7. Calibrar o MINI60S (assistente de calibração)

O AntennaLab **não calibra o MINI60S pelo aplicativo**. O protocolo PC Link não
tem comando de calibração; a calibração é feita no menu do próprio aparelho e
fica guardada nele. O assistente de calibração só orienta e confere o resultado.

1. Na tela inicial, toque em **Assistente de calibração**.
2. Leia o passo 1 e toque em **Entendi — ver as cargas necessárias**.
3. Separe cargas de referência de **50 Ω, 150 Ω e 274 Ω** (alguns aparelhos
   mostram 275 Ω). Siga sempre o que o LCD do seu MINI60S pedir, inclusive se
   pedir aberto/sem carga. Use cargas de calibração ou resistores não indutivos.
4. Toque em **Já tenho as cargas separadas — continuar**.
5. No MINI60S, pressione **SET** repetidamente até o LCD mostrar **CALIBRATION**
   (pode aparecer `CAL` ou `Calibrate`) e pressione **DOWN**. O LCD pede a
   primeira carga.
6. Toque em **O LCD está pedindo uma carga — continuar** e siga as cargas
   pedidas pelo LCD: conecte a carga na saída de antena, pressione **DOWN** para
   confirmar, aguarde a próxima e repita até aparecer `Done`/`OK`.
7. Toque em **Terminei as cargas e o LCD indicou o fim — continuar**.
8. Saia do menu (UP, se o aparelho pedir), retire a carga de calibração e
   reconecte a antena ou uma carga de 50 Ω.
9. Para usar o app, coloque o MINI60S de novo em **PC Link** (SET até `PC Link`,
   DOWN, até `Waiting Link`), conecte o cabo e permita o USB. Use o **Assistente
   de conexão** se precisar.
10. **Conferência opcional:** toque em **Vou verificar com carga de 50 Ω no app**.
    Com a carga de 50 Ω conectada e o MINI60S em PC Link, toque em **Medir carga
    de 50 Ω agora**. Referência aproximada: ROE até 1.20 e resistência entre 45 e
    55 Ω. O MINI60S só informa o módulo da reatância; esta conferência não
    substitui o procedimento do fabricante.
11. Se o resultado ficar fora do esperado, repita a calibração ou toque em
    **Registrar resultado no diagnóstico** e envie o relatório (seção 8).

## 8. Enviar um relatório de problema

Se algo falhar (não conecta, varredura para no meio, resposta estranha):

1. Abra **Diagnóstico**. O erro já aparece na lista de relatórios como
   "Aguardando envio".
2. Toque em **Ver relatório de ...** para ler o que será enviado.
3. Toque em **Enviar relatório de ... agora** (ou em **Enviar relatórios
   pendentes agora**).
4. A partir da versão 0.3.1, o APK oficial já vem com o serviço de diagnóstico
   configurado. Se aparecer "Serviço de diagnóstico não configurado neste build"
   (builds sem endpoint), anote o horário e descreva o problema no GitHub ou
   avise o responsável.
5. Quando o envio termina, o app mostra "Enviado — problema número N no GitHub".
   O relatório vira uma issue em:
   https://github.com/danielbernardini-pp5ft/antennalab/issues

## 9. Verificar se existe atualização

1. Na tela inicial, abra **Atualização**.
2. Toque em **Verificar atualizações agora**.
3. Se houver versão nova, leia as alterações e toque em **Baixar e instalar
   atualização**.
4. Permita "instalar aplicativos desconhecidos" para o AntennaLab quando o
   Android pedir.
5. Toque em **Instalar**. O histórico, as configurações e os diagnósticos são
   mantidos.

## Problemas comuns

| O que aparece | O que fazer |
| --- | --- |
| "Nenhum dispositivo USB conectado" | Confira o adaptador OTG, o cabo e o modo PC Link. Toque em Atualizar lista. |
| "Este aparelho não informa suporte a USB Host (OTG)" | Use outro celular/tablet com OTG ou um adaptador OTG alimentado. |
| "Permissão de acesso ao USB negada" | Desconecte e conecte de novo; toque em Conectar e aceite a janela do Android. |
| "O equipamento não respondeu ao teste de protocolo" | Confirme que o LCD mostra Waiting Link. Use o cabo certo. No Bluetooth, confirme que o módulo está pareado, ligado no UART do analisador e a 57.600 baud. |
| "Bluetooth não disponível neste aparelho" | O celular/tablet não tem Bluetooth clássico. Use o cabo USB com OTG. |
| "Permissão de Bluetooth negada" | Toque de novo e permita "dispositivos próximos"; ou abra Configurações do Android → Aplicativos → AntennaLab → Permissões. |
| "Nenhum dispositivo Bluetooth pareado" | Pareie o módulo do analisador no Bluetooth do Android (PIN habitual 1234) e toque em Verificar dispositivos Bluetooth pareados. |
| "Não foi possível conectar pelo Bluetooth" | O módulo pode estar desligado, fora de alcance ou mal pareado. Confira o pareamento e tente de novo. |
| "não tem driver serial compatível" | O chip do conversor não é reconhecido. Envie o relatório: ele traz VID, PID e interfaces. |
| Varredura para no meio | Envie o relatório. Pode ser passo pequeno demais ou problema de comunicação. |
| "Serviço de diagnóstico não configurado neste build" | Só ocorre em builds sem endpoint. A partir da 0.3.1, o APK oficial já tem o serviço configurado; instale a versão mais recente. Se persistir, avise o responsável. |
| Não encontro CALIBRATION no menu do MINI60S | Pressione SET devagar, um toque por vez, até aparecer `CALIBRATION` (ou `CAL`/`Calibrate`). Para escolher use DOWN; para sair use UP. Se o seu aparelho não tiver o menu, consulte o manual dele. |
| Carga de 50 Ω deu ROE alto ou resistência longe de 50 Ω | Confira se a carga é mesmo de 50 Ω, se o conector está firme e se o MINI60S está em PC Link. Repita a calibração pelo assistente. Se continuar, registre o resultado no diagnóstico e envie. |
| O LCD mostrou erro durante a calibração | Limpe os contatos do conector, confira o valor da carga e recomece. Se o erro continuar, desligue e ligue o MINI60S e tente de novo. |

## O que enviar para ajudar na correção

- Um relatório de diagnóstico de cada falha (preferencialmente logo depois de ela
  acontecer).
- Se possível, uma foto do LCD do MINI60S no momento da falha.
- O modelo exato do celular/tablet e a versão do Android (aparecem na tela
  Diagnóstico).
- O tipo de adaptador OTG e o cabo usados.
- Se o seu MINI60S tem módulo Bluetooth e qual é o nome dele no Bluetooth do
  Android (por exemplo HC-06). O nome e o endereço MAC não são enviados no
  relatório; só o resultado do teste.

Obrigado por testar. Seus relatórios chegam como issues no GitHub e guiam as
correções e as próximas versões.
