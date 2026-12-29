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
        val quechua = cancionero.colecciones.first { it.aparte }.albumes!!.flatMap { it.canciones }.map { it.id }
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
        // El himnario quechua va al final: en las compilaciones anteriores a la 10, que lo mezclan, los demás tienen así los mismos números.
        val quechua = cancionero.colecciones.first { it.aparte }.albumes!!.flatMap { it.canciones }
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
        val seccion = cancionero.secciones.last()
        assertEquals("Himnario quechua", seccion.titulo)
        val (himnos, coritos) = seccion.albumes!!
        assertEquals(listOf("Himnos", "Coritos"), listOf(himnos.clase, coritos.clase))
        assertEquals(listOf("188 himnos", "71 coritos"), listOf(himnos.cuantas, coritos.cuantas))
        assertTrue(himnos.numerada && coritos.numerada)
        assertEquals("Tono: Mensajes 834", coritos.canciones[5].tono)
        // El tono va arriba, el autor abajo y la letra queda sola.
        assertEquals("Tono: Mensajes 480" to "A. H. S.", himnos.canciones[50].let { it.tono to it.autor })
        assertEquals("H. y C. 477" to null, himnos.canciones[129].let { it.tono to it.autor })
        assertEquals(null to "M. A. H.", himnos.canciones[44].let { it.tono to it.autor })
        assertEquals(2, coritos.canciones.first { it.id == "quechua-70" }.tonos.size)
        assertTrue((himnos.canciones + coritos.canciones).all { it.comoHimnario && it.tipoDeLibro && it.audio == null && it.soloLetra.none { linea -> "<i>" in linea } })
        assertTrue(cancionero.general.canciones.none { it.comoHimnario || it.tipoDeLibro })
        // El coro de los himnos va en negrita.
        assertEquals("Coro:\t<b>Walejmin chay p’unchay,</b>", himnos.canciones[50].letra.first { "Coro:" in it })
        assertEquals(102, himnos.canciones.count { himno -> himno.letra.any { "<b>" in it } })

        val id = himnos.canciones[2].id
        assertEquals(himnos, cancionero.listaDe(id))
        assertEquals(cancionero.general, cancionero.listaDe("sc-035"))
        assertEquals("Himnos en quechua, n.º 3", cancionero.todas.first { it.id == id }.origen)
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
    fun `el diseno, los iconos y los audios se cambian desde el archivo`() {
        val leido = leerCancionero(
            """{"formato":1,"version":1,"acerca":[],"lista":{"completa":true},"colecciones":[
                {"id":"c","nombre":"C","diseno":"himnario","icono":{"dibujo":"M1,1h9","lleno":"M1,1h9v9z"},
                 "canciones":[{"id":"a","titulo":"a","audio":"https://x/a.mp3","letra":["x"]}]},
                {"id":"r","nombre":"R","icono":{"dibujo":"M1,1h9"},"albumes":[{"id":"s","nombre":"S","canciones":[{"id":"b","titulo":"b","letra":["x"]}]}]},
                {"id":"q","nombre":"Q","aparte":true,"albumes":[
                 {"id":"h","nombre":"H","canciones":[{"id":"d","titulo":"d","letra":["x"]}]},
                 {"id":"k","nombre":"K","diseno":"hoja","tipoDeLetra":"normal","canciones":[{"id":"e","titulo":"e","letra":["x"]}]}]}]}""",
        )
        assertTrue(leido.lista.completa && !cancionero.lista.completa)
        assertEquals(listOf("a", "d"), leido.todas.filter { it.comoHimnario }.map { it.id })
        assertEquals(listOf("d"), leido.todas.filter { it.tipoDeLibro }.map { it.id })
        assertEquals("https://x/a.mp3", leido.general.canciones.first().audio)
        // Un icono incompleto no deja a nadie sin coritos.
        assertEquals(listOf(Icono("M1,1h9", "M1,1h9v9z"), null, null), leido.secciones.map { it.icono })
    }

    @Test
    fun `la bienvenida viene en el archivo, y una incompleta no molesta`() {
        assertEquals("Entrar", cancionero.bienvenida?.boton)
        val sinTitulo = """{"formato":1,"version":1,"acerca":[],"bienvenida":{"id":"1"},
            "colecciones":[{"id":"c","nombre":"C","canciones":[{"id":"a","titulo":"a","letra":["x"]}]}]}"""
        assertEquals(null, leerCancionero(sinTitulo).bienvenida)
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
