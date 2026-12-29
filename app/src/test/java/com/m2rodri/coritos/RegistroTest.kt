package com.m2rodri.coritos

import java.io.File
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RegistroTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    @Test
    fun `un error de varias lineas es una sola anotacion`() {
        val registro = Registro(carpeta.root)
        assertEquals(emptyList<String>(), registro.entradas())
        registro.anotar("Empieza")
        registro.anotar("Error\nen la línea 1\n\ten la línea 2\n", Date(0))
        registro.anotar("Sigue")
        val entradas = Registro(carpeta.root).entradas()
        assertEquals(3, entradas.size)
        assertTrue(entradas[0].endsWith("  Empieza"))
        assertTrue(entradas[1].endsWith("  Error\n    en la línea 1\n    \ten la línea 2"))
    }

    @Test
    fun `no crece sin fin y conserva lo mas nuevo`() {
        val registro = Registro(carpeta.root, maximo = 2_000)
        repeat(500) { registro.anotar("Anotación $it\ncon detalle") }
        assertTrue(File(carpeta.root, "registro.txt").length() <= 2_000)
        val entradas = registro.entradas()
        assertTrue(entradas.size > 5)
        assertTrue(entradas.last().contains("Anotación 499"))
        assertTrue(entradas.all { it.endsWith("con detalle") && it.startsWith("2") })
    }

    @Test
    fun `recuerda que hubo un cierre hasta que se avisa`() {
        assertFalse(Registro(carpeta.root).cierrePendiente)
        Registro(carpeta.root).cierrePendiente = true
        assertTrue(Registro(carpeta.root).cierrePendiente)
        Registro(carpeta.root).cierrePendiente = false
        assertFalse(Registro(carpeta.root).cierrePendiente)
    }

    @Test
    fun `si no se puede escribir no rompe la app`() {
        val ocupado = File(carpeta.root, "archivo").apply { writeText("") }
        Registro(File(ocupado, "adentro")).anotar("x")
    }
}
