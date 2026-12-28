# coritos-cristianos

App Android con los coritos de *Salmos y Cánticos* (La Plata, 2009) y una sección aparte, Recopilación.
Funciona sin internet. Cuando hay conexión, baja sola los coritos nuevos, sin instalar otro APK.

## Cómo se agregan o corrigen coritos

Todo está en [`contenido/coritos.json`](contenido/coritos.json). Ese archivo va dentro del APK y es también
el que la app descarga de la rama `main`.

1. Agregar la canción en `coritos` (con `numero`) o en un álbum de `recopilacion`. Con `grupo` (por ejemplo, el año), la lista del álbum se separa con ese título.
   También se puede agregar un álbum entero en `albumes`: aparece solo, sin instalar otro APK.
2. Subir en 1 el número de `version` del principio. Sin eso, los celulares no la toman.
3. Al llegar a `main`, la app la recibe la próxima vez que se abra con internet (desde la 1.1, en segundos si ya está abierta; la 1.0 puede tardar 5 minutos).

Cada `id` es único y no se cambia nunca: con él se recuerdan los favoritos y se sabe qué canción es nueva.

En `letra`, cada elemento es una línea y `""` separa estrofas. Antes del tabulador (`\t`) va la marca del
margen: `*`, `Coro:`, `1.` o nada. `<b>` es negrita e `<i>` es cursiva.

**El repositorio tiene que seguir siendo público y con el mismo nombre**, o los celulares dejan de recibir coritos.

## Cómo se publica una versión nueva de la app

Desde la 1.1, la app también se actualiza sola. Baja el APK en segundo plano; la primera vez pide permiso y, desde
Android 12, las siguientes se instalan al salir de la app.
En los anteriores avisa cuando está lista y Android pide confirmar.

1. Subir `versionCode` y `versionName` en `app/build.gradle.kts`, compilar y firmar con la misma llave de siempre.
2. `python3 scripts/publicar_app.py ruta/al/firmado.apk`
3. Llevar los cambios a `main`.

## La página para repartir la app

`pagina/` es la página con un solo enlace: en Android da el botón para descargar y en iPhone avisa que aún no está disponible.
Toma sola el APK publicado y se actualiza al llegar a `main`. Necesita que en *Settings > Pages > Source* esté elegido "GitHub Actions".

## Cómo se compila

GitHub compila el APK en cada cambio (pestaña *Actions*, "APK"). En una computadora: `./gradlew assembleDebug`.

El nombre de la app está en `app/src/main/res/values/strings.xml`.
GitHub compila el APK definitivo sin firmar. La llave de firma la guarda el dueño de la app y nunca se sube aquí.
