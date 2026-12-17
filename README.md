# Quémo Burbuja

Una burbuja flotante para el móvil que graba lo que haces —andando, en bici o en bici
eléctrica— y guarda el recorrido **en tu propio remoteStorage**. Sin servidor, sin cuenta de
nadie en medio y sin nube ajena.

Es la pareja de [Quémo](https://github.com/HermenegildoFoofur/Quemo), la app web de
recorridos. La burbuja se queda encima de otras apps (por ejemplo el mapa que estés usando)
con un solo botón: empezar, cambiar de modo, parar. Los recorridos aparecen luego en la web.

## Qué hace

- **Burbuja flotante** sobre cualquier app, con un toque para empezar o parar.
- **Modos**: a pie, bici, bici de montaña y bici eléctrica en tres niveles de asistencia
  (baja, media, alta).
- **Servicio en primer plano** con el GPS, así sigue grabando con la pantalla apagada y
  cuando cambias de aplicación.
- **Guardado cada 30 segundos**: si el móvil cierra la app a mitad de ruta, al volver te
  pregunta si continúas o lo dejas.
- **Cola de pendientes**: sin cobertura el recorrido se queda guardado y se sube solo
  después. Solo se da por enviado si el almacén confirma.
- **Varios almacenes**: puedes tener más de un remoteStorage configurado y cambiar entre ellos
  cuando quieras.

## Cómo consigue el permiso

Escribes tu dirección `usuario@servidor` (o la URL de tu POD de Solid) y la app:

1. pregunta al servidor dónde está tu almacén (WebFinger),
2. te lleva al navegador para que des el permiso,
3. vuelve a la app por `quemo://oauth` con un **código**, y lo canjea por el token usando
   **PKCE**.

El token se guarda en el móvil y se reutiliza: no hay que volver a autorizar cada vez, ni se
teclea la contraseña en la app.

Los recorridos se escriben como un documento por ruta en
`<tu-almacén>/quemo/actividades/<id>.json`, el mismo formato que lee la app web. Además, tras
cada guardado se apunta en `<tu-almacén>/quemo/indice.json` (la lista `{"v":1,"items":[{"id",
"inicio"}]}` de más nuevo a más viejo), que es lo que usa la web para bajar solo los últimos
en vez de todos.

## Cómo se compila

Hace falta JDK 17 y el SDK de Android (API 34). No hay claves ni tokens que meter: la app
pide la dirección en pantalla.

```sh
./gradlew testDebugUnitTest assembleDebug
```

El APK sale en `app/build/outputs/apk/debug/app-debug.apk`. Las pruebas cubren el cálculo del
recorrido, el abanico de modos, el PKCE y el manejo de varios almacenes:

```sh
./gradlew testDebugUnitTest     # 28 pruebas
```

## Descargar

En [Releases](https://github.com/HermenegildoFoofur/quemo-burbuja/releases) está el APK de la
última versión. Android pedirá permitir la instalación desde el navegador; no está en Play
Store porque es una app personal, publicada por si a alguien más le sirve.

## Permisos que pide y por qué

- **Ubicación** (y «todo el tiempo»): para grabar el recorrido con la pantalla apagada.
- **Mostrar encima de otras apps**: es la burbuja.
- **Notificaciones**: el aviso del servicio, con los botones de modo y de cerrar.
- **Internet**: para hablar con tu almacén.

## Créditos y licencia

Hecha por [HermenegildoFoofur](https://github.com/HermenegildoFoofur).

Licencia **AGPL-3.0**: puedes usarla, estudiarla, cambiarla y compartirla; si la ofreces como
servicio, publica también los cambios. Ver [LICENSE](LICENSE).
