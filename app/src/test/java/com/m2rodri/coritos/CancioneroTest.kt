package com.m2rodri.coritos

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Revisa el archivo real que se publica, con el mismo código que lo lee en el celular. */
class CancioneroTest {
    private val archivo = File("../contenido/coritos.json").readText()
    private val cancionero = leerCancionero(archivo)
    private val coritos = cancionero.colecciones.first { it.id == "coritos" }.canciones

    @Test
    fun `el archivo publicado esta firmado y cualquier cambio anula la firma`() {
        val llave = leerLlave(BuildConfig.LLAVE_CORITOS)
        assertTrue("Falta firmar: python3 scripts/firmar.py ruta/a/la/llave.pem", firmaValida(archivo, llave))
        assertFalse(firmaValida(archivo.replaceFirst("Génesis", "Genesis"), llave))
        assertFalse(firmaValida("$archivo ", llave))
        assertFalse(firmaValida(archivo.lines().filterNot { "\"firma\"" in it }.joinToString("\n"), llave))
    }

    @Test
    fun `los coritos van numerados en orden y sin saltos`() {
        assertEquals((1..coritos.size).toList(), coritos.map { it.numero })
    }

    @Test
    fun `la lista general tiene todo una vez y cada libro lo suyo`() {
        val general = cancionero.general
        assertEquals("coritos", general.id)
        assertEquals((1..cancionero.canciones.size).toList(), general.canciones.map { it.numero })
        assertEquals(coritos.map { it.id }, general.canciones.take(276).map { it.id })
        assertEquals(cancionero.canciones.map { it.id }.toSet(), general.canciones.map { it.id }.toSet())
        assertEquals(cancionero.canciones.size, cancionero.secciones[1].total)
        assertEquals("Salmos y Cánticos de la Biblia", cancionero.libros.first().nombre)
    }

    @Test
    fun `se puede agregar en un libro sin cambiar los numeros de la lista general`() {
        fun leer(orden: String) = leerCancionero(
            """{"formato":1,"version":1,"acerca":[],$orden"colecciones":[
                {"id":"c","nombre":"C","canciones":[{"id":"a","titulo":"a","letra":["x"]},{"id":"nueva","titulo":"n","letra":["x"]}]},
                {"id":"r","nombre":"R","albumes":[{"id":"s","nombre":"S","canciones":[{"id":"b","titulo":"b","letra":["x"]}]}]}]}""",
        ).general.canciones.map { it.id }
        assertEquals(listOf("a", "nueva", "b"), leer(""))
        assertEquals(listOf("a", "b", "nueva"), leer(""""orden":["a","b"],"""))
    }

    @Test
    fun `Acerca de la app dice de quien es`() {
        assertEquals(listOf("Los coritos", null, "Esta aplicación"), cancionero.presentacion.map { it.titulo })
    }

    @Test
    fun `en un album, los numeros suben y cada grupo va seguido`() {
        for (album in cancionero.listas) {
            val numeros = album.canciones.mapNotNull { it.numero }
            assertEquals(album.id, numeros.sorted().distinct(), numeros)
            val grupos = album.canciones.map { it.grupo }
            val tramos = grupos.filterIndexed { i, grupo -> i == 0 || grupo != grupos[i - 1] }
            assertEquals(album.id, tramos.distinct(), tramos)
        }
    }

    @Test
    fun `las etiquetas de negrita y cursiva estan bien escritas`() {
        for (cancion in cancionero.canciones) for (linea in cancion.letra) {
            assertFalse("${cancion.id}: $linea", textoPlano(linea).contains(Regex("[<>]")))
            for (etiqueta in listOf("b", "i")) {
                assertEquals(
                    "${cancion.id}: $linea",
                    linea.split("<$etiqueta>").size,
                    linea.split("</$etiqueta>").size,
                )
            }
        }
    }

    @Test
    fun `separa negritas y cursivas`() {
        assertEquals(
            listOf(Tramo("a ", false, false), Tramo("b", true, false), Tramo(" <c>", true, true)),
            tramos("a <b>b<i> &lt;c></i></b>"),
        )
    }
}
