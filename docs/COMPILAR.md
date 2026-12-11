# Compilar la burbuja

## Lo que hace falta

- **JDK 17** (no 21: el proyecto compila con `jvmTarget = 17`).
- **Android SDK** con `platforms;android-34` y `build-tools;34.0.0`.
- Un `local.properties` con la ruta del SDK:

```properties
sdk.dir=/ruta/a/tu/android-sdk
```

Eso es todo: **no hay claves ni tokens que configurar**. La app pide en pantalla la dirección
del almacén y consigue el permiso ella misma.

## Compilar y probar

```sh
export JAVA_HOME=/ruta/a/jdk-17
export ANDROID_HOME=/ruta/a/android-sdk
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew testDebugUnitTest assembleDebug
```

- Pruebas: `app/build/test-results/testDebugUnitTest/*.xml` (28 en la última versión).
- APK: `app/build/outputs/apk/debug/app-debug.apk`.

Para comprobar la versión y el icono que va a usar Android de verdad:

```sh
$ANDROID_HOME/build-tools/34.0.0/aapt2 dump badging app/build/outputs/apk/debug/app-debug.apk \
  | grep -E '^package|^application:'
```

## Instalar

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O copiar el APK al móvil y abrirlo (Android pedirá permitir la instalación desde esa fuente).

## Cosas que se rompen y por qué

- **El icono sale en blanco**: existe `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`.
  En Android 8+ ese fichero manda sobre los PNG, y si sus capas no son el icono real, se ve un
  hueco. Bórralo del repositorio y deja los `mipmap-*/ic_launcher.png` y `…_round.png`.
- **`org.json` no funciona en las pruebas**: en Android es un doble que no hace nada. Añade
  `testImplementation("org.json:json:<versión>")`.
- **La vuelta del permiso no llega**: revisa el `intent-filter` de `quemo://oauth` en el
  manifiesto y `launchMode="singleTask"`, y que se atienda en `onCreate` **y** en `onNewIntent`.
