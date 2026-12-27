# coritos-cristianos

App Android con los coritos de *Salmos y Cánticos* (La Plata, 2009) y una sección aparte, Recopilación.
Funciona sin internet. Cuando hay conexión, baja sola los coritos nuevos, sin instalar otro APK.

## Cómo se agregan o corrigen coritos

Todo está en [`contenido/coritos.json`](contenido/coritos.json). Ese archivo va dentro del APK y es también
el que la app descarga de la rama `main`.

1. Agregar la canción en `coritos` (con `numero`) o en `recopilacion` (sin número; `grupo` es opcional y sirve de título de álbum).
2. Subir en 1 el número de `version` del principio. Sin eso, los celulares no la toman.
3. Al llegar a `main`, la app la recibe la próxima vez que se abra con internet (puede tardar unos 5 minutos).

Cada `id` es único y no se cambia nunca: con él se recuerdan los favoritos y se sabe qué canción es nueva.

En `letra`, cada elemento es una línea y `""` separa estrofas. Antes del tabulador (`\t`) va la marca del
margen: `*`, `Coro:`, `1.` o nada. `<b>` es negrita e `<i>` es cursiva.

**El repositorio tiene que seguir siendo público y con el mismo nombre**, o los celulares dejan de recibir coritos.

## Cómo se compila

GitHub compila el APK en cada cambio (pestaña *Actions*, "APK"). En una computadora: `./gradlew assembleDebug`.

El nombre de la app está en `app/src/main/res/values/strings.xml`.
Las llaves de firma nunca se suben a este repositorio.
