package com.m2rodri.coritos

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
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
    private var githubSaturado = false
    private var respaldo = ""
    private val llaves = nuevasLlaves()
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
            if (githubSaturado) {
                respuestas += 429
                pedido.sendResponseHeaders(429, -1)
                pedido.close()
                return@createContext
            }
            respuestas += codigo
            pedido.responseHeaders.add("ETag", etag)
            val cuerpo = publicado.toByteArray()
            pedido.sendResponseHeaders(codigo, if (codigo == 304) -1 else cuerpo.size.toLong())
            if (codigo == 200) pedido.responseBody.write(cuerpo)
            pedido.close()
        }
        createContext("/respaldo") { pedido ->
            val cuerpo = respaldo.toByteArray()
            pedido.sendResponseHeaders(200, cuerpo.size.toLong())
            pedido.responseBody.write(cuerpo)
            pedido.close()
        }
        start()
    }

    private fun nuevasLlaves(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    private fun firmar(texto: String, con: KeyPair = llaves): String {
        val firma = Signature.getInstance("SHA256withECDSA").run {
            initSign(con.private)
            update(texto.toByteArray())
            sign()
        }.joinToString("") { "%02x".format(it) }
        return texto.replaceFirst("{\n", "{\n \"firma\": \"$firma\",\n")
    }

    private fun commit() = "%040x".format(publicado.hashCode())

    @After
    fun apagar() = servidor.stop(0)

    private fun json(version: Int, vararg titulos: String, formato: Int = 1) = firmar(sinFirma(version, *titulos, formato = formato))

    private fun sinFirma(version: Int, vararg titulos: String, formato: Int = 1) =
        "{\n" + """"formato":$formato,"version":$version,"acerca":[],"colecciones":[{"id":"c","nombre":"C","canciones":[""" +
            titulos.joinToString(",") { """{"id":"$it","titulo":"$it","letra":["\tñandú"]}""" } + "]}]}"

    private fun repositorio(incluido: String = json(1, "a")) =
        Repositorio(carpeta.root, fuente) { incluido }

    private val fuente = "http://127.0.0.1:${servidor.address.port}".let { Fuente("$it/ramas", "$it/archivo/%s", "$it/respaldo", llaves.public) }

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
        publicado = firmar(sinFirma(2, "a").removeSuffix("]}") + """,{"id":"r","nombre":"R","albumes":[$album]}]}""")
        val nuevo = repositorio().nuevo(actual)!!
        assertEquals(listOf("Nuevo"), nuevo.nuevasDesde(actual).map { it.nombre })
        assertEquals(1, nuevo.colecciones[1].total)
    }

    @Test
    fun `si no hubo cambios no vuelve a descargar`() {
        publicado = json(2, "a", "b")
        val nuevo = repositorio().nuevo(repositorio().cargar())!!
        assertEquals(Resultado.SinCambios, repositorio().buscarActualizacion(nuevo))
        assertEquals(nuevo, repositorio().publicado())
        assertEquals(listOf("main", "main", "main"), pedidos)
        assertEquals(listOf(200, 304, 304), respuestas)
    }

    @Test
    fun `al instante pide el archivo exacto, una sola vez`() {
        publicado = json(2, "a", "b")
        val nuevo = (repositorio().buscarActualizacion(repositorio().cargar(), alInstante = true) as Resultado.Nuevo).cancionero
        assertEquals(Resultado.SinCambios, repositorio().buscarActualizacion(nuevo, alInstante = true))
        assertEquals(listOf(commit()), pedidos)
        assertEquals(listOf(200), respuestas)
    }

    @Test
    fun `si GitHub no atiende usa el respaldo, y si esta atrasado no pierde nada`() {
        githubSaturado = true
        respaldo = json(2, "a", "b")
        val nuevo = repositorio().nuevo(repositorio().cargar())!!
        assertEquals(2, nuevo.version)
        respaldo = json(1, "a")
        assertEquals(Resultado.SinCambios, repositorio().buscarActualizacion(nuevo))
        assertEquals(nuevo, repositorio().cargar())

        githubSaturado = false
        publicado = json(3, "a", "b", "c")
        assertEquals(3, repositorio().nuevo(nuevo)?.version)
    }

    @Test
    fun `solo acepta lo que firmo el dueno`() {
        val actual = repositorio().cargar()
        val bueno = json(9, "b")
        for (falso in listOf(sinFirma(9, "b"), firmar(sinFirma(9, "b"), nuevasLlaves()), bueno.replace("ñandú", "otra"))) {
            publicado = falso
            assertNull(repositorio().nuevo(actual))
            assertNull(repositorio().publicado())
        }
        publicado = bueno
        assertEquals(9, repositorio().nuevo(actual)?.version)
    }

    @Test
    fun `no baja un archivo sin fin`() {
        publicado = json(2, "a", "b") + " ".repeat(6 * 1024 * 1024)
        respaldo = publicado
        assertEquals(Resultado.SinInternet, repositorio().buscarActualizacion(repositorio().cargar()))
    }

    @Test
    fun `sin la lista de ramas usa el archivo de main`() {
        ramasCaidas = true
        publicado = json(2, "a", "b")
        val nuevo = (repositorio().buscarActualizacion(repositorio().cargar(), alInstante = true) as Resultado.Nuevo).cancionero
        assertEquals(Resultado.SinCambios, repositorio().buscarActualizacion(nuevo, alInstante = true))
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
