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
    fun `la lista general tiene todo una vez, menos el himnario quechua, y cada libro lo suyo`() {
        val general = cancionero.general
        val quechua = cancionero.libros.first { it.id == "quechua" }.canciones.map { it.id }
        assertEquals("coritos", general.id)
        assertEquals((1..general.total).toList(), general.canciones.map { it.numero })
        assertEquals(cancionero.canciones.map { it.id }.toSet() - quechua.toSet(), general.canciones.map { it.id }.toSet())
        assertEquals(cancionero.canciones.size, general.total + quechua.size)
        assertEquals(cancionero.canciones.map { it.id }.toSet(), cancionero.todas.map { it.id }.toSet())
        assertEquals(general.total, cancionero.secciones[1].total)
        assertEquals("Salmos y Cánticos de la Biblia", cancionero.libros.first().nombre)
    }

    @Test
    fun `la lista publicada va de la A a la Z y dice de que libro es cada uno`() {
        val general = cancionero.general.canciones
        // El himnario quechua va al final: en la 1.0, que lo mezcla, los demás tienen así los mismos números.
        val quechua = cancionero.libros.first { it.id == "quechua" }.canciones
        assertEquals("Falta: python3 scripts/ordenar.py", (general + quechua).map { it.id }, cancionero.lista.orden)
        val iniciales = general.map { it.inicial!! }
        assertEquals("Falta: python3 scripts/ordenar.py", iniciales.sorted(), iniciales)
        assertTrue(general.all { it.seccion == null && it.decirLibro })
        assertEquals("Salmos y Cánticos de la Biblia, n.º 35", general.first { it.id == "sc-035" }.origen)
        assertEquals("Año 2011", cancionero.libros[1].canciones.first().seccion)
    }

    @Test
    fun `el himnario quechua tiene su propio lugar en el menu`() {
        assertEquals(listOf("Coritos", "Recopilación", "Quechua"), cancionero.secciones.map { it.nombre })
        val himnario = cancionero.secciones.last()
        assertEquals("Himnario quechua", himnario.titulo)
        assertEquals("71 himnos", himnario.cuantas)
        assertTrue(himnario.numerada)
        assertEquals("Tono: Mensajes 834", himnario.canciones[5].tono)
        assertTrue(cancionero.secciones[1].albumes!!.none { it.id == "quechua" })

        val id = himnario.canciones[2].id
        assertEquals(himnario, cancionero.listaDe(id))
        assertEquals(cancionero.general, cancionero.listaDe("sc-035"))
        assertEquals("Himnario quechua, n.º 3", cancionero.todas.first { it.id == id }.origen)
        // Cuando lleguen himnos nuevos, el aviso dice de dónde son.
        val sinUno = cancionero.copy(colecciones = cancionero.colecciones.map { c -> c.copy(canciones = c.canciones.filter { it.id != id }) })
        assertEquals(listOf("Himnario quechua"), cancionero.nuevasDesde(sinUno).map { it.nombre })
    }

    @Test
    fun `el orden, los titulos y los numeros de la lista se cambian desde el archivo`() {
        fun leer(lista: String) = leerCancionero(
            """{"formato":1,"version":1,"acerca":[],$lista"colecciones":[
                {"id":"c","nombre":"C","canciones":[{"id":"a","numero":1,"titulo":"1ª Zeta","letra":["x"]},{"id":"b","numero":2,"titulo":"¡Época!","letra":["x"]}]},
                {"id":"r","nombre":"R","albumes":[{"id":"s","nombre":"S","canciones":[{"id":"d","numero":1,"titulo":"d","grupo":"2011","letra":["x"]}]}]}]}""",
        ).general
        fun Coleccion.ver() = canciones.map { "${it.numero} ${it.id} ${it.seccion}" }
        val comoAntes = listOf("1 a C", "2 b C", "3 d S · Año 2011")
        assertEquals(comoAntes, leer("").ver())
        assertEquals(comoAntes, leer(""""lista":{"titulos":"algo que no existe","orden":[]},""").ver())
        assertEquals(listOf("1 d D", "2 b E", "3 a Z"), leer(""""lista":{"titulos":"letra","orden":["d","b"]},""").ver())
        val delLibro = leer(""""lista":{"titulos":"ninguno","numeros":"libro","orden":["d","a","b"]},""")
        assertEquals(listOf("1 d null", "1 a null", "2 b null"), delLibro.ver())
        assertFalse(delLibro.numerada)
    }

    @Test
    fun `Acerca de la app dice de quien es`() {
        assertEquals(listOf("Los coritos", null, "Esta aplicación"), cancionero.presentacion.map { it.titulo })
    }

    @Test
    fun `en un album, los numeros suben y cada grupo va seguido`() {
        for (album in cancionero.libros) {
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
