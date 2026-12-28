# Atualizações e assinatura do AntennaLab

## Como o atualizador funciona

1. O app consulta `https://github.com/danielbernardini-pp5ft/antennalab/releases/latest/download/update.json`
   (configurável em `UPDATE_MANIFEST_URL` no `app/build.gradle.kts`). Verificação
   automática a cada 12 horas (JobScheduler, opt-in, ligada por padrão) e manual na tela Atualização.
2. O manifesto informa `versionCode`, `versionName`, `apkUrl`, `sha256`, `sizeBytes`,
   `releaseNotes` e `publishedAt`. O app só aceita HTTPS, `versionCode` maior que o
   instalado, SHA-256 válido e tamanho dentro do limite.
3. O APK é baixado para armazenamento privado do app, conferido (tamanho e SHA-256),
   e o app confere também o **pacote** e a **assinatura** do APK baixado contra a versão
   instalada (`UpdateManager.verifyApkSignature`). Se a chave for diferente, a instalação
   é bloqueada com mensagem clara e o erro vai para o Diagnóstico.
4. O APK verificado é aberto no instalador oficial do Android via FileProvider + Intent.
5. A instalação sempre depende da confirmação do usuário. Na primeira vez, o Android
   pede permissão "instalar aplicativos desconhecidos" para o AntennaLab.
6. Atualizar o mesmo pacote (`br.org.antennalab`) preserva os dados do app: histórico
   de medições, configurações, relatórios de diagnóstico e identificador da instalação.
7. O APK debug usa o identificador `br.org.antennalab.debug`; ele é outro aplicativo e
   não recebe as atualizações do canal release.
8. Quando a verificação periódica encontra uma versão nova, a tela inicial mostra
   "Atualização X disponível. Abra Atualização para baixar e instalar."
9. Falhas de rede, manifesto inválido, HTTP diferente de 2xx, tamanho divergente,
   SHA-256 divergente, pacote errado, assinatura diferente e falta de permissão para
   instalar geram mensagens acessíveis e relatório na categoria `update_error`.

## Chave de assinatura

- Arquivo: `C:\Users\Daniel\Documents\AntennaLab-secrets\antennalab-release.p12`
  (PKCS12, RSA 4096, alias `antennalab`, validade 10.000 dias, criada em 28/12/2026).
- Credenciais: `C:\Users\Daniel\Documents\AntennaLab-secrets\CREDENCIAIS-KEYSTORE.txt`.
- Certificado (SHA-256): `9c1230c2b06cdf52a9e6710d49ff1311eeb370427a0dcc306713aaa3b9d116ee`.
- Nada disso está no repositório: `keystore.properties`, `*.p12`, `*.jks` e `*.keystore`
  estão no `.gitignore`. O `keystore.properties` local aponta para o `.p12`.

### Procedimento de backup

1. Faça duas cópias do `.p12` e do `CREDENCIAIS-KEYSTORE.txt` em locais diferentes
   (por exemplo, gerenciador de senhas + pendrive criptografado guardado fisicamente).
2. Teste uma restauração: copie o `.p12` para outro computador, crie um `keystore.properties`
   apontando para ele e rode `./gradlew :app:assembleRelease`; confira com `apksigner verify --print-certs`
   que o certificado é o mesmo acima.
3. **Nunca** faça commit da chave. Se a chave for perdida ou trocada, o Android recusa
   atualizar sobre a versão anterior; seria preciso desinstalar e reinstalar (perdendo os dados).

## Publicar uma versão (GitHub Actions)

1. Atualize os testes; não publique com teste reprovado.
2. Crie e envie uma tag semântica:
   ```bash
   git tag -a v0.2.0 -m "AntennaLab 0.2.0"
   git push origin v0.2.0
   ```
3. O workflow `Release assinada` executa, nesta ordem:
   - testes unitários de todos os módulos + testes do Worker;
   - testes instrumentados no emulador (simulador + acessibilidade);
   - compilação release assinada (`./gradlew :app:assembleRelease`), verificação com `apksigner`;
   - geração de `antennalab-<versão>.apk`, `antennalab-<versão>.apk.sha256` e `update.json`;
   - publicação da GitHub Release com a tag.
   Se qualquer teste falhar, a release não é publicada.
4. O `versionCode` é o número da execução do workflow (`github.run_number`), sempre crescente.
5. `update.json` aponta para o APK da própria release; o app instalado recebe a atualização
   na próxima verificação.

### Segredos e variáveis necessários no GitHub

Configure uma vez com `gh secret set`:

| Nome | Conteúdo |
| --- | --- |
| `KEYSTORE_BASE64` | `base64 -w0` (ou `certutil -encode` sem cabeçalhos) do `antennalab-release.p12` |
| `KEYSTORE_PASSWORD` | senha do keystore (`storePassword`) |
| `KEY_ALIAS` | `antennalab` |
| `KEY_PASSWORD` | senha da chave (`keyPassword`) |

Variável opcional:

| Nome | Conteúdo |
| --- | --- |
| `DIAGNOSTICS_URL` | endereço completo do Worker, terminado em `/v1/reports` |

No Windows (Git Bash): `base64 -w0 /c/Users/Daniel/Documents/AntennaLab-secrets/antennalab-release.p12 > keystore.b64`
e depois `gh secret set KEYSTORE_BASE64 < keystore.b64` (apague o arquivo temporário em seguida).

## Compilar localmente

Com o JDK 17 em `C:\Users\Daniel\AndroidDev\jdk17` e o `keystore.properties` presente:

```bash
cd /c/Users/Daniel/Documents/AntennaLab
JAVA_HOME='C:\Users\Daniel\AndroidDev\jdk17' ./gradlew.bat :app:assembleRelease --no-daemon
```

Saída: `app/build/outputs/apk/release/app-release.apk`.
