# Compilar el APK

Hace falta **JDK 17** y el **Android SDK** (platform 34 + build-tools 34). En el PC de casa se
montó sin permisos de root, todo dentro de `~/.hermes/cache/scratch/sdk`:

```bash
# JDK (Temurin 17, sin instalador)
curl -sSL -o jdk.tar.gz 'https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse'
tar xzf jdk.tar.gz

# Android SDK de línea de comandos
mkdir -p android-sdk/cmdline-tools && cd android-sdk/cmdline-tools
curl -sSL -o tools.zip 'https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip'
unzip -q tools.zip && mv cmdline-tools latest && cd ../..

export JAVA_HOME=$PWD/jdk-17.0.21.1+2
export ANDROID_HOME=$PWD/android-sdk
yes | $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --sdk_root=$ANDROID_HOME --licenses
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --sdk_root=$ANDROID_HOME \
    'platform-tools' 'platforms;android-34' 'build-tools;34.0.0'
```

Gradle **no hace falta instalarlo**: el proyecto trae el *wrapper*, que se baja su propia
versión la primera vez.

## La URL y el token

Van en `local.properties` (ignorado por git, nunca entra al repositorio):

```properties
quemo.baseUrl=https://ejemplo.org/quemo
quemo.token=tU_TOKEN
sdk.dir=/ruta/a/android-sdk
```

El token se saca del `.env` del CT, no se escribe a mano en otro sitio — es el mismo que ya
usan la web y los scripts, y **regenerarlo obliga a recompilar la app**.

## Compilar e instalar

```bash
export JAVA_HOME=... ANDROID_HOME=...
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew test                   # las cuentas del grabador, sin Android
```

Instalar sin cables, por Tailscale:

```bash
adb connect <ip-del-movil>:5555   # requiere depuración inalámbrica activada
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O copiar el `.apk` al móvil y abrirlo (Android pedirá permitir «instalar apps
desconocidas» para el explorador de archivos).

## Primera vez en el móvil

1. Abrir **Burbuja Quémo**.
2. Conceder ubicación **y** «permitir todo el tiempo» (sin esto el GPS se apaga con la
   pantalla bloqueada).
3. Conceder notificaciones.
4. Activar **«Permitir encima de otras apps»** (es un ajuste del sistema, no un diálogo).
5. Pulsar **Poner la burbuja** y volver a la app que se use (Google Maps).
6. Toque corto en la burbuja: empieza o acaba. Toque largo: cambia de modalidad
   (Bici → MTB → Eléctrica → Andando).

Al acabar, el recorrido aparece en el **historial de Quémo** como cualquier otro, con
`fuente: burbuja`.

## Si el fabricante es peleón

Xiaomi, Huawei, Samsung y OnePlus matan servicios en segundo plano aunque sean de primer
plano. Si la grabación se corta al rato:

- Ajustes → Batería → **sin restricciones** para «Burbuja Quémo».
- Ajustes → Aplicaciones → Quémo → **Autostart** activado (Xiaomi/Redmi).
- Sacar la app de la lista de «optimización de batería».

Es un ajuste del móvil, no del código: se hace una vez.
