package com.m2rodri.coritos

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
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

    @Before
    fun limpiar() {
        contexto.filesDir.listFiles { it -> it.name.startsWith("coritos") }?.forEach { it.delete() }
        contexto.getSharedPreferences("coritos", Context.MODE_PRIVATE).edit().clear().commit()
        fuente = Fuente("http://127.0.0.1:1/", "http://127.0.0.1:1/%s") // Nadie responde: como estar sin internet.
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

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()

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
    fun usoNormalSinInternet() {
        abrir()
        captura("1-inicio")
        tocar("Coritos")
        pantalla.onNodeWithText("Génesis 1:1").assertIsDisplayed()
        captura("2-lista")

        pantalla.onNode(hasSetTextAction()).performTextInput("zarza ardia")
        pantalla.onNodeWithText("Génesis 1:1").assertDoesNotExist()
        captura("3-busqueda")
        tocar("Éxodo 3:2 a 5")
        pantalla.onNodeWithText("2. Éxodo 3:2 a 5").assertIsDisplayed()
        pantalla.onNodeWithText("2 de 276").assertIsDisplayed()

        boton("Agregar a favoritos").performClick()
        boton("Siguiente").performClick()
        pantalla.onNodeWithText("3. Números 6:24 a 26").assertIsDisplayed()
        captura("4-letra")
        pantalla.onRoot().performTouchInput { swipeLeft() }
        pantalla.onNodeWithText("4 de 276").assertIsDisplayed()
        pantalla.onRoot().performTouchInput { swipeRight() }
        pantalla.onNodeWithText("3. Números 6:24 a 26").assertIsDisplayed()
        tocar("A+")
        pantalla.onNodeWithText("110 %").assertIsDisplayed()

        boton("Ir a un número").performClick()
        tocar("2")
        tocar("8")
        captura("5-teclado")
        boton("Volver").assertExists()
        tocar("Ir")
        pantalla.onNodeWithText("28 de 276").assertIsDisplayed()

        boton("Volver").performClick()
        boton("Volver").performClick()
        tocar("Recopilación")
        captura("6-recopilacion")
        tocar("Cantando y alabando al Señor")
        pantalla.onNodeWithText("2011").assertIsDisplayed()
        pantalla.onNodeWithText("ANHELO TRABAJAR POR EL SEÑOR").assertIsDisplayed()
        captura("6b-album-por-anio")
        pantalla.onNode(hasSetTextAction()).performTextInput("salvawanna")
        pantalla.onNodeWithText("2013").assertIsDisplayed()
        tocar("KUSIKUNI (Contento Estoy)")
        captura("6c-letra-del-album")
        boton("Volver").performClick()
        boton("Volver").performClick()
        boton("Volver").performClick()

        // Favoritos y tamaño siguen ahí al cerrar y abrir.
        app.close()
        abrir()
        tocar("Favoritos")
        tocar("Éxodo 3:2 a 5")
        pantalla.onNodeWithText("1 de 1").assertIsDisplayed()
        pantalla.onNodeWithText("110 %").assertIsDisplayed()
        boton("Quitar de favoritos").performClick()
        pantalla.onNodeWithText("2. Éxodo 3:2 a 5").assertIsDisplayed()
    }

    @Test
    fun temaBusquedaYRecientes() {
        abrir()
        boton("Tema blanco u oscuro").performClick()
        captura("11-elegir-tema")
        tocar("Oscuro")
        captura("12-inicio-oscuro")

        tocar("Buscar en todos los coritos")
        pantalla.onNode(hasSetTextAction()).performTextInput("contento estoy")
        pantalla.onNodeWithText("KUSIKUNI (Contento Estoy)").assertIsDisplayed()
        captura("13-buscar-en-todos")
        tocar("KUSIKUNI (Contento Estoy)")
        pantalla.onNodeWithText("21 de 79").assertIsDisplayed()
        Thread.sleep(6_000)
        boton("Volver").performClick()
        boton("Volver").performClick()

        boton("Ir a un número").performClick()
        tocar("7")
        tocar("Ir")
        pantalla.onNodeWithText("7 de 276").assertIsDisplayed()
        Thread.sleep(6_000)

        // El tema y los últimos cantados siguen ahí al cerrar y abrir.
        app.close()
        abrir()
        captura("14-inicio-con-recientes")
        boton("Tema blanco u oscuro").performClick()
        tocar("Blanco")
        captura("15-inicio-blanco-con-recientes")
        tocar("1° Crónicas 16:31")
        pantalla.onNodeWithText("7 de 276").assertIsDisplayed()
        captura("16-letra-blanca")
    }

    @Test
    fun coroConMarcas() {
        abrir()
        tocar("Coritos")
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

        abrir()
        pantalla.waitUntilAtLeastOneExists(hasText("Se agregaron 2 coritos"), 20_000)
        captura("8-aviso")
        tocar("Entendido")
        app.close()
        servidor?.close()

        // Sin internet, siguen estando y no se avisa otra vez.
        abrir()
        pantalla.onNodeWithText("Se agregaron 2 coritos").assertDoesNotExist()
        tocar("Recopilación")
        tocar("Álbum nuevo")
        pantalla.onNodeWithText("Corito nuevo dos").assertIsDisplayed()
        captura("9-recopilacion-con-coritos")
    }

    @Test
    fun lleganConLaAppAbiertaYAlRefrescar() {
        servir()
        abrir()
        deslizar()
        captura("10-refrescar")

        publicado = conAlbumNuevo("Corito nuevo uno")
        deslizar()
        pantalla.waitUntilAtLeastOneExists(hasText("Se agregó 1 corito"), 10_000)
        tocar("Entendido")

        // Sin tocar nada, llega solo. Mientras se lee una letra, el aviso espera.
        tocar("Coritos")
        tocar("Génesis 1:1")
        publicado = conAlbumNuevo("Corito nuevo uno", "Corito nuevo dos", "Corito nuevo tres")
        Thread.sleep(25_000)
        pantalla.onNodeWithText("Se agregaron 2 coritos").assertDoesNotExist()
        boton("Volver").performClick()
        pantalla.waitUntilAtLeastOneExists(hasText("Se agregaron 2 coritos"), 5_000)
    }

    private fun deslizar() = pantalla.onRoot().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.8f) }

    /** Los coritos del APK más un álbum con [titulos]. */
    private fun conAlbumNuevo(vararg titulos: String): String {
        val datos = JSONObject(contexto.assets.open("coritos.json").use { it.readBytes().decodeToString() })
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

    /** Hace de GitHub: responde la lista de ramas y el archivo [publicado]. */
    private fun servir() {
        val socket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        servidor = socket
        publicado = contexto.assets.open("coritos.json").use { it.readBytes().decodeToString() }
        fuente = "http://127.0.0.1:${socket.localPort}".let { Fuente("$it/ramas", "$it/archivo/%s") }
        thread {
            runCatching {
                while (true) socket.accept().use { cliente ->
                    val lector = cliente.getInputStream().bufferedReader()
                    val pideRamas = lector.readLine().contains("/ramas")
                    while (!lector.readLine().isNullOrEmpty()) Unit
                    val commit = "%040x".format(publicado.hashCode())
                    val cuerpo = (if (pideRamas) "003d$commit refs/heads/main\n" else publicado).toByteArray()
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
