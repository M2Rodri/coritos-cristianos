package com.m2rodri.coritos

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Busca en las canciones que se publican de verdad. */
class BusquedaTest {
    private val cancionero = leerCancionero(File("../contenido/coritos.json").readText())
    private val coritos = cancionero.colecciones.first { it.id == "coritos" }.canciones

    private fun buscar(texto: String) = Consulta(texto).buscarEn(coritos)

    private fun titulos(texto: String) = buscar(texto).canciones.map { it.titulo }

    @Test
    fun `por numero, primero el exacto`() {
        for (texto in listOf("35", "035", "#35", "n° 35", "corito 35")) {
            assertEquals(texto, 35, buscar(texto).canciones.first().numero)
        }
        assertEquals(listOf(23, 230, 231), buscar("23").canciones.take(3).map { it.numero })
        assertTrue("Salmos 23:1 a 6 (#1)" in titulos("23"))
        assertTrue(buscar("999").canciones.isEmpty())
    }

    @Test
    fun `por anio`() {
        val album = cancionero.listas.first { it.id == "sucre-2026" }.canciones
        for (texto in listOf("2013", "año 2013")) {
            assertEquals(texto, album.filter { it.grupo == "2013" }, Consulta(texto).buscarEn(album).canciones)
        }
    }

    @Test
    fun `en otros libros, solo si en el album no hay nada`() {
        val (libro, sucre) = cancionero.libros
        val otras = cancionero.general.canciones.filter { it.libro != libro.nombre }
        val enOtro = Consulta("salvawanna").buscarEn(libro.canciones, otras)
        assertTrue(enOtro.deOtros)
        assertEquals("Cantando y alabando al Señor, n.º 21", enOtro.canciones.first().origen)
        val enEste = Consulta("salmo 23").buscarEn(libro.canciones, otras)
        assertFalse(enEste.deOtros)
        assertTrue(libro.canciones.containsAll(enEste.canciones))
        assertFalse(Consulta("salvawanna").buscarEn(sucre.canciones, libro.canciones).deOtros)
    }

    @Test
    fun `por el numero de cualquier libro, primero el general`() {
        val (general, enLibro, enOtro) = Consulta("7").buscarEn(cancionero.general.canciones).canciones
        assertEquals(7, general.numero)
        assertEquals(listOf(7, 7), listOf(enLibro.numeroEnLibro, enOtro.numeroEnLibro))
    }

    @Test
    fun `por letra, solo lo que empieza asi`() {
        assertEquals(listOf("Génesis 1:1", "Gálatas 2:20"), titulos("g").take(2))
        assertTrue(titulos("sal").first().startsWith("Salmos 1:"))
    }

    @Test
    fun `sin importar tildes, mayusculas ni apostrofos`() {
        assertEquals("1ª Timoteo 1:15 (#2)", titulos("JAP'INANKUPAJ").first())
        assertEquals("Éxodo 3:2 a 5", titulos("exodo").first())
        assertEquals("1ª Corintios 13:1 a 8", titulos("1ra corintios 13").first())
        assertEquals("Salmos 23:1 a 6 (#1)", titulos("salmo23").first())
        assertEquals("San Juan 3:16 (#1)", titulos("juan 3:16").first())
    }

    @Test
    fun `palabras de la letra en cualquier orden`() {
        assertTrue("Salmos 23:1 a 6 (#1)" in titulos("nada pastor jehova"))
        assertEquals("Éxodo 3:2 a 5", titulos("zarza ardia").first())
    }

    @Test
    fun `mal escrito muestra parecidos, solo si no hay nada mejor`() {
        val hallazgo = buscar("jeoba es mi pastor")
        assertTrue(hallazgo.parecidas)
        assertEquals("Salmos 23:1 a 6 (#1)", hallazgo.canciones.first().titulo)
        assertFalse(buscar("jehova").parecidas)
        assertTrue(buscar("xyzw").canciones.isEmpty())
    }

    @Test
    fun `sin nada escrito estan todas, en orden`() {
        assertEquals(coritos, buscar("  ").canciones)
    }

    @Test
    fun `muestra la linea donde esta lo buscado`() {
        val consulta = Consulta("oro afinado")
        assertTrue(consulta.lineaDe(consulta.buscarEn(coritos).canciones.first()).contains("oro afinado"))
        assertTrue(consulta.incluye("Afinado"))
    }

    @Test
    fun `todas las canciones tienen una linea para mostrar`() {
        for (cancion in cancionero.canciones) assertTrue(cancion.id, cancion.primeraLinea.isNotEmpty())
    }
}
