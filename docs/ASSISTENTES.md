# Assistentes do AntennaLab

A versão 0.3.0 inclui dois assistentes passo a passo, acessíveis para TalkBack:

- **Assistente de conexão** — orienta o usuário a colocar o MINI60S em PC Link,
  conectar o cabo com adaptador OTG, escolher o dispositivo USB, permitir o
  acesso e confirmar a conexão. Em caso de falha, mostra o motivo provável, o
  que verificar e permite registrar o problema no diagnóstico.
- **Assistente de calibração** — orienta o procedimento de calibração feito no
  menu do próprio MINI60S, lembra quais cargas de referência são necessárias
  (50 Ω, 150 Ω e 274 Ω; alguns aparelhos mostram 275 Ω) e oferece uma conferência
  opcional com carga de 50 Ω usando o aplicativo.

Ambos ficam na tela inicial, em botões próprios (`Assistente de conexão` e
`Assistente de calibração`), e também podem ser abertos a partir de outras
telas. O botão **Usar o simulador (sem hardware)** aparece no assistente de
conexão para testar o aplicativo sem o aparelho físico.

## Assistente de conexão — 5 passos

1. **Coloque o MINI60S no modo PC Link.** Ligue o aparelho; pressione SET até
   o LCD mostrar `PC Link`; pressione DOWN até aparecer `Waiting Link`. O
   aplicativo não entra em PC Link sozinho. Há uma ajuda para quem não encontra
   a opção no LCD.
2. **Conecte o cabo ao celular ou tablet.** Adaptador OTG (+ cabo USB do
   MINI60S). A tela informa se o aparelho declara suporte a USB Host (OTG) e
   quais conversores seriais são aceitos (FTDI, CH340, CP210x, PL2303, CDC-ACM).
   Também oferece **Teste de conexão Bluetooth com o analizador** para quem tem
   MINI60S com módulo Bluetooth opcional (pareamento no Android e PC Link
   continuam manuais; veja `docs/BLUETOOTH.md`).
3. **Escolha o dispositivo e permita o acesso USB.** Lista os dispositivos USB
   encontrados com o botão `Conectar: <descrição>`, solicita a permissão do
   Android e mostra a orientação específica se algo falhar. Se não houver
   nenhum dispositivo, mostra uma lista de verificações (adaptador OTG, cabo,
   modo PC Link, outro aparelho com OTG).
4. **Confira a conexão.** Mostra modelo, banner, firmware, VID/PID, chip serial
   e se o modo é físico ou simulação. Se o cabo for removido ou a conexão cair,
   permite voltar e tentar de novo.
5. **Conexão concluída.** Atalhos para Varredura, assistente de calibração,
   Diagnóstico e tela inicial.

Em qualquer falha real de conexão (negada a permissão, driver serial não
reconhecido, tempo esgotado, resposta inesperada, porta USB não abriu), o
assistente mostra a dica correspondente e o botão **Registrar este problema no
diagnóstico**, que guarda um relatório manual com os dispositivos USB presentes
e a orientação mostrada. O envio segue as regras normais do diagnóstico
(sempre ligado a partir da 0.3.2; a prévia e o envio manual continuam na tela Diagnóstico).

## Assistente de calibração — 7 passos

> **Limite importante:** o protocolo PC Link do MINI60S/SARK100 não tem comando
> de calibração. O AntennaLab **não calibra o aparelho pelo aplicativo**. A
> calibração é feita no menu do próprio MINI60S e fica guardada nele. O
> assistente apenas orienta o procedimento e confere o resultado.

1. **Quando calibrar** — primeira vez, leituras suspeitas (por exemplo, ROE alto
   em carga de 50 Ω), atualização de firmware ou mudança grande de temperatura.
2. **Separe as cargas de referência** — 50 Ω, 150 Ω e 274 Ω (o LCD pode mostrar
   275 Ω). Use cargas de calibração ou resistores não indutivos e siga sempre o
   valor que o LCD do seu aparelho pedir, inclusive se pedir aberto/sem carga.
3. **Entre no menu de calibração** — no MINI60S, pressione SET repetidamente até
   `CALIBRATION` (algumas versões mostram `CAL` ou `Calibrate`) e pressione DOWN.
   Há ajuda para quem não encontra o menu.
4. **Siga as cargas pedidas pelo LCD** — conecte a carga indicada na saída de
   antena, pressione DOWN, aguarde a próxima e repita até `Done`/`OK`. Há uma
   ajuda com o que fazer se aparecer erro.
5. **Saia do menu e teste** — saia com UP (se preciso), retire a carga de
   calibração, reconecte a antena ou uma carga de 50 Ω e volte ao PC Link
   (SET → PC Link → DOWN) para usar o app.
6. **Conferência opcional com carga de 50 Ω** — mede um ponto no aplicativo
   (`freq` + `imp`) na frequência escolhida. Critério de referência aproximado:
   ROE até 1.20 e resistência entre 45 e 55 Ω. Mostra ROE, R, |X| e |Z|; o
   MINI60S só informa o módulo da reatância. É uma verificação aproximada, não
   substitui a calibração do fabricante. O resultado pode ser registrado como
   relatório manual no diagnóstico.
7. **Calibração concluída** — resumo lembrando que a calibração fica no
   aparelho e que o app não a altera.

## Testes

- JVM (`AssistantUnitTest`): navegação dos passos, dicas de falha, critérios de
  aceitação/reprovação da carga de 50 Ω (limites 1.20 e 45–55 Ω).
- Instrumentados (`AssistantUiTest`, emulador): fluxo do assistente de conexão
  até a conexão pelo simulador; fluxo do assistente de calibração com o aviso
  de que o app não calibra; conferência com carga de 50 Ω no simulador e
  registro no diagnóstico.
- `AccessibilityUiTest` inclui as duas telas novas: rótulos e alvos ≥ 48 dp.

**Ainda não testado com o MINI60S físico:** o procedimento de calibração no
menu do aparelho e a conferência com carga real de 50 Ω. Isso depende do
proprietário do equipamento (`GUIA-PROPRIETARIO-MINI60S.md`).
