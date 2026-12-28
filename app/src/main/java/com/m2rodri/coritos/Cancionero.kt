package com.m2rodri.coritos

import org.json.JSONArray
import org.json.JSONObject

/**
 * Una canción. Cada elemento de [letra] es una línea; una línea vacía separa estrofas.
 * Lo que va antes de un tabulador es la marca del margen ("*", "Coro:", "1.").
 * El texto admite `<b>` e `<i>`.
 * [grupo] es la parte del álbum a la que pertenece, como el año; las canciones de un grupo van seguidas.
 * [libro] es el nombre del libro del que viene, solo donde hay canciones de varios; [numeroEnLibro], su número allí.
 */
data class Cancion(
    val id: String,
    val numero: Int?,
    val titulo: String,
    val letra: List<String>,
    val grupo: String? = null,
    val libro: String? = null,
    val numeroEnLibro: Int? = null,
) {
    val primeraLinea: String by lazy {
        // Las líneas sin tabulador son indicaciones, no letra: solo si no hay otra cosa.
        letra.sortedByDescending { it.contains('\t') }
            .map { textoPlano(it.substringAfter('\t')).trim() }
            .firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    /** El título con su número, si tiene. */
    val tituloCompleto: String get() = listOfNotNull(numero, titulo).joinToString(". ")

    /** El título de la parte de la lista en la que va: el libro, si hay varios, y el año. */
    val seccion: String? get() = listOfNotNull(libro, grupo?.let(::nombreGrupo)).joinToString(" · ").ifEmpty { null }

    /** De dónde viene, con el número que tiene allí si es otro. */
    val origen: String? get() = libro?.let { nombre ->
        listOfNotNull(nombre, numeroEnLibro?.takeIf { it != numero }?.let { "n.º $it" }).joinToString(", ")
    }

    val indice: IndiceCancion by lazy { IndiceCancion(this) }
}

/** El nombre de un [grupo] para mostrar: si es un año, lo dice. */
fun nombreGrupo(grupo: String) = if (grupo.length == 4 && grupo.all(Char::isDigit)) "Año $grupo" else grupo

/** Una lista de canciones, o una sección con álbumes si [albumes] no es `null`. */
data class Coleccion(
    val id: String,
    val nombre: String,
    val canciones: List<Cancion> = emptyList(),
    val detalle: String? = null,
    val albumes: List<Coleccion>? = null,
    /** El título del libro impreso, si la lista se llama de otra manera. */
    val libro: String? = null,
) {
    val total: Int get() = canciones.size + albumes.orEmpty().sumOf { it.total }

    /** Si se puede ir a una canción por su número. */
    val numerada: Boolean get() = canciones.isNotEmpty() && canciones.all { it.numero != null } &&
        canciones.distinctBy { it.numero }.size == canciones.size
}

/** Una tarjeta de "Acerca de la app". El texto admite `<b>` e `<i>`. */
data class Ficha(val titulo: String?, val texto: List<String>, val centrada: Boolean)

data class Cancionero(
    val version: Int,
    val acerca: List<String>,
    val colecciones: List<Coleccion>,
    /** La última versión publicada de la app, si se publicó alguna. */
    val app: VersionApp? = null,
    /** Lo que dice "Acerca de la app"; si falta, se muestra [acerca]. */
    val presentacion: List<Ficha> = emptyList(),
    /**
     * Los ids en el orden de la lista general. Las canciones que no están aquí van al final.
     * Sirve para que al agregar una canción en un libro no cambien los números que la gente ya conoce.
     */
    val orden: List<String> = emptyList(),
) {
    /** Cada libro con sus propias canciones y sus propios números. Ninguna canción está en dos. */
    val libros: List<Coleccion> = colecciones.flatMap { it.albumes ?: listOf(it.comoLibro()) }

    val canciones: List<Cancion> = libros.flatMap { it.canciones }

    /**
     * Las canciones de todos los libros, numeradas de corrido.
     * Conserva el id de la primera colección, que es el que tienen guardado los marcadores.
     */
    val general: Coleccion = colecciones.first().let { primera ->
        val todas = libros.flatMap { libro -> libro.canciones.map { it.copy(libro = libro.nombre, numeroEnLibro = it.numero) } }
        val lugar = orden.withIndex().associate { (i, id) -> id to i }
        val ordenadas = todas.sortedBy { lugar[it.id] ?: Int.MAX_VALUE }
        Coleccion(primera.id, primera.nombre, ordenadas.mapIndexed { i, cancion -> cancion.copy(numero = i + 1) })
    }

    /** Lo que se ve en el menú: todas las canciones juntas y, aparte, cada libro como un álbum. */
    val secciones: List<Coleccion> = run {
        val conAlbumes = colecciones.filter { it.albumes != null }
        val sueltos = colecciones.filter { it.albumes == null }.map { it.comoLibro() }
        listOf(general) + conAlbumes.mapIndexed { i, seccion ->
            if (i == 0) seccion.copy(albumes = sueltos + seccion.albumes.orEmpty()) else seccion
        }
    }

    /** Todas las listas que se pueden abrir. */
    val listas: List<Coleccion> = secciones.flatMap { listOf(it) + it.albumes.orEmpty() }

    /** Deja listo el buscador. Conviene hacerlo antes de que se escriba la primera letra, y fuera de la pantalla. */
    fun prepararBusqueda() {
        canciones.forEach { it.indice }
        general.canciones.forEach { it.indice }
    }

    /** Los libros con canciones que no estaban en [anterior], solo con esas canciones. */
    fun nuevasDesde(anterior: Cancionero): List<Coleccion> {
        val conocidas = anterior.canciones.mapTo(HashSet()) { it.id }
        return libros
            .map { lista -> lista.copy(canciones = lista.canciones.filter { it.id !in conocidas }) }
            .filter { it.canciones.isNotEmpty() }
    }
}

private fun Coleccion.comoLibro() = copy(id = "libro-$id", nombre = libro ?: nombre)

private const val FORMATO = 1

/** Lee el archivo de canciones. Lanza una excepción si está dañado o es de un formato que esta app no conoce. */
fun leerCancionero(json: String): Cancionero {
    val raiz = JSONObject(json)
    require(raiz.getInt("formato") == FORMATO) { "Formato desconocido" }
    val colecciones = raiz.getJSONArray("colecciones").objetos().map(::leerColeccion)
    val cancionero = Cancionero(
        version = raiz.getInt("version"),
        acerca = raiz.getJSONArray("acerca").textos(),
        colecciones = colecciones.also { require(it.isNotEmpty()) { "No hay canciones" } },
        // Un error aquí no puede dejar a nadie sin coritos.
        app = raiz.optJSONObject("app")?.let { runCatching { leerVersionApp(it) }.getOrNull() },
        presentacion = runCatching { raiz.optJSONArray("presentacion")?.objetos()?.map(::leerFicha) }.getOrNull().orEmpty(),
        orden = raiz.optJSONArray("orden")?.textos().orEmpty(),
    )
    require(cancionero.canciones.isNotEmpty()) { "No hay canciones" }
    val ids = cancionero.canciones.map { it.id } + cancionero.listas.map { "lista " + it.id }
    require(ids.size == ids.toSet().size) { "Hay ids repetidos" }
    return cancionero
}

private fun leerFicha(f: JSONObject) = Ficha(
    titulo = if (f.has("titulo")) f.getString("titulo") else null,
    texto = f.getJSONArray("texto").textos(),
    centrada = f.optBoolean("centrada"),
)

private fun leerVersionApp(a: JSONObject) = VersionApp(
    codigo = a.getInt("codigo"),
    nombre = a.getString("nombre"),
    url = a.getString("url"),
    sha256 = a.getString("sha256"),
)

private fun leerColeccion(c: JSONObject): Coleccion = Coleccion(
    id = c.getString("id"),
    nombre = c.getString("nombre"),
    canciones = c.optJSONArray("canciones")?.objetos().orEmpty().map(::leerCancion),
    detalle = if (c.has("detalle")) c.getString("detalle") else null,
    albumes = c.optJSONArray("albumes")?.objetos()?.map(::leerColeccion),
    libro = if (c.has("libro")) c.getString("libro") else null,
)

private fun leerCancion(c: JSONObject): Cancion {
    val letra = c.getJSONArray("letra").textos()
    require(letra.any { it.isNotBlank() }) { "Canción sin letra" }
    return Cancion(
        id = c.getString("id"),
        numero = if (c.has("numero")) c.getInt("numero") else null,
        titulo = c.getString("titulo"),
        letra = letra,
        grupo = if (c.has("grupo")) c.getString("grupo") else null,
    )
}

private fun JSONArray.objetos() = List(length()) { getJSONObject(it) }

private fun JSONArray.textos() = List(length()) { getString(it) }

/** Parte de una línea con un mismo estilo. */
data class Tramo(val texto: String, val negrita: Boolean, val cursiva: Boolean)

private val ETIQUETA = Regex("</?[bi]>")

fun tramos(linea: String): List<Tramo> {
    val resultado = mutableListOf<Tramo>()
    var negrita = false
    var cursiva = false
    var desde = 0
    fun agregar(hasta: Int) {
        if (hasta > desde) {
            val texto = linea.substring(desde, hasta).replace("&lt;", "<").replace("&amp;", "&")
            resultado += Tramo(texto, negrita, cursiva)
        }
    }
    for (etiqueta in ETIQUETA.findAll(linea)) {
        agregar(etiqueta.range.first)
        when (etiqueta.value) {
            "<b>" -> negrita = true
            "</b>" -> negrita = false
            "<i>" -> cursiva = true
            "</i>" -> cursiva = false
        }
        desde = etiqueta.range.last + 1
    }
    agregar(linea.length)
    return resultado
}

fun textoPlano(linea: String): String = tramos(linea).joinToString("") { it.texto }
