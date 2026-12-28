package com.m2rodri.coritos

import android.content.pm.PackageInstaller
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ActualizadorTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private var pedidos = 0
    private val servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/app.apk") { pedido ->
            pedidos++
            pedido.sendResponseHeaders(200, 3)
            pedido.responseBody.write("abc".toByteArray())
            pedido.close()
        }
        start()
    }

    private fun version(sha256: String) =
        VersionApp(3, "1.2", "http://127.0.0.1:${servidor.address.port}/app.apk", sha256)

    @After
    fun apagar() = servidor.stop(0)

    @Test
    fun `baja el APK una sola vez`() {
        val version = version("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        val avance = mutableListOf<Int>()
        assertNull(apkBajado(version, carpeta.root))
        repeat(2) { assertEquals("abc", bajarApk(version, carpeta.root, avance::add).readText()) }
        assertEquals(100, avance.last())
        assertEquals("abc", apkBajado(version, carpeta.root)?.readText())
        assertEquals(1, pedidos)
    }

    @Test
    fun `rechaza un APK danado`() {
        assertThrows(IOException::class.java) { bajarApk(version("0".repeat(64)), carpeta.root) }
        assertEquals(emptyList<String>(), carpeta.root.list()!!.filter { it.endsWith(".apk") })
    }

    @Test
    fun `dice por que no se instalo`() {
        val rechazada = problemaAlInstalar(PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_VERIFICATION_FAILURE: x")
        assertEquals(
            "Play Protect, la seguridad de Google, no la dejó instalar. (3: INSTALL_FAILED_VERIFICATION_FAILURE: x)",
            rechazada,
        )
        assertEquals("Se canceló la instalación. (3)", problemaAlInstalar(PackageInstaller.STATUS_FAILURE_ABORTED, null))
        assertEquals("Android no la dejó instalar. (1)", problemaAlInstalar(PackageInstaller.STATUS_FAILURE, ""))
    }

    @Test
    fun `lee la version publicada y un error en ella no quita los coritos`() {
        fun leer(app: String) = leerCancionero(
            """{"formato":1,"version":2,"acerca":[],"app":$app,"colecciones":[{"id":"c","nombre":"C",
                "canciones":[{"id":"a","titulo":"a","letra":["\tx"]}]}]}""",
        ).app
        assertEquals(VersionApp(3, "1.2", "u", "s"), leer("""{"codigo":3,"nombre":"1.2","url":"u","sha256":"s"}"""))
        assertNull(leer("""{"codigo":"x"}"""))
    }
}
