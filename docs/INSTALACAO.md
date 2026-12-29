# Instalação e uso do AntennaLab

> Para o passo a passo de quem vai testar com o MINI60S físico em celular ou tablet,
> use o [`GUIA-PROPRIETARIO-MINI60S.md`](GUIA-PROPRIETARIO-MINI60S.md).
> Este documento é a referência técnica de instalação e uso.

## Instalar o APK (Android 8+, celular ou tablet)

1. Copie o APK para o aparelho (cabo, nuvem ou download da GitHub Release).
   - Release assinado: `antennalab-<versão>.apk` (pacote `br.org.antennalab`).
   - Debug para testes: `app-debug.apk` (pacote `br.org.antennalab.debug`, pode ficar lado a lado).
2. Abra o arquivo no gerenciador de arquivos do aparelho. O Android vai pedir
   permissão "Instalar aplicativos desconhecidos" para o gerenciador de arquivos;
   permita e confirme.
3. Abra o AntennaLab. A tela inicial mostra os menus: Conexão, Assistente de conexão,
   Varredura, Assistente de calibração, Resultados, Marcadores, Histórico, Ferramentas,
   Diagnóstico, Atualização e Configurações.

Obs.: no POCO F2 Pro (MIUI), se a instalação for bloqueada, desative temporariamente
"Otimização MIUI" em Opções do desenvolvedor ou instale via `adb install`.

## TalkBack

- Todos os botões têm texto visível e os títulos são marcados como cabeçalhos.
- Campos têm rótulo associado (`labelFor`); mensagens de estado usam região "live".
- Alvos de toque têm altura mínima de 48 dp.
- O modo de simulação é sempre anunciado por extenso ("SIMULAÇÃO — os dados NÃO vêm do equipamento físico").
- A revisão manual com TalkBack ligado no aparelho é recomendada.

## Assistentes de conexão e de calibração

- **Assistente de conexão:** guia o modo PC Link, o cabo OTG, a escolha do
  dispositivo, a permissão USB e a confirmação; em falhas mostra a orientação
  prática e permite registrar o problema no diagnóstico. Também permite usar o
  simulador. Detalhes em [`ASSISTENTES.md`](ASSISTENTES.md).
- **Assistente de calibração:** o app **não calibra** o MINI60S pelo protocolo PC
  Link. O assistente orienta o procedimento manual no menu do aparelho (cargas de
  50 Ω, 150 Ω e 274 Ω; siga o LCD) e oferece uma conferência aproximada com carga
  de 50 Ω (ROE até 1.20 e R entre 45 e 55 Ω). Detalhes em [`ASSISTENTES.md`](ASSISTENTES.md).

## Usar o simulador (sem hardware)

1. Conexão → "Conectar simulador (sem hardware)", ou Assistente de conexão →
   "Usar o simulador (sem hardware)".
2. Varredura → conferir 7.0 a 7.3 MHz, passo 25 kHz → "Iniciar varredura".
3. Resultados → análise, marcadores e exportação; Histórico → medições salvas.
4. O simulador usa o mesmo driver do MINI60S e serve para testar o aplicativo.
   **Dados simulados não comprovam o funcionamento com o equipamento físico.**

## Usar o MINI60S (quando o hardware estiver disponível)

1. Ligue o MINI60S e coloque-o em **PC Link** manualmente:
   pressione SET até aparecer `PC Link`, depois DOWN. O LCD deve mostrar `Waiting Link`.
2. Conecte o MINI60S ao celular com cabo/adaptador OTG compatível. O app aceita
   conversores seriais FTDI, CH340, CP210x, PL2303 e CDC-ACM; o chip encontrado
   aparece na tela e no diagnóstico.
3. Conexão → "Atualizar lista de dispositivos USB" → toque no botão do dispositivo
   → confirme a permissão USB do Android.
4. O app identifica o banner do SARK100/MINI60S (57600 8N1), faz varredura por faixa
   e passo (`scan início fim passo`), medição pontual (`freq`/`imp`) e comandos de teste.
5. O MINI60S não informa sinal da reatância, S11 complexo, S21, bateria nem cartão SD,
   e o protocolo não tem comando de calibração; o app mostra apenas o que o protocolo
   fornece. Para calibrar, use o menu do próprio aparelho com o assistente de calibração
   como guia.

## Limites do protocolo

- Faixa 1–60 MHz; a varredura do aparelho não inclui a frequência final.
- `X` (reatância) vem em módulo, sem sinal.
- A varredura é lenta (cerca de 1 s por ponto); interromper no app pode deixar o
  aparelho terminar internamente.
- Nota: o funcionamento com o MINI60S físico ainda não foi testado nesta fase.
