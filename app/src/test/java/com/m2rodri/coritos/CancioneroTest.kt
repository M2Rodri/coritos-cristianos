package com.m2rodri.coritos

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Revisa el archivo real que se publica, con el mismo código que lo lee en el celular. */
class CancioneroTest {
    private val cancionero = leerCancionero(File("../contenido/coritos.json").readText())
    private val coritos = cancionero.colecciones.first { it.id == "coritos" }.canciones

    @Test
    fun `los coritos van numerados en orden y sin saltos`() {
        assertEquals((1..coritos.size).toList(), coritos.map { it.numero })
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
