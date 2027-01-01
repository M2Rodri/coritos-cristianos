package com.m2rodri.coritos

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.Signature
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Usa la app como una persona, en un celular de verdad o en un emulador. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule
    val pantalla = createEmptyComposeRule()

    private val instrumentacion = InstrumentationRegistry.getInstrumentation()
    private val contexto: Context = instrumentacion.targetContext
    private lateinit var app: ActivityScenario<MainActivity>
    private var servidor: ServerSocket? = null

    @Volatile
    private var publicado = ""

    private val incluido by lazy { contexto.assets.open("coritos.json").use { it.readBytes().decodeToString() } }

    // Los totales cambian cuando se agregan coritos.
    private val general by lazy { leerCancionero(incluido).general.canciones }
    private val total by lazy { general.size }
    private val primero by lazy { general.first().titulo }
    private val deSucre by lazy { leerCancionero(incluido).libros.first { it.id == "sucre-2026" }.total }

    private val llaves = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    @Before
    fun limpiar() {
        contexto.filesDir.listFiles { it -> it.name.startsWith("coritos") }?.forEach { it.delete() }
        contexto.getSharedPreferences("coritos", Context.MODE_PRIVATE).edit().clear()
            .putString("bienvenida", leerCancionero(incluido).bienvenida?.id).commit()
        fuente = Fuente("http://127.0.0.1:1/", "http://127.0.0.1:1/%s", "http://127.0.0.1:1/", llaves.public) // Nadie responde: como estar sin internet.
    }

    @After
    fun cerrar() {
        app.close()
        servidor?.close()
    }

    private fun abrir() {
        app = ActivityScenario.launch(MainActivity::class.java)
        pantalla.waitUntilAtLeastOneExists(hasText("Coritos"), 20_000)
    }

    /** El número de un corito en la lista general. */
    private fun numero(titulo: String) = general.first { it.titulo == titulo }.numero!!

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()

    private fun pestana(nombre: String) = pantalla.onNode(hasText(nombre) and isSelectable()).performClick()

    private fun ningunaPestana() {
        for (nombre in listOf("Coritos", "Recopilación", "Quechua", "Favoritos")) {
            pantalla.onNode(hasText(nombre) and isSelectable()).assertIsNotSelected()
        }
    }

    /** El botón "atrás" del celular. */
    private fun atras() {
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        pantalla.waitForIdle()
    }

    private fun boton(descripcion: String) = pantalla.onNodeWithContentDescription(descripcion)

    private fun captura(nombre: String) {
        pantalla.waitForIdle()
        Thread.sleep(700)
        val carpeta = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        File(carpeta, "$nombre.png").outputStream().use {
            instrumentacion.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun laBienvenidaSaleUnaSolaVez() {
        val bienvenida = leerCancionero(incluido).bienvenida!!
        contexto.getSharedPreferences("coritos", Context.MODE_PRIVATE).edit().clear().commit()
        app = ActivityScenario.launch(MainActivity::class.java)
        pantalla.waitUntilAtLeastOneExists(hasText(bienvenida.titulo), 20_000)
        captura("0-bienvenida")
        tocar(bienvenida.boton)
        pantalla.onNodeWithText(bienvenida.titulo).assertDoesNotExist()
        pantalla.onNodeWithText(primero).assertIsDisplayed()
        app.close()

        abrir()
        pantalla.onNodeWithText(primero).assertIsDisplayed()
        pantalla.onNodeWithText(bienvenida.titulo).assertDoesNotExist()
    }

    @Test
    fun usoNormalSinInternet() {
        abrir()
        pantalla.onNodeWithText(primero).assertIsDisplayed()
        pantalla.onNodeWithText(general.first().origen!!).assertIsDisplayed()
        captura("1-inicio")

        pantalla.onNode(hasSetTextAction()).performTextInput("zarza ardia")
        pantalla.onNodeWithText(primero).assertDoesNotExist()
        captura("3-busqueda")
        tocar("Éxodo 3:2 a 5")
        val exodo = numero("Éxodo 3:2 a 5")
        pantalla.onNodeWithText("$exodo. Éxodo 3:2 a 5").assertIsDisplayed()
        pantalla.onNodeWithText("$exodo de $total").assertIsDisplayed()

        boton("Agregar a favoritos").performClick()
        boton("Siguiente").performClick()
        pantalla.onNodeWithText(general[exodo].tituloCompleto).assertIsDisplayed()
        captura("4-letra")
        pantalla.onRoot().performTouchInput { swipeLeft() }
        pantalla.onNodeWithText("${exodo + 2} de $total").assertIsDisplayed()
        pantalla.onRoot().performTouchInput { swipeRight() }
        pantalla.onNodeWithText(general[exodo].tituloCompleto).assertIsDisplayed()
        tocar("A+")
        pantalla.onNodeWithText("110 %").assertIsDisplayed()

        boton("Ir a un número").performClick()
        tocar("2")
        tocar("8")
        captura("5-teclado")
        boton("Volver").assertExists()
        tocar("Ir")
        pantalla.onNodeWithText("28 de $total").assertIsDisplayed()

        // La lista muestra dónde se quedó, aunque estaba más abajo.
        boton("Volver").performClick()
        boton("Borrar búsqueda").performClick()
        pestana("Recopilación")
        captura("6-recopilacion")
        tocar("Más coritos")
        if (leerCancionero(incluido).libros.first { it.id == "nuevos" }.total == 0) pantalla.onNodeWithText(SIN_CORITOS).assertIsDisplayed()
        boton("Volver").performClick()
        tocar("Cantando y alabando al Señor")
        pantalla.onNodeWithText("Año 2011").assertIsDisplayed()
        pantalla.onNodeWithText("ANHELO TRABAJAR POR EL SEÑOR").assertIsDisplayed()
        captura("6b-album-por-anio")
        pantalla.onNode(hasSetTextAction()).performTextInput("salvawanna")
        pantalla.onNodeWithText("Año 2013").assertIsDisplayed()
        tocar("KUSIKUNI (Contento Estoy)")
        captura("6c-letra-del-album")
        boton("Volver").performClick()
        boton("Volver").performClick()

        // Favoritos y tamaño siguen ahí al cerrar y abrir.
        app.close()
        abrir()
        pantalla.onNodeWithText("21. KUSIKUNI (Contento Estoy)").assertIsDisplayed()
        captura("6e-marcador")
        tocar("Sigue donde te quedaste")
        pantalla.onNodeWithText("21 de $deSucre").assertIsDisplayed()
        boton("Volver").performClick()
        pestana("Favoritos")
        captura("6d-favoritos")
        tocar("Éxodo 3:2 a 5")
        pantalla.onNodeWithText("1 de 1").assertIsDisplayed()
        pantalla.onNodeWithText("110 %").assertIsDisplayed()
        boton("Quitar de favoritos").performClick()
        pantalla.onNodeWithText("$exodo. Éxodo 3:2 a 5").assertIsDisplayed()
    }

    @Test
    fun ajustesYBuscarEnTodos() {
        abrir()
        boton("Ajustes").performClick()
        pantalla.onNodeWithText("Blanco").assertIsSelected()
        // En Ajustes no se está en ninguna sección, y desde ahí se puede ir a cualquiera.
        ningunaPestana()
        pestana("Coritos")
        pantalla.onNode(hasText("Coritos") and isSelectable()).assertIsSelected()
        pantalla.onNodeWithText("Blanco").assertDoesNotExist()
        boton("Ajustes").performClick()
        captura("11-ajustes")
        pantalla.onNodeWithText("registro", substring = true, ignoreCase = true).assertDoesNotExist()
        pantalla.onNodeWithText("Acerca de la app").performScrollTo().performClick()
        pantalla.onNodeWithText("Versión ${BuildConfig.VERSION_NAME}").assertIsDisplayed()
        ningunaPestana()
        captura("24-acerca")
        // El dedo llega hasta el final de la última tarjeta, sin que la tape el menú.
        repeat(2) { pantalla.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.2f) } }
        pantalla.onNodeWithText("sin internet", substring = true).assertIsDisplayed()
        captura("24c-acerca-abajo")
        boton("Volver").performClick()
        tocar("Oscuro")
        captura("11b-ajustes-oscuro")
        pantalla.onNodeWithText("Acerca de la app").performScrollTo().performClick()
        captura("24b-acerca-oscuro")
        boton("Volver").performClick()
        boton("Volver").performClick()
        captura("12-inicio-oscuro")

        // Desde el inicio se encuentran también los de los álbumes.
        pantalla.onNode(hasSetTextAction()).performTextInput("contento estoy")
        pantalla.onNodeWithText("KUSIKUNI (Contento Estoy)").assertIsDisplayed()
        captura("13-buscar-en-todos")
        tocar("KUSIKUNI (Contento Estoy)")
        pantalla.onNodeWithText("${numero("KUSIKUNI (Contento Estoy)")} de $total").assertIsDisplayed()
        pantalla.onNodeWithText("${numero("KUSIKUNI (Contento Estoy)")}. KUSIKUNI (Contento Estoy)").assertIsDisplayed()
        pantalla.onNodeWithText("Cantando y alabando al Señor, n.º 21").assertIsDisplayed()
        captura("13b-letra-con-su-libro")

        // El tema sigue igual al cerrar y abrir.
        app.close()
        abrir()
        captura("14-sigue-oscuro")
        pantalla.onNodeWithText("De: Cantando y alabando al Señor").assertIsDisplayed()
        boton("Ajustes").performClick()
        pantalla.onNodeWithText("Oscuro").assertIsSelected()
    }

    @Test
    fun enUnAlbumSeBuscaPrimeroAhiYDespuesEnLosOtros() {
        abrir()
        pestana("Recopilación")
        tocar("Salmos y Cánticos de la Biblia")
        pantalla.onNodeWithText("Génesis 1:1").assertIsDisplayed()
        pantalla.onNode(hasSetTextAction()).performTextInput("salvawanna")
        pantalla.onNodeWithText("No está en Salmos y Cánticos de la Biblia. Se encontró en otro libro:").assertIsDisplayed()
        pantalla.onNodeWithText("Cantando y alabando al Señor, n.º 21 · Año 2013").assertIsDisplayed()
        captura("21-encontrado-en-otro-libro")
        tocar("KUSIKUNI (Contento Estoy)")
        pantalla.onNodeWithText("${numero("KUSIKUNI (Contento Estoy)")} de $total").assertIsDisplayed()
        boton("Volver").performClick()
        boton("Borrar búsqueda").performClick()
        pantalla.onNode(hasSetTextAction()).performTextInput("zarza")
        tocar("Éxodo 3:2 a 5")
        pantalla.onNodeWithText("2 de ${leerCancionero(incluido).libros.first().total}").assertIsDisplayed()
        boton("Volver").performClick()
        boton("Volver").performClick()

        // En la lista general van mezclados de la A a la Z, y cada uno dice de qué libro es.
        pestana("Coritos")
        boton("Ir a un número").performClick()
        for (tecla in "276") {
            // Detrás del teclado está la lista, que también tiene números.
            pantalla.onNode(hasText(tecla.toString()) and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        }
        tocar("Ir")
        boton("Siguiente").performClick()
        pantalla.onNodeWithText("277 de $total").assertIsDisplayed()
        pantalla.onNodeWithText(general[276].origen!!).assertIsDisplayed()
        captura("22-siguiente-en-la-general")
        boton("Volver").performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("Estás aquí"), 5_000)
        captura("23-lista-general")
    }

    @Test
    fun losDelCoreroDeSalmosVanAlFinalDeSuLibroYEnLaListaGeneral() {
        val (libro, mas) = leerCancionero(incluido).libros.let { libros -> libros.first() to libros.first { it.id == "nuevos" } }
        abrir()
        // Primero la general: después de abrir una letra, la lista se mueve sola hasta ella.
        for (titulo in listOf("Salmos 4:8", "GLORIA CANTARÉ")) {
            pantalla.onNode(hasScrollToNodeAction()).performScrollToIndex(numero(titulo) - 4)
            captura("42-general-${numero(titulo)}")
            pantalla.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("${numero(titulo)}. $titulo"))
            pantalla.onNodeWithText("${numero(titulo)}. $titulo").assertIsDisplayed()
        }
        for ((album, desde, cuantos) in listOf(Triple(libro, 277, 12), Triple(mas, 188, 4))) {
            pestana("Recopilación")
            pantalla.onNodeWithText(album.nombre).performScrollTo().performClick()
            pantalla.onNode(hasScrollToNodeAction()).performScrollToIndex(album.total - 1)
            captura("40-final-de-${album.id}")
            val nuevos = album.canciones.drop(desde - 1).take(cuantos)
            pantalla.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(nuevos.first().titulo, substring = true))
            pantalla.onNode(hasText(nuevos.first().titulo, substring = true) and hasClickAction()).performClick()
            nuevos.forEachIndexed { i, nuevo ->
                if (i > 0) boton("Siguiente").performClick()
                pantalla.onNodeWithText("${desde + i} de ${album.total}").assertIsDisplayed()
                captura("41-${nuevo.id}")
            }
            boton("Volver").performClick()
            boton("Volver").performClick()
        }
    }

    @Test
    fun alPasarVariosLaListaMuestraElUltimo() {
        abrir()
        tocar(primero)
        repeat(30) { boton("Siguiente").performClick() }
        pantalla.onNodeWithText("31 de $total").assertIsDisplayed()
        boton("Volver").performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("Estás aquí"), 5_000)
        captura("15-lista-con-marcador")

        // Mal escrito también se encuentra.
        pantalla.onNode(hasSetTextAction()).performTextInput("alelulla")
        pantalla.onNodeWithText("Quizás buscabas").assertIsDisplayed()
        captura("16-parecidos")
        boton("Borrar búsqueda").performClick()
        pantalla.onNode(hasSetTextAction()).performTextInput("35")
        captura("17-por-numero")
        // Cada libro tiene un 35, y el teclado puede tapar los últimos.
        pantalla.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Salmos 23:1 a 6 (#1)"))
        tocar("Salmos 23:1 a 6 (#1)")
        pantalla.onNodeWithText("${numero("Salmos 23:1 a 6 (#1)")} de $total").assertIsDisplayed()
    }

    @Test
    fun elMenuRespondeAlDedo() {
        abrir()
        for (nombre in listOf("Favoritos", "Quechua", "Recopilación", "Coritos")) {
            val pestana = pantalla.onNode(hasText(nombre) and isSelectable())
            val centro = pestana.fetchSemanticsNode().boundsInWindow.center
            // Un toque de Android, no uno simulado dentro de la app.
            val ahora = SystemClock.uptimeMillis()
            for (accion in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val toque = MotionEvent.obtain(ahora, SystemClock.uptimeMillis(), accion, centro.x, centro.y, 0)
                toque.source = InputDevice.SOURCE_TOUCHSCREEN
                instrumentacion.uiAutomation.injectInputEvent(toque, true)
            }
            pantalla.waitForIdle()
            pestana.assertIsSelected()
        }
    }

    @Test
    fun himnarioQuechua() {
        val (himnos, coritos) = leerCancionero(incluido).colecciones.first { it.aparte }.albumes!!.map { it.canciones }
        abrir()
        pestana("Quechua")
        // Se entra directo a los himnos, con el tono debajo de cada título.
        pantalla.onNodeWithText("Himnario quechua").assertIsDisplayed()
        // Arriba solo dice cuántos hay de lo que se está viendo.
        pantalla.onNodeWithText("${himnos.size} himnos").assertIsDisplayed()
        pantalla.onNodeWithText(himnos[0].titulo).assertIsDisplayed()
        pantalla.onNodeWithText(himnos[1].tono!!).assertIsDisplayed()
        captura("30-himnos-quechua")
        boton("Ir a un número").performClick()
        for (tecla in "51") {
            pantalla.onNode(hasText(tecla.toString()) and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        }
        tocar("Ir")
        pantalla.onNodeWithText("51 de ${himnos.size}").assertIsDisplayed()
        pantalla.onNodeWithText("Coro:").assertIsDisplayed()
        pantalla.onNodeWithText("Audio no disponible").assertIsDisplayed()
        captura("31-himno-con-coro")
        pantalla.onNodeWithText(himnos[50].autor!!).performScrollTo().assertIsDisplayed()
        captura("31b-autor-abajo")
        boton("Volver").performClick()

        // Arriba se pasa a los coritos.
        pantalla.onNode(hasText("Coritos") and isSelectable() and hasAnySibling(hasText("Himnos"))).performClick()
        pantalla.onNodeWithText(coritos[0].titulo).assertIsDisplayed()
        pantalla.onNodeWithText("${coritos.size} coritos").assertIsDisplayed()
        pantalla.onNodeWithText("${himnos.size} himnos").assertDoesNotExist()
        captura("32-coritos-quechua")
        tocar(coritos[2].titulo)
        pantalla.onNodeWithText("3 de ${coritos.size}").assertIsDisplayed()
        boton("Agregar a favoritos").performClick()
        // Al volver sigue en los coritos.
        boton("Volver").performClick()
        pantalla.onNodeWithText(coritos[2].titulo).assertIsDisplayed()
        pantalla.onNodeWithText("${coritos.size} coritos").assertIsDisplayed()

        // Desde ahí se encuentran también los demás.
        pantalla.onNode(hasSetTextAction()).performTextInput("zarza ardia")
        pantalla.onNodeWithText("No está en Coritos en quechua. Se encontró en otro libro:").assertIsDisplayed()
        boton("Borrar búsqueda").performClick()

        // Y desde la lista general se encuentra uno en quechua, que se abre en su libro.
        pantalla.onNode(hasText("Coritos") and isSelectable() and hasAnySibling(hasText("Favoritos"))).performClick()
        pantalla.onNodeWithText("De: Coritos en quechua").assertIsDisplayed()
        captura("33-inicio-con-marcador")
        pantalla.onNode(hasSetTextAction()).performTextInput(coritos[2].titulo)
        pantalla.onNodeWithText("Coritos en quechua, n.º 3").assertIsDisplayed()
        captura("34-encontrado-desde-el-inicio")
        pantalla.onNode(hasText(coritos[2].titulo) and !hasSetTextAction()).performClick()
        pantalla.onNodeWithText("3 de ${coritos.size}").assertIsDisplayed()
        boton("Volver").performClick()
        boton("Borrar búsqueda").performClick()

        pestana("Favoritos")
        pantalla.onNodeWithText("Coritos en quechua, n.º 3").assertIsDisplayed()
        tocar(coritos[2].titulo)
        boton("Quitar de favoritos").performClick()
        pantalla.onNodeWithText("3. ${coritos[2].titulo}").assertIsDisplayed()
        boton("Volver").performClick()

        boton("Ajustes").performClick()
        tocar("Oscuro")
        pestana("Quechua")
        captura("35-himnario-oscuro")
    }

    @Test
    fun conAtrasSePasaPorElInicioAntesDeSalir() {
        abrir()
        pestana("Recopilación")
        tocar("Cantando y alabando al Señor")
        // El menú sigue a la vista dentro del álbum.
        pantalla.onNode(hasText("Recopilación") and isSelectable()).assertIsSelected().assertIsDisplayed()
        tocar("ANHELO TRABAJAR POR EL SEÑOR")
        pantalla.onNodeWithText("1 de $deSucre").assertIsDisplayed()
        atras()
        pantalla.onNodeWithText("Año 2011").assertIsDisplayed()
        atras()
        pantalla.onNode(hasText("Recopilación") and isSelectable()).assertIsSelected()
        pestana("Favoritos")
        atras()
        pantalla.onNode(hasText("Coritos") and isSelectable()).assertIsSelected()

        // Con algo escrito en el buscador, primero se borra.
        pantalla.onNode(hasSetTextAction()).performTextInput("zarza")
        pantalla.onNodeWithText(primero).assertDoesNotExist()
        atras()
        pantalla.onNodeWithText(primero).assertIsDisplayed()
    }

    @Test
    fun alCambiarDeAnioAvisaYAlVolverMarca() {
        abrir()
        pestana("Recopilación")
        tocar("Cantando y alabando al Señor")
        tocar("DESDE EL PRONTO AMANECER")
        pantalla.onNodeWithText("Año 2011").assertIsDisplayed()
        pantalla.onRoot().performTouchInput { swipeLeft() }
        pantalla.onNodeWithText("7 de $deSucre").assertIsDisplayed()
        // En el título y en el aviso, que se va solo.
        pantalla.onAllNodesWithText("Año 2012").assertCountEquals(2)
        captura("18-aviso-de-anio")
        pantalla.waitUntil(6_000) { pantalla.onAllNodesWithText("Año 2012").fetchSemanticsNodes().size == 1 }

        repeat(20) { boton("Siguiente").performClick() }
        pantalla.onNodeWithText("27 de $deSucre").assertIsDisplayed()
        atras()
        pantalla.waitUntilAtLeastOneExists(hasText("Estás aquí"), 5_000)
        pantalla.onNodeWithText("Estás aquí").assertIsDisplayed()
        captura("19-lista-por-anio-con-marcador")
    }

    @Test
    fun alCerrarElBuscadorSinEscribirSigueEnLaLista() {
        abrir()
        pestana("Recopilación")
        tocar("Cantando y alabando al Señor")
        pantalla.onNode(hasSetTextAction()).performClick()
        pantalla.onNode(hasSetTextAction()).assertIsFocused()
        Thread.sleep(2_000) // Lo que tarda en subir el teclado.
        pantalla.waitForIdle() // En las pruebas, la pantalla no se entera de nada hasta que se la espera.
        atrasDeAndroid()
        pantalla.onNode(hasSetTextAction()).assertIsNotFocused()
        pantalla.onNodeWithText("Año 2011").assertIsDisplayed()
        captura("20-lista-sin-buscador")
        atrasDeAndroid()
        pantalla.onNode(hasText("Recopilación") and isSelectable()).assertIsSelected()
    }

    /** El "atrás" de verdad, que primero baja el teclado. */
    private fun atrasDeAndroid() {
        instrumentacion.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        Thread.sleep(1_500)
        pantalla.waitForIdle()
    }

    @Test
    fun coroConMarcas() {
        abrir()
        for ((buscar, titulo) in listOf("oro afinado" to "Salmos 19:7 a 10", "la tierra sea removida bis" to "Salmos 46:1 a 3 (#2)")) {
            pantalla.onNode(hasSetTextAction()).performTextInput(buscar)
            tocar(titulo)
            captura("7-$titulo".replace(Regex("[^\\w-]+"), "_"))
            boton("Volver").performClick()
            boton("Borrar búsqueda").performClick()
        }
    }

    @Test
    fun llegaUnCoritoNuevoSinInstalarNada() {
        servir()
        publicado = conAlbumNuevo("Corito nuevo uno", "Corito nuevo dos")
        // Como los guarda la app desde la versión 1.0.
        contexto.getSharedPreferences("coritos", Context.MODE_PRIVATE).edit()
            .putStringSet("favoritos", setOf("sc-035", "sucre-2026-61")).putString("marcador", "coritos/sc-035").commit()

        abrir()
        pantalla.waitUntilAtLeastOneExists(hasText("Se agregaron 2 coritos"), 20_000)
        captura("8-aviso")
        tocar("Entendido")
        app.close()
        servidor?.close()

        // Sin internet, siguen estando y no se avisa otra vez.
        abrir()
        pantalla.onNodeWithText("Se agregaron 2 coritos").assertDoesNotExist()
        pestana("Recopilación")
        pantalla.onNodeWithText("Álbum nuevo").performScrollTo().performClick()
        pantalla.onNodeWithText("Corito nuevo dos").assertIsDisplayed()
        captura("9-recopilacion-con-coritos")
        boton("Volver").performClick()

        // Los favoritos y el marcador no se pierden.
        pestana("Favoritos")
        pantalla.onNodeWithText("2 coritos").assertIsDisplayed()
        pantalla.onNodeWithText("Salmos 23:1 a 6 (#1)").assertIsDisplayed()
        pestana("Coritos")
        pantalla.onNodeWithText("${numero("Salmos 23:1 a 6 (#1)")}. Salmos 23:1 a 6 (#1)").assertIsDisplayed()
    }

    @Test
    fun elContenidoCambiaSinInstalarNada() {
        servir()
        val datos = JSONObject(publicado)
        datos.put("version", datos.getInt("version") + 1)
        val libro = datos.getJSONArray("colecciones").getJSONObject(0)
        val albumes = datos.getJSONArray("colecciones").getJSONObject(1).getJSONArray("albumes")
        fun album(id: String) = (0 until albumes.length()).map(albumes::getJSONObject).first { it.getString("id") == id }
        fun nueva(id: String, numero: Int, titulo: String) = JSONObject().put("id", id).put("numero", numero)
            .put("titulo", titulo).put("letra", JSONArray().put("\tLetra de prueba"))
        // Uno corregido, uno nuevo en cada álbum que ya está, un álbum entero, y otros nombres y otro orden.
        libro.getJSONArray("canciones").getJSONObject(34).put("titulo", "Título corregido")
        album("sucre-2026").put("nombre", "Sucre").getJSONArray("canciones").put(nueva("prueba-1", deSucre + 1, "Corito de Sucre"))
        album("nuevos").put("nombre", "Recién llegados")
            .put("canciones", JSONArray().put(nueva("prueba-2", 1, "Primero nuevo")))
        val otro = JSONObject().put("id", "otro").put("nombre", "Otro libro")
            .put("canciones", JSONArray().put(nueva("prueba-3", 1, "Corito de otro libro")))
        datos.getJSONArray("colecciones").getJSONObject(1)
            .put("albumes", JSONArray().put(otro).put(album("nuevos")).put(album("sucre-2026")))
        datos.getJSONObject("lista").put("titulos", "letra").put("libro", false)
        // Un audio, otro diseño y otro icono.
        libro.put("diseno", "himnario").put("icono", JSONObject().put("dibujo", "M4,4h16v16h-16z").put("lleno", "M4,4h16v16h-16z"))
        libro.getJSONArray("canciones").getJSONObject(34).put("audio", grabacion().toURI().toString())
        publicado = datos.toString()
        contexto.getSharedPreferences("coritos", Context.MODE_PRIVATE).edit()
            .putStringSet("favoritos", setOf("sc-035", "sucre-2026-61")).putString("marcador", "coritos/sc-035").commit()

        abrir()
        pantalla.waitUntilAtLeastOneExists(hasText("Se agregaron 3 coritos"), 20_000)
        tocar("Entendido")
        val cambiada = leerCancionero(publicado).general
        pantalla.onNodeWithText("${cambiada.total} coritos").assertIsDisplayed()
        pantalla.onNodeWithText("${cambiada.canciones.first { it.id == "sc-035" }.numero}. Título corregido").assertIsDisplayed()
        // También cambia cómo se ve la lista.
        pantalla.onNodeWithText("A").assertIsDisplayed()
        pantalla.onNodeWithText(general.first().origen!!).assertDoesNotExist()
        captura("26-lista-con-letras")
        pestana("Favoritos")
        pantalla.onNodeWithText("2 coritos").assertIsDisplayed()
        pantalla.onNodeWithText("Título corregido").assertIsDisplayed()
        pestana("Recopilación")
        for (nombre in listOf("Sucre", "Otro libro")) pantalla.onNodeWithText(nombre).assertExists()
        captura("25-contenido-cambiado")
        pantalla.onNodeWithText("Recién llegados").performScrollTo().performClick()
        tocar("Primero nuevo")
        pantalla.onNodeWithText("1 de 1").assertIsDisplayed()
        boton("Volver").performClick()

        // Se puede escuchar, y se detiene sola al salir.
        pestana("Favoritos")
        tocar("Título corregido")
        repeat(2) {
            tocar("Escuchar")
            pantalla.waitUntilAtLeastOneExists(hasText("Pausar"), 10_000)
            if (it == 0) captura("27-con-audio")
            tocar("Pausar")
        }
        pantalla.onNodeWithText("Escuchar").assertIsDisplayed()
    }

    @Test
    fun lleganConLaAppAbiertaYAlRefrescar() {
        servir()
        abrir()
        deslizar()
        captura("10-refrescar")
        // Mientras refresca, no hace caso si se desliza otra vez. Al terminar anota qué versión del repositorio revisó.
        val marca = File(contexto.filesDir, "coritos.marca")
        pantalla.waitUntil(20_000) { marca.exists() && marca.readText().startsWith(commit()) }
        Thread.sleep(500)

        publicado = conAlbumNuevo("Corito nuevo uno")
        deslizar()
        pantalla.waitUntilAtLeastOneExists(hasText("Se agregó 1 corito"), 10_000)
        tocar("Entendido")

        // Sin tocar nada, llega solo. Mientras se lee una letra, el aviso espera.
        tocar(primero)
        publicado = conAlbumNuevo("Corito nuevo uno", "Corito nuevo dos", "Corito nuevo tres")
        Thread.sleep(25_000)
        pantalla.onNodeWithText("Se agregaron 2 coritos").assertDoesNotExist()
        boton("Volver").performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("Se agregaron 2 coritos"), 5_000)
    }

    private fun deslizar() = pantalla.onRoot().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.8f) }

    /** Los coritos del APK más un álbum con [titulos]. */
    private fun conAlbumNuevo(vararg titulos: String): String {
        val datos = JSONObject(incluido)
        datos.put("version", datos.getInt("version") + titulos.size)
        val nuevos = JSONArray()
        for ((i, titulo) in titulos.withIndex()) {
            nuevos.put(
                JSONObject().put("id", "nuevo-$i").put("numero", i + 1).put("titulo", titulo)
                    .put("letra", JSONArray().put("\tLetra de prueba")),
            )
        }
        datos.getJSONArray("colecciones").getJSONObject(1).getJSONArray("albumes")
            .put(JSONObject().put("id", "nuevo").put("nombre", "Álbum nuevo").put("canciones", nuevos))
        return datos.toString()
    }

    /** [json] con la firma en la segunda línea, como lo deja scripts/firmar.py. */
    private fun firmado(json: String): String {
        val texto = json.replaceFirst(Regex("\\{\\s*(\"firma\":\\s*\"[^\"]*\",)?"), "{\n")
        val firma = Signature.getInstance("SHA256withECDSA").run {
            initSign(llaves.private)
            update(texto.toByteArray())
            sign()
        }.joinToString("") { "%02x".format(it) }
        return texto.replaceFirst("{\n", "{\n \"firma\": \"$firma\",\n")
    }

    /** Diez segundos de silencio. */
    private fun grabacion() = File(contexto.filesDir, "prueba.wav").apply {
        val datos = ByteArray(80_000) { 128.toByte() }
        val cabecera = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + datos.size).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(8_000).putInt(8_000).putShort(1).putShort(8)
            .put("data".toByteArray()).putInt(datos.size)
        writeBytes(cabecera.array() + datos)
    }

    private fun commit() = "%040x".format(publicado.hashCode())

    /** Hace de GitHub: responde la lista de ramas y el archivo [publicado]. */
    private fun servir() {
        val socket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        servidor = socket
        publicado = incluido
        fuente = "http://127.0.0.1:${socket.localPort}".let { Fuente("$it/ramas", "$it/archivo/%s", "$it/respaldo", llaves.public) }
        thread {
            runCatching {
                while (true) socket.accept().use { cliente ->
                    val lector = cliente.getInputStream().bufferedReader()
                    val pideRamas = lector.readLine().contains("/ramas")
                    while (!lector.readLine().isNullOrEmpty()) Unit
                    val cuerpo = (if (pideRamas) "003d${commit()} refs/heads/main\n" else firmado(publicado)).toByteArray()
                    cliente.getOutputStream().run {
                        write("HTTP/1.1 200 OK\r\nContent-Length: ${cuerpo.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(cuerpo)
                        flush()
                    }
                }
            }
        }
    }
}
