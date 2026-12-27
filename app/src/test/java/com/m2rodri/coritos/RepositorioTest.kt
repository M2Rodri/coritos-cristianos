package com.m2rodri.coritos

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RepositorioTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private var publicado = ""
    private var ramasCaidas = false
    private val pedidos = mutableListOf<String>()
    private val respuestas = mutableListOf<Int>()
    private val servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/ramas") { pedido ->
            val cuerpo = "0000${commit()} HEAD\n003d${commit()} refs/heads/main\n003d${"b".repeat(40)} refs/heads/main2\n".toByteArray()
            pedido.sendResponseHeaders(if (ramasCaidas) 503 else 200, cuerpo.size.toLong())
            pedido.responseBody.write(cuerpo)
            pedido.close()
        }
        createContext("/archivo/") { pedido ->
            pedidos += pedido.requestURI.path.substringAfterLast('/')
            val etag = "\"${publicado.hashCode()}\""
            val codigo = if (pedido.requestHeaders.getFirst("If-None-Match") == etag) 304 else 200
            respuestas += codigo
            pedido.responseHeaders.add("ETag", etag)
            val cuerpo = publicado.toByteArray()
            pedido.sendResponseHeaders(codigo, if (codigo == 304) -1 else cuerpo.size.toLong())
            if (codigo == 200) pedido.responseBody.write(cuerpo)
            pedido.close()
        }
        start()
    }

    private fun commit() = "%040x".format(publicado.hashCode())

    @After
    fun apagar() = servidor.stop(0)

    private fun json(version: Int, vararg titulos: String, formato: Int = 1) =
        """{"formato":$formato,"version":$version,"acerca":[],"colecciones":[{"id":"c","nombre":"C","canciones":[""" +
            titulos.joinToString(",") { """{"id":"$it","titulo":"$it","letra":["\tñandú"]}""" } + "]}]}"

    private fun repositorio(incluido: String = json(1, "a")) =
        Repositorio(carpeta.root, fuente) { incluido }

    private val fuente = "http://127.0.0.1:${servidor.address.port}".let { Fuente("$it/ramas", "$it/archivo/%s") }

    private fun Repositorio.nuevo(actual: Cancionero) = (buscarActualizacion(actual) as? Resultado.Nuevo)?.cancionero

    @Test
    fun `baja las canciones nuevas y quedan guardadas para usar sin internet`() {
        publicado = json(2, "a", "b", "c")
        val actual = repositorio().cargar()
        val nuevo = repositorio().nuevo(actual)!!
        assertEquals(listOf("b", "c"), nuevo.nuevasDesde(actual).single().canciones.map { it.titulo })

        servidor.stop(0)
        val sinInternet = repositorio()
        assertEquals(nuevo, sinInternet.cargar())
        assertEquals(Resultado.SinInternet, sinInternet.buscarActualizacion(nuevo))
    }

    @Test
    fun `puede llegar un album entero que el APK no conocia`() {
        val actual = repositorio().cargar()
        val cancion = """{"id":"n1","numero":1,"titulo":"n1","letra":["\tx"]}"""
        val album = """{"id":"nuevo","nombre":"Nuevo","detalle":"2027","canciones":[$cancion]}"""
        publicado = json(2, "a").removeSuffix("]}") + """,{"id":"r","nombre":"R","albumes":[$album]}]}"""
        val nuevo = repositorio().nuevo(actual)!!
        assertEquals(listOf("Nuevo"), nuevo.nuevasDesde(actual).map { it.nombre })
        assertEquals(1, nuevo.colecciones[1].total)
    }

    @Test
    fun `si no hubo cambios no vuelve a descargar`() {
        publicado = json(2, "a", "b")
        val nuevo = repositorio().nuevo(repositorio().cargar())!!
        assertEquals(Resultado.SinCambios, repositorio().buscarActualizacion(nuevo))
        assertEquals(listOf(200), respuestas)
        assertEquals(listOf(commit()), pedidos)
    }

    @Test
    fun `sin la lista de ramas usa el archivo de main`() {
        ramasCaidas = true
        publicado = json(2, "a", "b")
        val nuevo = repositorio().nuevo(repositorio().cargar())!!
        assertEquals(Resultado.SinCambios, repositorio().buscarActualizacion(nuevo))
        assertEquals(listOf("main", "main"), pedidos)
        assertEquals(listOf(200, 304), respuestas)
    }

    @Test
    fun `si se pierde lo descargado lo baja de nuevo`() {
        publicado = json(2, "a", "b")
        repositorio().nuevo(repositorio().cargar())
        carpeta.root.resolve("coritos.json").writeText("roto")
        assertEquals(2, repositorio().nuevo(repositorio().cargar())?.version)
    }

    @Test
    fun `ignora un archivo danado y se recupera cuando lo corrigen`() {
        val actual = repositorio().cargar()
        for (malo in listOf("", "<html>", json(2), json(2, "b", "b"), json(2, "b", formato = 2))) {
            publicado = malo
            assertNull(repositorio().nuevo(actual))
            assertEquals(actual, repositorio().cargar())
        }
        publicado = json(3, "a", "b")
        assertEquals(3, repositorio().nuevo(actual)?.version)
    }

    @Test
    fun `un APK mas nuevo que lo descargado usa lo del APK`() {
        publicado = json(2, "a", "b")
        repositorio().buscarActualizacion(repositorio().cargar())
        val apkNuevo = repositorio(json(5, "z"))
        assertEquals(5, apkNuevo.cargar().version)
        assertEquals(Resultado.SinCambios, apkNuevo.buscarActualizacion(apkNuevo.cargar()))
    }
}
