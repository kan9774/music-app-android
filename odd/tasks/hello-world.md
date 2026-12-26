# Feature: hello-world — Android scaffold for TV and phone

First milestone of the Music-App Android edition: a single-module Kotlin + Jetpack Compose
hello-world screen that runs on Android TV and on phones, built by GitHub Actions as a debug
APK artifact signed with a fixed keystore kept outside the repo.

## Specs

S1: "Proyecto Kotlin + Jetpack Compose, un solo módulo, paquete com.kan9774.musicapp, minSdk 23 (si la tele tiene menos, avisame)." — minSdk 23 reconfirmed by the user in L2.

S2: "Manifest: categorías LAUNCHER y LEANBACK_LAUNCHER; android.software.leanback y android.hardware.touchscreen con required=\"false\"; banner de 320x180 para la tele."

S3: "Ícono: partí de D:\Music-App-iOS\icono-play-barras-1024.png." — the source is read-only; icons are derived from it (resized/cropped), the original file is not modified.

S4: "Pantalla: fondo casi negro, título \"Music-App\", texto que diga si corre en TV o celular, y un botón que cuente las veces que se pulsa. El foco debe verse claramente y manejarse con el control remoto."

S5: "GitHub Actions (ubuntu-latest, JDK 17): compilar el APK debug y subirlo como artefacto. Si no podés generar el gradle wrapper, usá gradle/actions/setup-gradle con una versión fija."

S6: "Firma: creá un keystore fijo FUERA del repo y cargalo en GitHub Secrets, para poder actualizar la app sin desinstalarla. Decime dónde quedó para que haga una copia."

S7: "Creá el repo público kan9774/music-app-android, hacé commit y push, y esperá el run hasta que quede en verde."

S8: "Bajá el APK con gh, instalalo con adb install -r y abrí la app." — REVISED by L2: do NOT install or launch anything; download the APK with gh to `D:\Music-App-Android\apk\` (gitignored) and leave it there.

## Tasks

- T1 — S1–S4 — route: worker — Scaffold the single-module Kotlin + Compose project (package `com.kan9774.musicapp`, minSdk 23): Gradle build files with versions verified against official repositories, AndroidManifest with LAUNCHER + LEANBACK_LAUNCHER categories, `<uses-feature>` leanback and touchscreen `required="false"`, 320x180 TV banner, launcher icons derived from the iOS png (all densities + adaptive icon), and the Compose screen: near-black background, "Music-App" title, TV-vs-phone line (FEATURE_LEANBACK), press-counter button with clearly visible D-pad focus.
- T2 — S5 — route: worker — GitHub Actions workflow (ubuntu-latest, JDK 17): build the debug APK signed with the keystore provided via GitHub Secrets (graceful fallback to default debug signing when the secrets are absent), upload the APK as an artifact; gradle wrapper generated from official sources, else `gradle/actions/setup-gradle` pinned.
- T3 — S6 — route: parent — Fixed keystore outside the repo + GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`); report the location to the user.
- T4 — S7 — route: parent — Create the public repo `kan9774/music-app-android`, commit, push, wait for the run to go green.
- T5 — S8 (revised) — route: parent — Download the artifact APK to `D:\Music-App-Android\apk\` (gitignored); no install, no launch.

## Log

L1 (user request, verbatim):

> Vas a empezar la app Android de Music-App. Hacé SOLO las tareas 0 y 1, en orden.
>
> CONTEXTO
> - App iOS de referencia (solo leer): D:\Music-App-iOS
> - Servidor (solo leer): D:\Music-App, contrato en docs/api/API-v1.md
> - Proyecto nuevo: D:\Music-App-Android
> - Se prueba en una tele con Android TV. El mismo APK después va a servir para celular.
> - Windows sin virtualización: NO uses emulador, Docker ni WSL.
>
> REGLAS
> - No modifiques D:\Music-App ni D:\Music-App-iOS.
> - El repo nuevo es público: no copies el contrato, tokens, IPs ni datos personales.
> - No inventes versiones de librerías: consultá la última estable en los repositorios oficiales y verificá que sean compatibles entre sí.
> - Si un comando falla, mostrá el error completo. No sigas como si hubiera andado.
> - Antes de instalar algo en la PC, decime qué es y esperá mi OK.
>
> TAREA 0: ENTORNO
> 1. Revisá si están git, gh, adb y Java (JDK 17).
> 2. Si falta adb: Google.PlatformTools (winget). Si falta Java: Temurin 17 (winget).
> 3. Guiame para activar las opciones de desarrollador y la depuración en la tele, y pedime su IP.
> 4. Conectá con adb y mostrame: adb devices, ro.build.version.release, ro.build.version.sdk, ro.product.model y ro.product.cpu.abi.
> PARÁ, informame y esperá mi OK.
>
> TAREA 1: HOLA MUNDO
> 1. Proyecto Kotlin + Jetpack Compose, un solo módulo, paquete com.kan9774.musicapp, minSdk 23 (si la tele tiene menos, avisame).
> 2. Manifest: categorías LAUNCHER y LEANBACK_LAUNCHER; android.software.leanback y android.hardware.touchscreen con required="false"; banner de 320x180 para la tele.
> 3. Ícono: partí de D:\Music-App-iOS\icono-play-barras-1024.png.
> 4. Pantalla: fondo casi negro, título "Music-App", texto que diga si corre en TV o celular, y un botón que cuente las veces que se pulsa. El foco debe verse claramente y manejarse con el control remoto.
> 5. GitHub Actions (ubuntu-latest, JDK 17): compilar el APK debug y subirlo como artefacto. Si no podés generar el gradle wrapper, usá gradle/actions/setup-gradle con una versión fija.
> 6. Firma: creá un keystore fijo FUERA del repo y cargalo en GitHub Secrets, para poder actualizar la app sin desinstalarla. Decime dónde quedó para que haga una copia.
> 7. Creá el repo público kan9774/music-app-android, hacé commit y push, y esperá el run hasta que quede en verde.
> 8. Bajá el APK con gh, instalalo con adb install -r y abrí la app.
>
> AL TERMINAR
> Informá: commit, resultado del run, versiones usadas, salida de la instalación y qué tengo que probar yo en la tele. No empieces nada más.

L2 (user correction, verbatim):

> La tele no acepta adb. Hacé la tarea 1 sin instalar ni abrir la app (salteá el paso 8). Dejame el APK en D:\Music-App-Android\apk\ (ignorado en git). Usá minSdk 23.

L3 (evidence + decision): Task 0 ended without device access: `adb connect` to the TV was refused (Winsock error 10061, connection refused) although the host answered ping; the TV's developer options did not expose a usable ADB endpoint. User decision (L2): the TV does not accept adb; skip install/launch (S8 revised). Verified environment: git 2.56.0, gh 2.103.3 (authenticated as kan9774, scopes repo+workflow), adb 1.0.41 (platform-tools r37.0.4), Temurin JDK 21.0.13.1 + 17.0.21.1, winget v1.30.320. Commit identity for this repo uses the GitHub noreply email (39009965+kan9774@users.noreply.github.com) so the public history exposes no personal email.