# Relatório da versão 0.3.7 — fallback de conexão Bluetooth SPP e tempo limite maior
> **Nota (0.3.9):** o MINI60S tem Bluetooth integrado ao aparelho; onde se lê "módulo Bluetooth opcional", leia "Bluetooth integrado do MINI60S".

> **Nota:** a 0.3.7 não teve release separada; as mudanças foram incorporadas
> na 0.3.8 (`docs/RELATORIO-0.3.8.md`), junto com a correção do ruído
> "+CONNECTED" do módulo Bluetooth.

## 1. Resumo

A 0.3.7 corrige as falhas de conexão Bluetooth relatadas pelo aparelho do
proprietário do MINI60S (instalação `cf787a96...`, fora do POCO de teste) na
0.3.5: issues #12 e #13.

- **#12:** `Não foi possível conectar pelo Bluetooth: read failed, socket might
  closed or timeout, read ret: -1` (socket recusado ou fechado).
- **#13:** `Tempo esgotado ao conectar o Bluetooth (8000 ms)` (o `connect()` não
  completou em 8 s).

Essas duas mensagens mostram que o problema não é mais permissão: o socket SPP
chega a ser aberto, mas o módulo do analisador não completa o RFCOMM.

## 2. Correções

- **Fallback de métodos de conexão:** para cada dispositivo pareado, o
  `BluetoothSppTransport` agora tenta, em sequência, até um conectar:
  1. SPP seguro (`createRfcommSocketToServiceRecord` com o UUID SPP padrão);
  2. SPP sem autenticação (`createInsecureRfcommSocketToServiceRecord`);
  3. canal RFCOMM 1 (`createRfcommSocket(1)` por reflexão), fallback conhecido
     para módulos SPP clones antigos (HC-05/HC-06) que não respondem ao SDP. Se o
     método não existir ou for bloqueado no aparelho, é ignorado.
- **Tempo limite maior:** 8 s → 15 s, agora compartilhado entre as tentativas.
- **Mensagem de tempo esgotado:** além de "Tempo esgotado ao conectar o Bluetooth
  (15000 ms)", o app orienta a conferir PC Link (`Waiting Link`), pareamento e se
  o módulo não está conectado a outro celular ou computador (alguns módulos
  aceitam só uma conexão por vez).
- **Diagnóstico:** o instantâneo do transporte registra o tempo limite de 15 s e
  os métodos tentados (sem MAC e sem nome).

## 3. Arquivos

- `app/src/main/java/br/org/antennalab/transport/BluetoothSppTransport.kt`
  (lista de sockets candidatos, `connectFirst`/`tryConnect`, 15 s).
- `app/src/main/java/br/org/antennalab/transport/AndroidBluetooth.kt`
  (fallback seguro → sem autenticação → canal RFCOMM 1; `wrapSocket`;
  `rfcommChannelOne`; instantâneo).
- `app/src/test/java/br/org/antennalab/BluetoothSppTransportTest.kt` (testes
  de fallback e de lista vazia).
- `app/build.gradle.kts` (0.3.7 / código 10), `README.md`,
  `docs/BLUETOOTH.md`, `docs/RELATORIO-0.3.7.md`.

## 4. Testes

- `./gradlew test :app:compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (local).
- Novos testes: `connectFallsBackToNextSocketMethod` (o primeiro socket falha
  com `read failed` e o segundo conecta) e `emptySocketListIsReported`.
- CI, emuladores e release: a preencher.
- Teste no POCO F2 Pro (0.3.7): a preencher.

## 5. Limitações

- Continua sem teste um MINI60S com módulo Bluetooth físico. O resultado real
  com o módulo depende do proprietário do analisador, que está usando a 0.3.5.
- O aplicativo não pareia dispositivos e não entra no modo PC Link.
- O MINI60S físico (USB ou Bluetooth) continua sem teste.

## 6. Release

A preencher após a publicação da tag `v0.3.7`.
