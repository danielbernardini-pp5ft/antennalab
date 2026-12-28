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
6. **Envio automático (opcional)**: marque "Enviar diagnósticos automaticamente
   (opt-in)" somente se quiser que erros sejam enviados sem você tocar em nada.
   Fica desligado por padrão.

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

## 7. Enviar um relatório de problema

Se algo falhar (não conecta, varredura para no meio, resposta estranha):

1. Abra **Diagnóstico**. O erro já aparece na lista de relatórios como
   "Aguardando envio".
2. Toque em **Ver relatório de ...** para ler o que será enviado.
3. Toque em **Enviar relatório de ... agora** (ou em **Enviar relatórios
   pendentes agora**).
4. Se aparecer "Serviço de diagnóstico não configurado neste build", anote o
   horário e descreva o problema no GitHub ou avise o responsável.
5. Quando o envio termina, o app mostra "Enviado — problema número N no GitHub".
   O relatório vira uma issue em:
   https://github.com/danielbernardini-pp5ft/antennalab/issues

## 8. Verificar se existe atualização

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
| "O equipamento não respondeu ao teste de protocolo" | Confirme que o LCD mostra Waiting Link. Use o cabo certo. |
| "não tem driver serial compatível" | O chip do conversor não é reconhecido. Envie o relatório: ele traz VID, PID e interfaces. |
| Varredura para no meio | Envie o relatório. Pode ser passo pequeno demais ou problema de comunicação. |
| "Serviço de diagnóstico não configurado neste build" | O endpoint ainda não foi configurado nesta versão; use o relatório manual e avise o responsável. |

## O que enviar para ajudar na correção

- Um relatório de diagnóstico de cada falha (preferencialmente logo depois de ela
  acontecer).
- Se possível, uma foto do LCD do MINI60S no momento da falha.
- O modelo exato do celular/tablet e a versão do Android (aparecem na tela
  Diagnóstico).
- O tipo de adaptador OTG e o cabo usados.

Obrigado por testar. Seus relatórios chegam como issues no GitHub e guiam as
correções e as próximas versões.
