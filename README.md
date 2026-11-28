# Burbuja de grabación para Quémo

App Android mínima: **una burbuja flotante encima de cualquier app** (Google Maps incluido)
con dos botones —empezar y acabar— y un contador. Graba el GPS con un servicio en primer
plano y, al acabar, manda el recorrido a **Quémo** para que quede en el mismo historial de
siempre.

No sustituye a Quémo: lo alimenta. Quémo sigue siendo el mapa, la ruta y el historial.

## Qué hace

- Burbuja arrastrable (se queda donde la dejes, y no se va de la pantalla).
- **Dos botones** en la ventanita: arriba el de **empezar/acabar** (con `mm:ss` mientras graba)
  y **debajo** el de la **modalidad**.
- **El abanico es el de la app, copiado**: círculos de 56 dp con el icono encima y el nombre
  debajo en pequeño, borde fino, y el elegido con borde y etiqueta verdes (verde `#35C878`).
  **Abre hacia abajo y a la derecha, como la PWA**: la ventana crece en esas dos direcciones y
  las cinco opciones — bici · eléctrica alta · media · baja · a pié — caen en el mismo cuarto de
  círculo de la web (radio 104 px, posiciones `(104,0) (96,40) (73,73) (40,96) (0,104)`), la
  primera a la derecha del botón y la última justo debajo. Tocar el botón grande nunca cambia
  de modalidad.
- La notificación del servicio también lleva «Modalidad» (abre el mismo abanico) y el título
  dice con qué grabas.
- Arrastrando desde cualquiera de los dos se mueve todo el conjunto sin pulsar nada.
- Icono propio, generado desde el de Quémo (mismas ruedas verdes, cuadro claro y destello
  amarillo) con `herramientas/icono.py`, en las cinco densidades + redondo.
- Graba con el **servicio en primer plano** (`FOREGROUND_SERVICE_LOCATION`), así que sigue
  leyendo el GPS con la pantalla apagada, sin que el sistema la mate.
- Al acabar: calcula km, tiempo en movimiento, media y kcal (mismas tablas MET que el
  servicio de Quémo, en `Calorias.kt`) y hace `POST /actividad` con `fuente: "burbuja"`.
- Si no hay red, el recorrido **se guarda en el móvil** y se reintenta al siguiente arranque
  o al acabar el siguiente. Nada se pierde.

## Ojo con la ruta de la API

El servicio escucha en **`/api/actividad`**. Apuntar a `/actividad` devuelve la página web con
un **200**, y una app que solo mire el código de estado dará el recorrido por guardado sin
guardarlo (pasó: se perdió una salida andando). Por eso el cliente exige además `ok: true` en
el cuerpo JSON.

## Lo que NO hace (a propósito)

- No pinta mapa ni calcula rutas: para eso ya está Quémo y está Maps.
- No necesita cuenta: usa el mismo token que la web, `X-Token`.

## Estructura

```
app/src/main/java/home/hermenegildo/quemo/
├── MainActivity.kt      permisos (ubicación, notificaciones, superposición) y arranque
├── BurbujaService.kt    la burbuja + el servicio de ubicación en primer plano
├── Grabador.kt          estado de la grabación, filtros y cálculos (sin Android)
├── Calorias.kt          tablas MET, copiadas del servicio (misma verdad)
├── Api.kt               POST /actividad con el token (OkHttp)
└── Cola.kt              cola de pendientes en disco si no hay red
```

`Grabador.kt` no toca nada de Android: ahí viven los filtros (saltos imposibles, umbral de
movimiento de 4 km/h, tope de 30 s por intervalo) y los mismos números que la web, para que
la cifra que sale aquí y la del historial cuadren.

## Configuración

`gradle.properties` o `local.properties`:

```properties
quemo.baseUrl=https://ejemplo.org/quemo
quemo.token=tU_TOKEN
```

El token **no se escribe en el código**: entra como `BuildConfig`, se lee del `.env` del
CT en el despliegue y `local.properties` está en el `.gitignore`.

## Compilar

Necesita JDK 17 y Android SDK (build-tools 34, platform 34):

```bash
./gradlew assembleDebug     # APK de prueba, se instala con "adb install"
./gradlew assembleRelease   # firmado, para instalar a mano
```

Receta del SDK y del `keystore` de depuración en `docs/COMPILAR.md`.

## Permisos que pide y por qué

| Permiso | Para qué |
|---|---|
| `ACCESS_FINE_LOCATION` | el GPS |
| `ACCESS_BACKGROUND_LOCATION` | seguir grabando con la pantalla apagada, en Android 10+ |
| `FOREGROUND_SERVICE_LOCATION` | el servicio que mantiene el GPS vivo |
| `SYSTEM_ALERT_WINDOW` | la burbuja encima de otras apps |
| `POST_NOTIFICATIONS` | la notificación del servicio (Android 13+) |

Sin `SYSTEM_ALERT_WINDOW` la app no puede dibujar la burbuja: se pide en
`MainActivity` y, si no está concedido, la app lo dice con un botón que abre el ajuste.

## Estado

`v0.5` — abanico igual al de la app, abriendo hacia abajo y a la derecha. Compila y las cuentas pasan (`./gradlew test`, 5/5). APK de depuración en
`dist/quemo-burbuja-v0.1.apk` (contraseña: ninguna; certificado de depuración, sirve para
instalar a mano). Probado en el móvil: pendiente.
