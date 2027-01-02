# coritos-cristianos

App Android con los coritos de *Salmos y Cánticos* (La Plata, 2009) y una sección aparte, Recopilación.
Funciona sin internet. Cuando hay conexión, baja sola los coritos nuevos, sin instalar otro APK.

## Cómo se agregan o corrigen coritos

Todo está en [`contenido/coritos.json`](contenido/coritos.json). Ese archivo va dentro del APK y es también
el que la app descarga de la rama `main`.

1. Agregar la canción en `coritos` (con `numero`) o en un álbum de `recopilacion`. Con `grupo` (por ejemplo, el año), la lista del álbum se separa con ese título. Las que se recopilan de a poco van en el álbum `nuevos`.
   Después, `python3 scripts/ordenar.py` pone la lista general de la A a la Z y la numera 1, 2, 3. Los libros conservan su orden y sus números.
   También se puede agregar un álbum entero en `albumes`: aparece solo, sin instalar otro APK.
   Una sección con `"aparte": true`, como `quechua`, no va en la lista general: desde la compilación 10 su botón del menú abre directo su
   primer álbum y arriba se pasa a los otros. `nombre` es el del botón, `libro` el título y `cada` cómo se llama cada canción
   ("himno"). En las anteriores se ve como Recopilación, con sus álbumes, y sus canciones van al final de la lista general.
2. Subir en 1 el número de `version` del principio. Sin eso, los celulares no la toman.
3. Firmar, siempre al final: `python3 scripts/firmar.py ruta/a/la/llave.pem`. Sin la firma, los celulares ignoran el archivo.
4. Al llegar a `main`, la app la recibe al abrirla con internet, cada 15 a 20 minutos si sigue abierta, o al instante deslizando hacia abajo. La caché de GitHub puede demorarla unos 5 minutos.
5. Para que quien instala por primera vez ya los tenga sin internet, compilar otra vez con el **mismo** `versionCode`, firmar el APK,
   `python3 scripts/publicar_app.py ruta/al/firmado.apk` y firmar los coritos. A quien ya tiene la app no le pide actualizar.

Antes de unir un cambio, GitHub revisa que el archivo se pueda leer, que esté firmado, que no haya ids repetidos ni números
repetidos o salteados, que no falte ninguna canción y que la lista general vaya de la A a la Z.
Si aun así llega un archivo que no sirve, la app lo ignora y sigue con el último bueno.

Cómo se ve la lista general también se cambia aquí, en `lista`, sin instalar otra versión:

- `orden`: los ids en orden. Los que falten van al final.
- `titulos`: qué títulos separan la lista: `ninguno`, `letra` (A, B, C) o `libro`.
- `libro`: con `true`, debajo de cada corito dice su libro y su número allí.
- `numeros`: con `"libro"`, cada corito lleva el número de su libro en vez de 1, 2, 3.
- `completa`: con `true`, todas las listas muestran además cómo empieza cada corito y son menos compactas.

Desde la compilación 11 también se cambia sin instalar nada:

- `diseno`, en un libro o una sección: con `"himnario"`, sus letras se ven con el audio y el tono arriba y el autor abajo; con `"hoja"`,
  en un recuadro. Las secciones `aparte` van como himnario si no dicen otra cosa.
- `tipoDeLetra`, en un libro o una sección (desde la compilación 16): con `"libro"`, sus letras se ven con el tipo del himnario
  impreso (Tinos, un Times); con `"normal"`, con el del celular. Las secciones `aparte` van con el del libro si no dicen otra cosa.
- `icono`, en una sección: `{"dibujo": "M...", "lleno": "M..."}`, el de su botón del menú, con trazos de SVG de 24 x 24.
- `bienvenida`: el mensaje que sale al abrir la app, con `id`, `titulo`, `texto` (una lista de párrafos) y `boton`. Cada celular lo
  muestra una sola vez; para que vuelva a salir, por ejemplo con un aviso nuevo, se cambia el `id`.
- `audio`, en una canción: la dirección `https` de su grabación. Aparece el botón para escucharla.

Cada `id` es único y no se cambia nunca: con él se recuerdan los favoritos y se sabe qué canción es nueva.

En `letra`, cada elemento es una línea y `""` separa estrofas. Antes del tabulador (`\t`) va la marca del
margen: `*`, `Coro:`, `1.` o nada. `<b>` es negrita e `<i>` es cursiva.

**El repositorio tiene que seguir siendo público y con el mismo nombre**, o los celulares dejan de recibir coritos.

## Cómo se publica una versión nueva de la app

Desde la 1.1, la app también se actualiza sola. Baja el APK en segundo plano y, si se corta internet, sigue
desde donde quedó. Desde la compilación 16 nunca se instala sin preguntar: cuando está lista, la persona elige
"Actualizar ahora" o "Más tarde", y Android pide confirmar. Con "Más tarde" se vuelve a preguntar al día siguiente. Después, una
notificación dice que ya está actualizada, porque Android cierra la app para cambiarla. La pantalla de Play Protect la decide Google.

1. Subir `versionCode` y `versionName` en `app/build.gradle.kts`, compilar y firmar con la misma llave de siempre.
2. `python3 scripts/publicar_app.py ruta/al/firmado.apk`
3. Llevar los cambios a `main`.

## Si algo falla en un celular

La app anota en el mismo celular, hasta 200 KB, los errores (también los que la cierran) y cómo van las descargas y actualizaciones.
Desde la compilación 17 no se ve en ninguna pantalla ni se puede enviar. El código está en `Registro.kt`.

## La página para repartir la app

`pagina/` es la página con un solo enlace: en Android da el botón para descargar y en iPhone avisa que aún no está disponible.
Toma sola el APK publicado y se actualiza al llegar a `main`. Necesita que en *Settings > Pages > Source* esté elegido "GitHub Actions".

## Cómo se compila

GitHub compila el APK en cada cambio (pestaña *Actions*, "APK"). En una computadora: `./gradlew assembleDebug`.

El nombre de la app está en `app/src/main/res/values/strings.xml`.
GitHub compila el APK definitivo sin firmar. La llave de firma la guarda el dueño de la app y nunca se sube aquí.

## La app de iPhone

Está en `ios/`, hecha en Swift. Lleva el mismo `contenido/coritos.json` y baja las novedades de la misma dirección, comprobando la
misma firma: agregar o corregir coritos se hace una sola vez y llega a los dos. Los cambios de la app en sí se hacen en cada una.
Pide iOS 16 o más nuevo.

- GitHub la compila en una Mac y la usa en un iPhone simulado (pestaña *Actions*, "iPhone"). Las capturas quedan en un borrador de
  *Releases*. Es gratis mientras el repositorio sea público.
- Para instalarla en iPhones o subirla a la App Store hace falta la cuenta de desarrollador de Apple. Todavía no está firmada.
- Se actualiza por la App Store: `contenido/coritos.json` > `app` es solo para Android.
- En una Mac se abre `ios/Coritos.xcodeproj` con Xcode 26 o más nuevo.

## Seguridad

- Los coritos van firmados. La llave que firma y la de la app las guarda el dueño y nunca se suben; aquí solo está
  `scripts/llave-coritos.pem`, que sirve para comprobar. Quien entre a la cuenta de GitHub no puede cambiar lo que ve la gente.
- Si se pierde la llave de los coritos, se crea otra y se publica una versión nueva de la app. Si se pierde la de la app,
  ya no se puede actualizar.
- Si GitHub no atiende, la app baja los coritos de una copia en jsDelivr, que comprueba igual y puede tardar unas 12 horas en ponerse al día.
