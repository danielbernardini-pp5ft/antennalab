# AntennaLab — Relatório Técnico da Fase 1

**Projeto:** AntennaLab — RF & Antenna Analyzer
**Equipamento inicial:** MINI60S HF Antenna Analyzer (1–60 MHz)
**Plataforma inicial:** Android
**Data:** 28/12/2026
**Fase:** 1 — Auditoria, pesquisa técnica e proposta de arquitetura
**Situação:** aguardando aprovação para iniciar a Fase 2. Nenhuma funcionalidade foi implementada.

---

## 1. Resumo executivo

1. O projeto anterior (VNA Acessível) foi auditado nas duas versões locais: Windows (Python/wxPython) e Android (Kotlin/Views). Nenhum arquivo dos dois foi alterado.
2. O MINI60S é um clone/derivado chinês do SARK100 (EA4FRB). O protocolo PC Link do SARK100 está documentado no manual oficial e no código-fonte do firmware (GPL-3.0). Esse protocolo foi confirmado em campo em um MINI60S real por um relato público de 2019.
3. O protocolo é ASCII simples a 57.600 baud, 8N1, com os comandos `scan`, `imp`, `freq`, `on`, `off`, `raw` e `scanr`. A resposta é texto por linha. Não existe comando de identificação, calibração, bateria, cartão SD, S21 nem contagem de pontos.
4. Limitações importantes do hardware/protocolo: a varredura é definida por **frequência inicial, final e passo** (não por quantidade de pontos); a ROE tem 2 casas; R, X e Z são inteiros em ohms; **X é sempre positivo (módulo)** — não é possível saber pelo protocolo se a reatância é capacitiva ou indutiva; a varredura é lenta (cerca de 0,1 a 0,15 s por ponto).
5. A comunicação USB depende de o usuário colocar o aparelho manualmente em **PC Link** (SET → PC Link → DOWN). O aplicativo não consegue fazer isso pelo cabo.
6. Não há dados suficientes para afirmar qual chip USB-serial está no aparelho do usuário (FTDI, clone FTDI, CH340, CP2102 ou PL2303). Isso será identificado no primeiro uso real e registrado pelo módulo de Diagnóstico.
7. A arquitetura proposta é um projeto Android novo em Kotlin, multi-módulo, com driver do MINI60S separado da interface, simulador de protocolo separado, módulo de Diagnóstico com envio via serviço seguro (sem token no APK), atualização por GitHub Releases e automação por GitHub Actions.
8. Todas as funcionalidades não suportadas pelo MINI60S (S21, calibração pelo app, slots, bateria do aparelho, cartão SD, Touchstone) ficam fora do escopo da v1 e são ocultadas por um objeto de capacidades do dispositivo.

**Conclusão:** existe base documental e de implementações públicas suficiente para planejar e construir o driver e o simulador sem o equipamento físico. A confirmação no hardware do usuário fica para a Fase 7, por meio dos relatórios de diagnóstico gerados pelo próprio aplicativo.

---

## 2. Auditoria dos projetos anteriores

Os dois projetos foram apenas lidos. `git status` de ambos está limpo.

| Projeto | Caminho local | Estado |
|---|---|---|
| VNA Acessível (Windows) | `C:\Users\Daniel\Documents\vna-acessivel` | Limpo. Commit atual `aec7f17` (versão 0.3.0). O prompt citava 0.2.2 (`c0c4642`): o repositório local recebeu depois o commit 0.3.0 com assistente de calibração, bateria, métricas avançadas e cartão SD. |
| VNA Acessível (Android) | `C:\Users\Daniel\Documents\vna-acessivel-android` | Limpo. Commit `a38e407` (versão 0.4.3, versionCode 6). |

### 2.1. Arquitetura — Windows (Python 3.13, wxPython, pyserial)

| Camada | Módulos | Papel |
|---|---|---|
| Domínio | `domain/models.py`, `calculations.py`, `formatting.py`, `frequency_profiles.py` | Modelos (Medição, Ponto, Configuração de varredura, Marcador, Info do dispositivo), cálculos de ROE/impedância/S11, formatação em texto acessível, perfis de faixa (FM, radioamador). |
| Dispositivo | `devices/base.py`, `nanovna_h4.py`, `transports/serial_transport.py`, `fake_transport.py` | Interfaces `Transport`/`Device`, driver NanoVNA, transporte serial e simulador. |
| Aplicação | `application/controller.py`, `analysis.py`, `calibration_assistant.py`, `export_service.py` | Orquestração, análise de antena, assistente de calibração, exportação CSV/TXT/S1P. |
| Persistência | `persistence/storage.py` | JSON de medição (schema 1) e configurações. |
| Apresentação | `ui/main_frame.py`, `ui/panels/*`, `ui/calibration_wizard_dialog.py`, `ui/sd_card_dialog.py` | 10 abas + diálogos, acessível para NVDA. |
| Serviços | `diagnostics.py`, `updater.py`, `main.py` | Diagnóstico somente leitura, atualização via GitHub Releases (NSIS), entrada. |

O protocolo do NanoVNA-H4 (ASCII, `scan`, `info`, `version`, `cal ...`, `save/recall`, prompt `ch>`) **não se aplica ao MINI60S**.

### 2.2. Arquitetura — Android (Kotlin, Views, Material 3, minSdk 26, targetSdk 34)

Módulo único `app`, pacote `br.org.vnaacessivel`, cerca de 7.085 linhas em Kotlin, 71+ testes unitários e 14 instrumentados.

| Camada | Arquivos principais | Papel |
|---|---|---|
| Domínio | `domain/Models.kt`, `Calculations.kt`, `Complex.kt`, `Formatting.kt`, `FrequencyProfiles.kt` | Modelos, cálculos, formatação em português. |
| Dispositivo | `device/Transport.kt`, `UsbCdcTransport.kt`, `NanoVna.kt`, `SimulatedTransport.kt` | Interfaces `Transport`/`Device`, transporte USB CDC ACM próprio (sem biblioteca externa), driver NanoVNA, simulador. |
| Aplicação | `application/Controller.kt`, `Analysis.kt`, `CalibrationAssistant.kt`, `ExportService.kt` | Controle de fluxo, análise, assistente de calibração, exportação. |
| Dados | `data/Storage.kt`, `SettingsStore.kt`, `CalibrationSlotStore.kt`, `CalibrationSlotCodec.kt` | JSON de medição, configurações, registro de slots. |
| Interface | `ui/*Activity.kt`, `UiHelpers.kt`, `res/layout/*.xml` | Telas: Conexão, Varredura, Calibração, Assistente, Medições, Marcadores, Histórico, Ferramentas, Cartão SD, Configurações, Atualização. |
| Diagnóstico/Atualização | `updater/UpdateManager.kt`, `UpdateManifest.kt`, `UpdateJobService.kt`, `UpdateScheduler.kt`, `UpdateActivity.kt` | Manifesto JSON em GitHub Releases, verificação por SHA-256, agendamento, instalação pelo instalador do Android. |

Padrões aproveitáveis: separação Interface → Controlador → Dispositivo → Transporte; interface `Transport` com leitura por marcador e leitura de bytes exatos; simulador como transporte separado; objetos `DeviceCapabilities`; textos em português com `Locale.US` nos números; telas com rolagem e adaptação a tablet; anúncios de acessibilidade por `announceForAccessibility`; atualização por manifesto com SHA-256.

### 2.3. O que aproveitar, adaptar e descartar no AntennaLab

| Componente anterior | Destino no AntennaLab | Motivo |
|---|---|---|
| Modelo de camadas e interfaces `Transport`/`Device` | Aproveitar (redesenhar) | Independência entre interface e driver; permite novo analisador sem reconstruir o app. |
| Cálculos de RF (ROE, perda de retorno, impedância, análise de faixa) | Aproveitar como referência e reimplementar | O MINI60S fornece ROE, R, X e Z prontos; não fornece S11 complexo. Fórmulas documentadas na seção 6. |
| Formatação em texto acessível, `Locale.US` | Aproveitar | Mesmo padrão de saída estável para testes e leitura de TalkBack. |
| Padrão de telas acessíveis (Views nativas, rótulos, anúncios, diálogos padrão) | Aproveitar | Validado no projeto anterior. |
| Simulador como transporte separado | Aproveitar e ampliar | Precisa reproduzir falhas, atraso, desconexão e dados corrompidos. |
| Exportação CSV/TXT/JSON e armazenamento | Aproveitar a estrutura, com schema novo | O esquema de dados do MINI60S é diferente (sem S11). |
| Atualizador por manifesto + SHA-256 | Aproveitar e evoluir | Adicionar tamanho do arquivo, notas, verificação de assinatura e bloqueio de versão inferior. |
| Protocolo NanoVNA (`scan`, `info`, `cal`, `ch>`) | Descartar | Incompatível com o MINI60S. |
| Calibração, slots, S21, bateria do aparelho, cartão SD, Touchstone S1P | Fora da v1 do AntennaLab | O MINI60S não oferece esses recursos pelo protocolo. |
| `UsbCdcTransport` (USB CDC ACM puro) | Substituir por transporte USB-serial com suporte a FTDI/CH340/CP210x/PL2303/CDC | O chip do MINI60S é um conversor USB-UART, não CDC nativo; a biblioteca `usb-serial-for-android` (MIT) cobre os chips possíveis. |
| UI wxPython / PyInstaller / NSIS | Não se aplica | Windows apenas. |

---

## 3. Investigação técnica do MINI60S

### 3.1. Relação com o SARK100

| Informação | Grau | Observação |
|---|---|---|
| MINI60/MINI60S é um derivado do SARK100 (EA4FRB) | Confirmado por documentação e por implementações | Manual oficial do SARK100, firmware-fonte, relato de uso em MINI60S (2019) e clientes públicos (Open60, WinPCC). |
| O protocolo PC Link do SARK100 funciona igual no MINI60S | Confirmado em implementação (evidência forte) | Relato de 2019 mostra comando `scan` e resposta `Start/…/End` em um MINI60S, com PC Link e 57.600 baud. |
| O hardware do MINI60S difere do SARK100 original | Confirmado por relato técnico | Fórum URE (2020): MINI60S usa **Si5351** no lugar do AD9851, AD8008 no refletômetro e tem variações (“Error VF Level”). Várias versões de placa existem. |
| Todas as unidades MINI60S têm o mesmo firmware/protocolo | **Não confirmado — hipótese** | O prompt já alerta. Há relatos de versões de hardware e módulo Bluetooth opcional. |

### 3.2. Hardware e interface USB

| Item | Estado | Detalhe e fonte |
|---|---|---|
| Faixa | Confirmado | 1 a 60 MHz. Manual SARK100 e ficha do MINI60S. |
| Arquitetura | Confirmado (SARK100) | DDS + microcontrolador + refletômetro + detector; 2×16 LCD; buzzer. No MINI60S: Si5351 no lugar do AD9851. |
| Conector USB | Confirmado | USB **mini-B** no MINI60/MINI60S (não micro-B, não USB-C). Requer cabo mini-B. |
| Chip USB-serial | **Depende do equipamento físico** | Manual do SARK100: FTDI FT232RL (VID `0403`, PID `6001`). Revisão de usuário no eHam cita “clone FTDI” em MINI60. Outras unidades podem usar CH340 (`1a86:7523`), CP2102 (`10c4:ea60`) ou PL2303 (`067b:2303`). **Não há confirmação para a unidade do usuário.** |
| Comunicação USB para PC | Confirmado em MINI60S | Relato de 2019 usou USB direto no MINI60S com PC Link. Uma ficha comercial antiga diz “USB só para carga”: existem versões diferentes. No aparelho do usuário o cabo USB deve servir para PC Link; confirmar no teste físico. |
| Parâmetros seriais | Confirmado (documentação e uso) | 57.600 baud, 8 bits, sem paridade, 1 stop bit, sem controle de fluxo. |
| Alimentação | Confirmado | Bateria interna Li-ion; entrada DC 12–14 V (jaque 1,2 mm); USB também carrega. O aparelho precisa estar ligado para o PC Link. |
| Bluetooth (em unidades com módulo, HC-06/BC04) | Confirmado por relato | Usa o mesmo UART a 57.600 baud (AT+BAUD7). É alternativa futura de transporte dentro do mesmo protocolo. |

### 3.3. Protocolo PC Link — confirmado em documentação e firmware

Fontes primárias: Manual do SARK100 v0.5 (Appendix I) e código `pclink.c` do firmware (GPL-3.0).

**Entrada no modo PC Link (no aparelho, manual):** pressionar **SET** até aparecer **PC Link**, depois **DOWN** para confirmar. O LCD mostra “Waiting Link”. O usuário faz isso no aparelho; o aplicativo não tem comando para isso.

**Ao entrar no PC Link**, o aparelho envia:
```
<CR><LF>SARK SWR Analyzer V05<CR><LF>
<CR><LF>>>
```
(Nome do produto + " SWR Analyzer " + versão no firmware original. O texto exato do MINI60S precisa ser capturado no teste físico.)

**Formato dos comandos:** texto ASCII em minúsculas, terminado em CR+LF (`\r\n`). Resposta termina com prompt `\r\n>>` para a maioria dos comandos; `scan` envia `Start`, linhas de dados e `End`.

| Comando | Argumentos | Resposta | Efeito |
|---|---|---|---|
| `on` | — | `OK` ou `Error: freq not set` | Liga o DDS na última frequência definida. |
| `off` | — | `OK` | Desliga o DDS. |
| `freq <Hz>` | Frequência em Hz | `OK` ou `Error: invalid freq` | Ajusta DDS e ganho da faixa. |
| `imp` | — | `{SWR},{R},{X},{Z}` (ex.: `1.27,57,0,58`) | Mede uma vez e retorna os valores. |
| `raw` | — | `{Vf},{Vr},{Vz},{Va}` | Tensões brutas da ponte. |
| `scan <inicio> <fim> <passo>` | Hz, Hz, Hz | `Start` + uma linha `SWR,R,X,Z` por ponto + `End` | Varredura sequencial. |
| `scanr <inicio> <fim> <passo>` | Hz, Hz, Hz | `Start` + linhas `Vf,Vr,Vz,Va` + `End` | Varredura com tensões brutas. |
| outro texto | — | `Command <texto> not found` | — |

**Erros conhecidos:** `Error: expected freq val`, `Error: expected step val`, `Error: invalid freq`, `Error: freq not set`, `Command <...> not found`.

**Regras observadas no firmware-fonte:**
- O `scan` executa enquanto `frequencia < fim` — ou seja, o limite final é **exclusivo**. A quantidade de pontos é `ceil((fim − início)/passo)`. O protocolo **não tem campo de quantidade de pontos**.
- O valor `passo` deve ser maior que zero; `passo = 0` causaria laço infinito no firmware. O aplicativo vai validar antes de enviar.
- O aparelho valida início, fim e cada frequência com `GetBand` (faixa 1–60 MHz); fora disso retorna `Error: invalid freq`.
- Tempo por ponto: 10 ms de espera + troca de faixa (50 ms) nas fronteiras de banda + o tempo de medição. No relato real: 1.141 pontos (1,5–30 MHz, passo 25 kHz) em 2 min 30 s → cerca de **0,13 s por ponto**.
- O firmware de referência **não tem** comandos de versão, identificação, calibração, bateria, memória ou cartão SD. Calibração do SARK100 é feita pelo menu do próprio aparelho (com resistor padrão), não pelo PC.
- `scan` não responde ao prompt `>>` de forma diferente; `Start` e `End` delimitam a varredura. Pode haver eco dos caracteres enviados (depende do firmware/UART).

**Formato numérico (confirmado no firmware-fonte):**
- SWR inteiro em centésimos, impresso com ponto após o primeiro dígito: `127` → `1.27`; `999` → `9.99` (valor máximo; existe string de overflow `9.99`).
- R, X, Z: inteiros em ohms, sem sinal.
- **X = √(Z² − R²), sem sinal.** O firmware original não informa se a reatância é capacitiva ou indutiva. O aparelho só mostra C ou L conforme o modo de exibição selecionado manualmente.
- Z é limitado a 2000 Ω pelo firmware.
- Frequências são inferidas: `f(i) = início + i × passo`. A linha de dados **não** contém a frequência.

### 3.4. Implementações públicas existentes

| Projeto | Licença | Uso | Aproveitamento |
|---|---|---|---|
| EA4FRB/sark100-firmware | GPL-3.0 | Código do firmware original (PSoC). Fonte primária do protocolo. | Referência de comportamento; não copiar código sem cumprir GPL. |
| Manual SARK100 v0.5 | Documentação | Appendix I com todos os comandos. | Fonte primária. |
| eax.me (2019) | Relato | Uso real em MINI60S com PC Link e Python. | Evidência de que o protocolo funciona no MINI60S; formato de resposta real. |
| ishmal/open60 | Apache-2.0 | App Android (Cordova) via Bluetooth para Mini60. | Envia `scan início fim passo\r\n`; interpreta `Start`, linhas de 4 valores, `End`. |
| coolacid/SARK100 | GPL-3.0 | Biblioteca Python para SARK100. | Confirma `scan` e campos SWR/R/X/Z. |
| coddingtonbear/sark-100-antenna-analyzer | Software Qt (Linux/OSX) | Cliente para SARK100/Mini60. | Referência de fluxo de conexão e leitura. |
| WinPCC-Sark100-Mini60 (DH1KLM) | Software do fabricante | Cliente Windows citado nos manuais do MINI60S. | Comportamento esperado do PC Link. |
| JTMobileTech “Mini60S Analyzer” | App Android | Cliente Bluetooth (requer PC Link e pareamento PIN 1234). | Fluxo de conexão em modo PC Link. |

Nenhum código será copiado de projetos GPL. O código do AntennaLab será próprio, usando apenas o protocolo documentado (interface pública) e o comportamento observado.

### 3.5. Hipóteses técnicas (a confirmar)

1. A unidade do usuário aceita os comandos `scan`, `imp`, `freq` com a mesma sintaxe e a mesma resposta.
2. O texto de boas-vindas e o prompt são iguais ou equivalentes aos do SARK100.
3. O tempo por ponto fica entre 0,1 e 0,2 s; a um passo de 25 kHz em 1–60 MHz, uma varredura completa levaria cerca de 4,5 minutos (estimativa).
4. O aparelho não aceita X com sinal; não há leitura de S11 complexo nem S21.
5. A unidade tem apenas o protocolo PC Link; não existem comandos extras de diagnóstico/bateria/versão. (Se existirem, podem ser descobertos por captura no teste físico, sem enviar comandos desconhecidos.)
6. O modo PC Link permanece ativo enquanto o aparelho estiver ligado; o botão UP ou o timeout podem encerrá-lo. (Confirmar.)
7. O OTG do POCO F2 Pro alimenta o conversor USB do MINI60S sem problema; o consumo de carga da bateria pelo aparelho é baixo.

### 3.6. Dados que só podem ser obtidos no equipamento físico

Estes itens serão coletados na Fase 7 pelo módulo de Diagnóstico e por uma tela de captura de protocolo (somente leitura):

- VID/PID, fabricante, produto e classe USB da unidade.
- Chip USB-serial e baud efetivo (confirmar 57.600).
- Texto de boas-vindas real e presença de eco nos comandos.
- Resposta real a `imp` (comportamento sem `freq` antes).
- Faixa aceita (início mínimo/máximo), limite de passo, comportamento de `scan` na borda final.
- Se a varredura pode ser interrompida e como o aparelho se comporta ao fechar a porta USB no meio.
- Se a potência do OTG do celular é suficiente e se o aparelho carrega/suporta carga simultânea ao uso.
- Se existe módulo Bluetooth na unidade (e qual firmware).

---

## 4. Comunicação USB OTG (Android + POCO F2 Pro)

### 4.1. Enquadramento físico

- O MINI60S é periférico USB (conector mini-B). O celular precisa ser **host**: usar adaptador OTG (USB-C fêmea para USB-A fêmea) + cabo USB-A macho para mini-B macho.
- O POCO F2 Pro (Android 12, MIUI 14) tem uma única porta USB-C. Quando o MINI60S estiver conectado, o ADB deve ser **sem fio** para continuar a depuração. Isso já foi usado no projeto anterior.
- O aparelho precisa estar ligado e em PC Link. A alimentação do MINI60S é pela bateria interna ou entrada 12–14 V; o USB pode fornecer corrente ao conversor/carga.

### 4.2. Estratégia USB no Android

- Usar `UsbManager` (API host), permissão com `PendingIntent` (mutável, obrigatório no Android 12+) e `BroadcastReceiver` para `ACTION_USB_DEVICE_ATTACHED/DETACHED` e permissão.
- Biblioteca **`usb-serial-for-android`** (MIT, mantida; suporta FTDI, CH340/CH341, CP210x, PL2303, CDC-ACM e detecção por descritor de interface). Isso cobre todos os chips possíveis sem saber a VID/PID de antemão.
- Fluxo: enumerar dispositivos → mostrar dados de cada um na tela de Diagnóstico → o usuário escolhe/confirma → solicitar permissão → abrir porta 57.600 8N1 → limpar buffer → ler banner com timeout → enviar `imp` (somente leitura) como teste de protocolo → só então declarar “conectado e identificado”.
- Não filtrar cegamente por VID/PID (para não recusar o chip do aparelho do usuário); classificar por perfil serial (qualquer dispositivo reconhecido pela biblioteca) e mostrar o VID/PID. Guardar o dispositivo preferido nas configurações após a primeira conexão válida.
- Se a biblioteca falhar em abrir, capturar o erro detalhado (etapa, endpoint, exceção) no relatório de diagnóstico.
- Reconexão: ao detectar `ACTION_USB_DEVICE_DETACHED` ou falha de I/O, marcar desconectado, parar a recepção, descartar a varredura parcial (ou conservar marcada como incompleta) e permitir reconectar sem reiniciar o app.
- Segurança: o driver só envia comandos documentados (`scan`, `imp`; `freq`/`on`/`off` somente por ação explícita do usuário e com finalidade clara). Nunca enviar comandos desconhecidos. Não há gravação de firmware nem alteração de parâmetros persistentes.
- Permissões Android: `android.hardware.usb.host` (opcional), `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS` (Android 13+), `RECEIVE_BOOT_COMPLETED` (agendamento de atualização). Nenhuma permissão de armazenamento: exportação via SAF (o seletor de arquivos do Android).

---

## 5. Capacidades do MINI60S e o que o AntennaLab pode mostrar

| Grandeza | Origem | Situação |
|---|---|---|
| Frequência | Calculada (`início + i × passo`) | Disponível |
| ROE (SWR) | Medida pelo aparelho (2 casas, máx. 9,99) | Disponível |
| Resistência R | Medida pelo aparelho (ohms inteiros) | Disponível |
| Reatância \|X\| | Medida pelo aparelho (módulo, ohms inteiros) | Disponível **sem sinal** |
| Impedância \|Z\| | Medida pelo aparelho (ohms inteiros, máx. 2000) | Disponível |
| Módulo do coeficiente de reflexão e perda de retorno | Calculados a partir da ROE | Disponível (calculado) |
| Impedância complexa R ± jX | Depende do sinal de X | **Indisponível**: mostrar R e \|X\| separadamente, sem sinal e sem ângulo/fase |
| Frequência de ressonância | Menor ROE observada (busca nos pontos) | Disponível como estimativa (limite = passo) |
| Largura de banda (ROE ≤ limite) | Região contínua em torno da ressonância | Disponível como estimativa (limite = passo) |
| Fator Q | Frequência / largura de banda | Indisponível com segurança em X de sinal desconhecido e passo grosso; pode ser exibido apenas como “estimativa grosseira” ou omitido |
| S11 complexo, S21, fase, atraso de grupo | — | Indisponível |
| Calibração do aparelho pelo app | — | Indisponível (menu do aparelho) |
| Bateria do aparelho | — | Indisponível (não há comando documentado) |
| Cartão SD / slots | — | Indisponível |

O objeto `DeviceCapabilities` do driver define exatamente esses limites. A interface esconde o que não é suportado. Nenhuma grandeza derivada será apresentada como medida pelo equipamento.

---

## 6. Fórmulas propostas (documentadas)

Todas as fórmulas de grandeza derivada serão marcadas na interface com “[calculado]”.

1. ROE: fornecida pelo equipamento.
2. Módulo do coeficiente de reflexão: `|Γ| = (ROE − 1) / (ROE + 1)`.
3. Perda de retorno: `RL(dB) = −20 · log10(|Γ|)`. Quando `|Γ| = 0` (ROE = 1,00), tratar como infinito.
4. Perda por descasamento: `ML(dB) = −10 · log10(1 − |Γ|²)`.
5. Impedância: `|Z|` fornecido; `R` fornecido; `X = |X|` fornecido (magnitude). Conferência opcional: `|Z| ≈ √(R² + X²)` — diferença esperada por arredondamento inteiro.
6. Frequência de ressonância estimada: frequência do ponto com menor ROE; em empate, o primeiro ponto da região mínima.
7. Largura de banda: intervalo contínuo `[f_a, f_b]` de pontos com `ROE ≤ limite` (padrão 2,0:1) que contém a ressonância. Avisar se a faixa tocar o início ou o fim da varredura (“largura limitada pela faixa medida”).
8. Resolução: advertir que a precisão é limitada pelo passo (ex.: passo 25 kHz → ressonância conhecida com ±25 kHz).
9. Ferramentas (calculadoras, todas marcadas como calculadas, com `50 Ω`): comprimento de onda `λ = c / f`; dipolo de meia onda `L = 0,95 · λ/2` (fator de velocidade 0,95 configurável); vertical de quarto de onda `L = 0,95 · λ/4`; radiais aproximadamente iguais; conversão de unidades (Hz/kHz/MHz, m/cm, pF/nF, µH/mH, dB/vezes); ROE a partir de R e X com 50 Ω: `Γ = ((R + jX) − 50) / ((R + jX) + 50)`, `ROE = (1 + |Γ|)/(1 − |Γ|)` (a calculadora aceita X com sinal porque o valor é digitado pelo usuário).

---

## 7. Arquitetura proposta

### 7.1. Princípios

- Aplicativo Android nativo em Kotlin, Views + Material 3, `minSdk 26`, `targetSdk 34`, `applicationId br.org.antennalab`. Mantém continuidade com o projeto anterior e árvore de acessibilidade previsível para TalkBack.
- Multi-módulo Gradle para separar domínio, protocolo, dispositivos, transporte, diagnóstico, atualização e interface. Módulos de domínio/protocolo/simulador são Kotlin/JVM puro (testes unitários rápidos, sem Android).
- O driver do MINI60S não conhece a interface. A interface não conhece o protocolo.
- Um objeto de capacidades por dispositivo decide o que aparece na interface.
- Simulador separado, sempre rotulado como simulação.
- Todo log relevante vai para o módulo de Diagnóstico, com filtro de privacidade.

### 7.2. Diagrama de camadas

```
┌──────────────────────────── app (UI, navegação, acessibilidade) ───────────────────────────┐
│  Conexão · Varredura · Resultados · Marcadores · Histórico · Ferramentas · Diagnóstico ·   │
│  Configurações · Atualização                                                               │
└───────────────────────────────────────┬────────────────────────────────────────────────────┘
                                        │
┌───────────────────────────────────────▼────────────────────────────────────────────────────┐
│  application (casos de uso): ConnectionController, SweepManager, MarkerService, Analysis,  │
│  HistoryService, ExportService, ToolCalculators                                            │
└───────┬────────────────────┬──────────────────────────┬──────────────────────┬─────────────┘
        │                    │                          │                      │
┌───────▼──────┐   ┌─────────▼─────────┐   ┌────────────▼─────────┐  ┌─────────▼──────────┐
│ core/domain  │   │ device/api        │   │ diagnostics          │  │ updater            │
│ modelos,     │   │ Transport,        │   │ meldet, fila, filtro │  │ manifesto, SHA-256,│
│ cálculos     │   │ Analyzer,         │   │ privacidade, envio   │  │ download, instalar │
│ (puro)       │   │ Capabilities      │   │                      │  │                    │
└──────────────┘   └───┬─────────┬─────┘   └──────────────────────┘  └────────────────────┘
                       │         │
          ┌────────────▼───┐  ┌──▼─────────────────┐
          │ device/sark100 │  │ device/simulator   │
          │ driver MINI60S │  │ simulador SARK100  │
          └────────┬───────┘  └────────────────────┘
                   │
          ┌────────▼────────┐
          │ transport/usb   │  USB host + usb-serial-for-android (FTDI, CH340, CP210x, PL2303, CDC)
          └─────────────────┘
```

Fluxo de dados de uma varredura:
`UI → SweepManager → Analyzer.scan(SweepRequest) → Sark100Driver → Transport (USB/simulador) → parser linha a linha → SweepPoint → estado/resultado → UI/Histórico/Diagnóstico`.

### 7.3. Interfaces principais (proposta)

```kotlin
interface Transport {
    val isOpen: Boolean
    fun open(config: TransportConfig)          // baud, 8N1
    fun close()
    fun write(bytes: ByteArray)
    fun readLine(timeoutMs: Long): String?      // devolve null em timeout
    fun drain()
    fun readBanner(timeoutMs: Long): String
}

interface Analyzer {
    val capabilities: DeviceCapabilities
    suspend fun identify(): DeviceIdentity       // banner + teste de protocolo (somente leitura)
    suspend fun measureAt(freqHz: Long): SinglePoint   // freq + imp (ação explícita)
    suspend fun scan(request: SweepRequest,
                      onPoint: (SweepPoint) -> Unit,
                      shouldCancel: () -> Boolean): SweepResult
    fun close()
}

data class SweepRequest(val startHz: Long, val endHz: Long, val stepHz: Long)
data class SweepPoint(val index: Int, val frequencyHz: Long, val swr: Double,
                      val resistanceOhm: Int, val reactanceMagnitudeOhm: Int, val impedanceMagnitudeOhm: Int)
data class DeviceCapabilities(
    val pointCountSweep: Boolean = false,
    val complexReactanceSign: Boolean = false,
    val s21: Boolean = false,
    val calibrationCapable: Boolean = false,
    val battery: Boolean = false,
    val maxFrequencyHz: Long = 60_000_000,
    val minFrequencyHz: Long = 1_000_000,
    val needsManualPcLink: Boolean = true,
    val recommendedBaud: Int = 57_600,
    val maxReasonablePoints: Int = 4000
)
```

Um registro `DeviceRegistry` associa perfis/capacidades a drivers. Para adicionar outro analisador no futuro: novo módulo `device/<novo>` + entrada no registro. Nenhuma mudança na camada de aplicação ou na interface, desde que o novo driver implemente `Analyzer`.

### 7.4. Gerenciamento de varredura (MINI60S)

- Campos: frequência inicial (MHz), frequência final (MHz), passo (kHz). Em vez de “quantidade de pontos”, mostrar a **estimativa de pontos** (`ceil((fim − início)/passo)`) e a **estimativa de tempo** (pontos × 0,13 s, ajustável após o teste físico).
- Validação antes de enviar: 1 MHz ≤ início < fim ≤ 60 MHz; passo > 0; mínimo sugerido 1 kHz; evitar passo que não seja divisor ou que gere mais de 4.000 pontos sem confirmação explícita; evitar frequência final igual à inicial.
- Executar em thread de trabalho; a interface permanece responsiva e anuncia progresso a cada N pontos (por exemplo, a cada 5% ou 20 pontos) com anúncio acessível.
- **Interrupção:** o protocolo não documenta comando de cancelamento. Proposta: parar de receber e fechar a porta (o aparelho pode continuar a varredura até o fim); mostrar aviso claro de que a varredura pode continuar no aparelho até terminar ou até o usuário pressionar UP. Confirmar comportamento no teste físico. Por isso, limitar faixa/passo e avisar o tempo estimado antes de iniciar.
- Resultado parcial: guardado como “incompleta”, com o motivo.
- Validação de cada linha: exatamente 4 campos, ROE decimal com vírgula ou ponto (aceitar os dois), inteiros não negativos; linha malformada → registrar erro de protocolo no Diagnóstico, contar e decidir (padrão: abortar com mensagem clara, para não mascarar dados).
- Frequência de cada ponto: `início + índice × passo`; conferir no hardware se o aparelho inclui ou não o ponto final.

### 7.5. Marcadores, histórico, exportação

- **Marcadores:** criar no ponto atual (frequência mais próxima) e por frequência digitada; excluir; consultar Frequência, ROE, R, |X|, |Z|, perda de retorno; “ir para a ressonância” (menor ROE) e “ir para o mínimo ROE”; navegar entre pontos de interesse (mínimo ROE, regiões sob limite, início/fim de banda).
- **Histórico:** armazenar varredura (dispositivo, banner/firmware informado pelo aparelho ou “não informado”, faixa, passo, pontos, data/hora, observações, origem real/simulada). Consultar, comparar duas medições (ROE lado a lado por frequência mais próxima; resumo de diferenças), adicionar observações.
- **Exportação:** JSON (schema `antennalab.measurement` v1, com `simulated: true/false`), CSV (`;`, UTF-8, cabeçalho Frequencia_Hz;ROE;R_ohm;Reatancia_modulo_ohm;Z_ohm;Perda_retorno_dB;...), TXT (resumo + análise + pontos). Importação dos mesmos formatos.
- **Touchstone S1P:** não será declarado compatível: exigiria S11 complexo (real/imag ou magnitude/fase); o MINI60S não fornece fase. Fica como recurso futuro apenas para dispositivos que forneçam S11 complexo.

### 7.6. Acessibilidade

- Todas as telas em Views nativas com `contentDescription`/`labelFor`; títulos com semântica de cabeçalho; botões com texto visível (sem descrição redundante); mínimo 48 dp de toque.
- Resultados em lista textual focável: Frequência, ROE, Resistência, Reatância (módulo), Impedância, Perda de retorno, e marcação “[calculado]” quando for o caso. O gráfico (opcional, complementar) nunca é a única forma de acesso.
- Anúncios de estado via `announceForAccessibility` / `liveRegion` (conexão, progresso da varredura, erro, conclusão).
- Diálogos padrão do Android com botões claros; foco inicial previsível.
- Instruções de PC Link em texto passo a passo, lidas pelo TalkBack.
- Testes automatizados estruturais (Espresso `AccessibilityChecks`, UIAutomator, ordem de foco, ausência de controles sem nome). A validação prática com TalkBack é a Fase “manual”, ao final.

### 7.7. Estrutura do repositório AntennaLab

```
AntennaLab/
├─ .github/workflows/          ci.yml · instrumented.yml · release.yml
├─ app/                        aplicativo Android (br.org.antennalab)
│  └─ src/main/java/br/org/antennalab/...  (UI, DI, navegação)
├─ core/
│  ├─ domain/                  modelos, cálculos, unidades (Kotlin puro)
│  └─ protocol-sark100/        parser/formador de comandos e respostas (Kotlin puro)
├─ device/
│  ├─ api/                     Transport, Analyzer, Capabilities, erros
│  ├─ sark100/                 driver MINI60S
│  └─ simulator/               simulador SARK100/MINI60S + injeção de falhas
├─ transport/
│  └─ usb-serial/              Android USB host + usb-serial-for-android
├─ feature/
│  ├─ diagnostics/             coleta, relatórios, fila, privacidade, envio
│  ├─ updater/                 manifesto, download, verificação, instalação
│  └─ history/                 armazenamento e exportação/importação
├─ docs/                       relatórios de fase, protocolo, privacidade, instalação
├─ diagnostics/                especificação do relatório e ferramentas de captura
├─ reports/                    relatórios recebidos (quando apropriado, sem dados pessoais)
├─ releases/                   notas e manifesto das versões publicadas
├─ infra/diagnostics-relay/    serviço seguro de recebimento (Cloudflare Worker + GitHub App)
├─ tools/                      scripts de release, geração de vetores do simulador
└─ tests/fixtures/             respostas reais/simuladas de exemplo
```

---

## 8. Módulo de Diagnóstico

### 8.1. Coleta local

- **Aplicativo:** versão, versionCode, data/hora da compilação, versão Android/API, modelo do aparelho, primeira inicialização, última abertura, estado (real/simulado).
- **USB:** lista de dispositivos detectados (VID, PID, nome do fabricante/produto quando disponível, classe, interfaces), permissão concedida/negada, estado da conexão, eventos de conexão/desconexão, erros de abertura/transferência.
- **Protocolo:** comandos enviados (texto), respostas recebidas (texto, truncadas em 2 KB por evento), tempo de resposta, tamanho, erros de interpretação, respostas inesperadas, timeouts, falhas de sincronização, quantidade de pontos recebidos.
- **Erros:** categoria, módulo, descrição, stack trace (quando houver), etapas anteriores (últimos 50 eventos do tipo “pão-crumb”).
- Um buffer circular em memória + arquivo local (JSONL) por sessão. Limite total do armazenamento local (ex.: 20 relatórios / 5 MB), com descarte do mais antigo.

### 8.2. Relatório

```json
{
  "report_id": "uuid",
  "created_at": "ISO-8601",
  "app": {"version_name": "0.1.0", "version_code": 1, "build_date": "ISO-8601"},
  "device": {"model": "...", "android": "12", "manufacturer": "Xiaomi"},
  "category": "usb_connect | usb_permission | protocol_timeout | protocol_response | scan_error | calculation_error | crash | update_error",
  "module": "transport.usb | device.sark100 | feature.diagnostics | ...",
  "description": "...",
  "steps": [{"t_ms": 123, "event": "open_port", "detail": "57600 8N1"}],
  "usb": {"vid": "0403", "pid": "6001", "interface_class": "0xff"},
  "protocol": [{"command": "imp", "response": "1.27,57,0,58", "duration_ms": 210}],
  "stack_trace": "...",
  "simulated": false,
  "fingerprint": "sha256(category+module+normalized_stack+description)"
}
```

### 8.3. Privacidade e consentimento

- O envio automático é **opt-in** (desligado por padrão), com opção “Enviar relatório de diagnóstico” manual e consulta do estado (enviado, aguardando, falhou, número da issue no GitHub).
- Filtro antes de gravar/enviar: remover caminhos com nome de usuário, remover qualquer sequência parecida com token (`gh[pousr]_…`, `Bearer`, chaves), limitar a 64 KB por relatório, não incluir conteúdo de arquivos do usuário, nem contatos, nem localização, nem identificadores de conta. Identificador de instalação é um UUID aleatório gerado localmente (não vinculado à conta Google).
- HTTPS obrigatório em produção.
- Documento `docs/PRIVACIDADE.md` com a política de coleta.

### 8.4. Serviço seguro de recebimento (sem token no APK)

Opção recomendada: **Cloudflare Worker** (plano gratuito) como intermediário, autenticado a um **GitHub App** instalado somente no repositório AntennaLab, com permissão apenas de escrita em Issues e leitura de metadados.

Fluxo:
1. App faz `POST https://<worker-url>/v1/reports` com JSON validado, identificador de instalação aleatório e um nonce/assinatura leve.
2. Worker: valida esquema e tamanho (≤ 64 KB), aplica limite de taxa por IP e por instalação (ex.: 20 relatórios/hora), rejeita campos desconhecidos.
3. Worker gera um token de instalação do GitHub App (válido por 1 h, criado com a chave privada guardada como segredo do Worker) e abre/atualiza uma Issue no repositório com título `[diagnóstico] <categoria> — <descrição curta>`, corpo formatado, etiquetas automáticas (`diagnostico`, `mini60s`, `protocolo`, `android`) e o JSON anexado (ou em bloco recolhido).
4. Agrupa por `fingerprint`: se já existe issue aberta com o mesmo fingerprint, adiciona um comentário com contagem/data em vez de abrir duplicata.
5. Responde ao app: `{ "report_id": "...", "status": "received", "issue_number": 123 }`. O app guarda essa informação localmente.
6. Fila local com tentativas exponenciais (1 min, 5 min, 30 min, 2 h, 12 h) e envio apenas com conectividade; nunca perde o relatório se o servidor estiver fora.

Alternativa mais simples (se preferir não usar GitHub App): o Worker guarda um fine-grained PAT (apenas Issues: read/write neste repositório) como *secret* do Worker. Funciona, porém token de longa duração; o GitHub App é preferível. Em nenhuma hipótese o token vai para o APK.

Alternativa sem servidor: GitHub Actions com `repository_dispatch` exige um token no cliente (inaceitável) ou isso é movido para o Worker. Portanto Worker + GitHub App é a proposta.

### 8.5. Ciclo de correção

Relatório → issue no GitHub → análise (BlindPilot/desenvolvedor) → correção no código → testes automatizados na CI → PR/revisão → nova release. Um relatório **não** autoriza alteração automática de código nem publicação.

---

## 9. Atualizador do aplicativo

- Manifesto `update.json` publicado como *asset* da release mais recente (URL fixa `releases/latest/download/update.json`), contendo: `versionCode`, `versionName`, `apkUrl` (HTTPS), `sha256`, `sizeBytes`, `releaseNotes`, `publishedAt`, `minSdk`, `mandatory` (opcional).
- Verificação: ao abrir o app e periodicamente via WorkManager (ex.: a cada 12 h, com rede), sem bloquear a UI. Tela “Atualização” com “Verificar agora”, versão instalada, versão disponível, notas, e “Baixar e instalar”.
- Download para cache do app; verificar tamanho e SHA-256; recusar se divergir. Abrir o instalador do Android via `FileProvider` + intent `ACTION_VIEW`/`PackageInstaller` (o usuário confirma; o app não instala em silêncio). Solicitar `REQUEST_INSTALL_PACKAGES` quando necessário.
- Preserva configurações e histórico (mesmo `applicationId` e assinatura).
- Assinatura: chave de release própria, gerada uma vez, guardada fora do repositório (keystore em segredo do GitHub Actions e cópia local do dono). O CI assina com ela; atualizações futuras usam a mesma chave. Versões de debug nunca são publicadas.
- Builds de release aceitam somente HTTPS.
- Observação: instalação fora da Play Store pode exibir aviso do Play Protect; o usuário confirma. É limitação do Android, não contornável pelo app.

---

## 10. GitHub Actions e Releases

- `ci.yml` (push, pull_request): JDK 17, Gradle, `testDebugUnitTest`, `lintDebug`, `assembleDebug`. Publica relatório de testes como artefato.
- `instrumented.yml`: emulador Android API 31 (ReactiveCircus `android-emulator-runner`) com `connectedDebugAndroidTest` (navegação, acessibilidade estrutural, fluxo no simulador). Pode rodar em push para `main` e em tags.
- `release.yml` (tag `v*`): exige CI verde; assina o APK com segredos `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`; gera `antennalab-<versão>.apk`, `SHA256SUMS` e `update.json`; cria GitHub Release com notas; anexa os arquivos. Versão vem da tag (versionCode incremental).
- Sem publicação automática se houver teste reprovado. Releases só por tag aprovada.

---

## 11. Simulador do MINI60S

Módulo `device/simulator` que implementa o protocolo PC Link do SARK100/MINI60S (com base no firmware de referência), com:

- Estado interno: frequência atual, DDS ligado/desligado, faixa, modo PC Link.
- Respostas iguais às documentadas: banner + prompt, `OK`, `Error: ...`, `Command <x> not found`, `Start`/linhas/`End`, `imp`.
- Modelos de antena configuráveis: carga 50 Ω (ROE 1,00), dipolo ressonante em 7,1 MHz, aberto, curto, antena multibanda, valores fixos de teste.
- Parâmetros de tempo configuráveis (0 ms nos testes unitários; ~130 ms/ponto por padrão para medir desempenho).
- Injeção de falhas: sem resposta (timeout), resposta malformada, linha truncada, campo vazio, ROE `9.99`, `Command not found`, desconexão no meio da varredura, dados incompletos, atraso acima do limite, eco de caracteres ligado/desligado.
- Sempre identificado como simulação na UI, no histórico e nos arquivos exportados.
- Testes simulados **não** comprovam compatibilidade física; isso fica registrado nos relatórios.

Uma tela de Diagnóstico no app terá também um “modo de captura” para o usuário conectar o equipamento real e enviar o relatório (VID/PID, banner, respostas) sem precisar de computador.

---

## 12. Custos, permissões, dependências e limitações

| Item | Custo | Observação |
|---|---|---|
| Repositório GitHub público | R$ 0 | GitHub Free. |
| GitHub Actions (runner público) | R$ 0 | Minutos gratuitos em repositório público; emulador consome mais tempo. |
| GitHub Releases | R$ 0 | Armazenamento e banda. |
| Cloudflare Worker | R$ 0 no plano gratuito (100 mil requisições/dia) | Suficiente para relatórios de diagnóstico. |
| GitHub App | R$ 0 | Criado no repositório; chave privada em segredo do Worker. |
| Chave de assinatura Android | R$ 0 | Keystore próprio; guardar com backup. |
| Domínio opcional | ~US$ 10/ano | Não obrigatório (`*.workers.dev`). |

**Permissões Android:** USB host (recurso opcional), INTERNET, REQUEST_INSTALL_PACKAGES, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED. Nenhuma permissão de armazenamento (SAF).

**Dependências:** AndroidX Core/AppCompat, Material 3, Activity, WorkManager, `usb-serial-for-android` (MIT), JSON nativo do Android, JUnit/Espresso/UIAutomator para testes. Sem bibliotecas de terceiros para o serviço.

**Limitações conhecidas:** (a) sem sinal de X e sem S11/S21; (b) varredura por passo e lenta, interrupção não confirmada; (c) PC Link manual no aparelho; (d) chip USB-serial do usuário não identificado ainda; (e) instalação de APK exige confirmação e pode gerar aviso do Play Protect; (f) relatórios só chegam quando há internet; (g) testes simulados não provam compatibilidade física.

---

## 13. Plano das próximas fases

| Fase | Escopo | Entregável |
|---|---|---|
| 2 | Criar projeto Android independente em `C:\Users\Daniel\Documents\AntennaLab`, multi-módulo, telas acessíveis, simulador, modelos, serviços, primeiro APK. | APK debug instalável + relatório de fase. |
| 3 | Driver MINI60S sobre `protocol-sark100`, transporte USB real + simulador, testes unitários e de integração, erros/timeouts/desconexão. | Suíte de testes passando; nenhuma comprovação física declarada. |
| 4 | Diagnóstico local, fila, filtro de privacidade, serviço Worker + GitHub App, relatórios automáticos e manuais; Issues. | Relatórios gerados e recebidos em teste; documentação de privacidade. |
| 5 | Atualizador: manifesto, download, SHA-256, instalação, tela e WorkManager. | Fluxo testado com release de teste. |
| 6 | Testes: unitários, instrumentados, acessibilidade estrutural, simulador, navegação, estabilidade, geração de APK. | Relatório de testes com números de aprovados/reprovados. |
| 7 | Operação remota: APK assinado, release, instruções para o usuário com o MINI60S físico; captura de VID/PID/banner/protocolo via Diagnóstico. | APK + plano de coleta de evidências do hardware. |
| 8 | Evolução: analisar relatórios reais, corrigir, testar, publicar novas versões. | Ciclo contínuo. |

---

## 14. Fontes e grau de confiabilidade

| Fonte | Tipo | Confiabilidade |
|---|---|---|
| SARK100 User Manual v0.5 — Appendix I (http://www.popular-hifi.com/shack/acc_sark100/SARK100.pdf) | Documentação oficial | Alta |
| EA4FRB/sark100-firmware — `pclink.c`, `calcs.c` (https://github.com/EA4FRB/sark100-firmware) | Código-fonte do firmware original (GPL-3.0) | Alta para o SARK100; derivada para o MINI60S |
| eax.me — “Building SWR graphs with Mini60S and Python” (https://eax.me/python-mini60s) | Teste real em MINI60S (2019) | Alta para o relato; não é fonte formal |
| ishmal/open60 (https://github.com/ishmal/open60) | Cliente Android Bluetooth (Apache-2.0) | Média |
| coolacid/SARK100 (https://github.com/coolacid/SARK100) | Biblioteca Python (GPL-3.0) | Média |
| dqradio.org — Mini60S resumido (HA5GY) | Documentação informal | Média |
| URE forum (café técnico) — MINI60S × SARK100, Si5351 (https://www.ure.es/foros/tecnico/problema-analizador-mini60) | Relato técnico | Média-baixa para hardware |
| eham.net review Mini60 — FTDI clone (https://www.eham.net/reviews/view-product?id=11993) | Relato de usuário | Baixa-média |
| JTMobileTech — conexão Mini60S (https://jtmobiletech.com/analyzer-help) | Documentação de app de terceiros | Média para o fluxo PC Link |
| mik3y/usb-serial-for-android (https://github.com/mik3y/usb-serial-for-android) | Biblioteca Android (MIT) | Alta (documentação da biblioteca) |

---

## 15. Decisões que dependem de aprovação

1. Aprovar este relatório e a arquitetura proposta para iniciar a Fase 2.
2. Confirmar o identificador `br.org.antennalab` e o diretório `C:\Users\Daniel\Documents\AntennaLab`.
3. Confirmar ou criar o repositório GitHub do AntennaLab (nome sugerido: `antennalab`) na conta `danielbernardini-pp5ft`.
4. Confirmar a opção de backend do Diagnóstico: Cloudflare Worker + GitHub App (recomendada) ou outra.
5. Confirmar que a primeira release pública usará chave de assinatura própria (keystore), guardada fora do repositório.

**Observação:** nenhum projeto anterior foi alterado. O MINI60S físico não é necessário nesta etapa; os testes com o equipamento real ficam para a Fase 7, por meio dos relatórios enviados pelo próprio aplicativo.
