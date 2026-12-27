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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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

    @Before
    fun limpiar() {
        contexto.filesDir.listFiles { it -> it.name.startsWith("coritos") }?.forEach { it.delete() }
        contexto.getSharedPreferences("coritos", Context.MODE_PRIVATE).edit().clear().commit()
        urlCoritos = "http://127.0.0.1:1/" // Nadie responde: como estar sin internet.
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
        val datos = JSONObject(contexto.assets.open("coritos.json").use { it.readBytes().decodeToString() })
        datos.put("version", datos.getInt("version") + 1)
        val nuevos = JSONArray()
        for ((i, titulo) in listOf("Corito nuevo uno", "Corito nuevo dos").withIndex()) {
            nuevos.put(
                JSONObject().put("id", "nuevo-$i").put("numero", i + 1).put("titulo", titulo)
                    .put("letra", JSONArray().put("\tLetra de prueba")),
            )
        }
        datos.getJSONArray("colecciones").getJSONObject(1).getJSONArray("albumes")
            .put(JSONObject().put("id", "nuevo").put("nombre", "Álbum nuevo").put("canciones", nuevos))
        servir(datos.toString())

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

    private fun servir(json: String) {
        val socket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        servidor = socket
        urlCoritos = "http://127.0.0.1:${socket.localPort}/coritos.json"
        val cuerpo = json.toByteArray()
        thread {
            runCatching {
                while (true) socket.accept().use { cliente ->
                    val lector = cliente.getInputStream().bufferedReader()
                    while (!lector.readLine().isNullOrEmpty()) Unit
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
