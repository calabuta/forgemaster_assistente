# Aplicativo Android

Projeto Android enxuto do ForgeMaster Assistente: um módulo `app`, uma Activity
Compose, um serviço MediaProjection e um Preferences DataStore.

## Requisitos locais

- Android Studio Quail 3 `2026.1.3 Patch 1`.
- JBR incluído no Android Studio.
- Android SDK 36 em `$HOME/Library/Android/sdk` no macOS, ou no caminho
  configurado em `ANDROID_SDK_ROOT`.
- AVD ARM64 `ForgeMaster_API_36` ou Galaxy S24 Ultra com Android 16.

## Configuração do projeto

- Kotlin e Jetpack Compose.
- `compileSdk = targetSdk = minSdk = 36`.
- AGP `9.3.0`, Gradle `9.5.0` e Compose BOM `2026.06.00`.
- ML Kit Text Recognition bundled `16.0.1`.
- DataStore Preferences com seis registros JSON, incluindo o catálogo local de
  nomes de equipamentos aprendidos nas comparações.
- Sem backend, banco, Hilt, telemetria, anúncios, internet ou armazenamento.

## Compilar

Na pasta `10_app_android/`:

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
ANDROID_SDK_ROOT="$HOME/Library/Android/sdk" \
./gradlew assembleDebug
```

O Gradle separa os arquivos de compilação e o cache do Kotlin por cópia do
projeto. O diretório local inclui um identificador calculado a partir do
caminho desta cópia. Consulte o destino dos APKs com `./gradlew -q printApkDir`
no macOS ou Linux e com `.\gradlew.bat -q printApkDir` no Windows. Abra
`debug/app-debug.apk` nesse diretório.

| Sistema | Raiz do cache local |
|---|---|
| macOS | `$HOME/Library/Caches/ForgeMasterAssistente/` |
| Windows | `%LOCALAPPDATA%\ForgeMasterAssistente\` ou `%USERPROFILE%\AppData\Local\ForgeMasterAssistente\` |
| Linux | `$XDG_CACHE_HOME/ForgeMasterAssistente/` ou `$HOME/.cache/ForgeMasterAssistente/` |

O Gradle inicializa o cache de projeto `.gradle` antes de ler o script de
compilação. Para mantê-lo também fora do OneDrive, passe
`--project-cache-dir` em cada chamada com uma pasta local exclusiva dessa
cópia. No macOS, por exemplo, use
`./gradlew --project-cache-dir "$HOME/Library/Caches/ForgeMasterAssistente/gradle-principal" assembleDebug`.
O Android Studio pode continuar criando `.gradle` na pasta do projeto.

## Testar localmente

Sem aparelho:

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
ANDROID_SDK_ROOT="$HOME/Library/Android/sdk" \
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Use `./gradlew connectedDebugAndroidTest` somente em um AVD descartável.
O ciclo de instalação do Gradle pode apagar os dados locais do aplicativo.

### Teste em aparelho físico

Monte os dois APKs e instale ambos como atualização, sem desinstalar o app:

```bash
./gradlew assembleDebug assembleDebugAndroidTest
APK_DIR="$(./gradlew -q printApkDir)" || exit 1

"$ANDROID_SDK_ROOT/platform-tools/adb" install -r \
  "$APK_DIR/debug/app-debug.apk"
"$ANDROID_SDK_ROOT/platform-tools/adb" install -r -t \
  "$APK_DIR/androidTest/debug/app-debug-androidTest.apk"
"$ANDROID_SDK_ROOT/platform-tools/adb" shell am instrument -w \
  com.joaodegrandi.forgemasterassistente.test/androidx.test.runner.AndroidJUnitRunner
"$ANDROID_SDK_ROOT/platform-tools/adb" uninstall \
  com.joaodegrandi.forgemasterassistente.test
```

O teste de persistência usa um DataStore temporário com nome aleatório no
cache. Ele não abre `forgemaster_state.preferences_pb`.

As capturas em `../20_referencias/telas/` são empacotadas somente no APK de
teste instrumentado. O APK do aplicativo foi verificado sem essas imagens.

## Estrutura do código

- `model`: fontes, build, calibração, resultado e recortes.
- `parser`: números, percentuais, níveis e substats.
- `scoring`: fórmula canônica e substituições.
- `ocr`: classificação dos seis painéis, recorte e ML Kit.
- `storage`: único DataStore, inclusive para o catálogo local de nomes.
- `overlay`: captura sob demanda, bolha e cartão de resultado.
- `ui`: tela principal, edição manual e recortes com prévia.

## Permissões do APK

- notificações;
- sobreposição;
- serviço em primeiro plano;
- MediaProjection em serviço em primeiro plano.

O APK não solicita internet, estado de rede ou armazenamento.

## Resultado da validação

- 65 testes unitários aprovados.
- 13 testes instrumentados aprovados no Galaxy S24 Ultra Android 16/API 36.
- OCR exato das 15 capturas e repetição da leitura do nível de pet aprovados.
- Android Lint: 0 erros; permanecem apenas avisos compatíveis com as versões
  fixadas no plano e com o alvo exclusivo Android 16.

O aceite físico no Galaxy S24 Ultra permanece pendente.
