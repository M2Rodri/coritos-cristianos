package com.m2rodri.coritos

import org.json.JSONArray
import org.json.JSONObject

/**
 * Una canción. Cada elemento de [letra] es una línea; una línea vacía separa estrofas.
 * Lo que va antes de un tabulador es la marca del margen ("*", "Coro:", "1.").
 * El texto admite `<b>` e `<i>`.
 * [grupo] es la parte del álbum a la que pertenece, como el año; las canciones de un grupo van seguidas.
 * [libro] es el nombre del libro del que viene, solo donde hay canciones de varios; [numeroEnLibro], su número allí.
 * [seccion] es el título de la parte de la lista en la que va, si tiene. [decirLibro], si la lista muestra debajo el libro.
 */
data class Cancion(
    val id: String,
    val numero: Int?,
    val titulo: String,
    val letra: List<String>,
    val grupo: String? = null,
    val libro: String? = null,
    val numeroEnLibro: Int? = null,
    val seccion: String? = grupo?.let(::nombreGrupo),
    val decirLibro: Boolean = false,
) {
    val primeraLinea: String by lazy {
        // Las líneas sin tabulador son indicaciones, no letra: solo si no hay otra cosa.
        letra.sortedByDescending { it.contains('\t') }
            .map { textoPlano(it.substringAfter('\t')).trim() }
            .firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    /** Con qué música se canta, si lo dice arriba de la letra: "Tono: Mensajes 834". */
    val tono: String? by lazy {
        letra.filter { '\t' !in it }.map { textoPlano(it).trim() }.firstOrNull { it.startsWith("Tono:") }
    }

    /** El título con su número, si tiene. */
    val tituloCompleto: String get() = listOfNotNull(numero, titulo).joinToString(". ")

    /** De dónde viene, con el número que tiene allí. */
    val origen: String? get() = libro?.let { nombre ->
        listOfNotNull(nombre, numeroEnLibro?.let { "n.º $it" }).joinToString(", ")
    }

    /** Con qué letra empieza el título, sin contar números ni signos: "1ª Corintios" va en la C. */
    val inicial: String? get() = paraBuscar(titulo.replace(ORDINAL_INICIAL, "")).firstOrNull(Char::isLetter)?.uppercase()

    val indice: IndiceCancion by lazy { IndiceCancion(this) }
}

private val ORDINAL_INICIAL = Regex("^\\d(ª|°|ra|da)\\s")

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
    /** Cómo se llama cada una de sus canciones. */
    val cada: String = "corito",
) {
    /** El nombre completo. En el menú va [nombre], que es corto. */
    val titulo: String get() = libro ?: nombre

    /** "1 corito", "71 himnos". */
    val cuantas: String get() = if (total == 1) "1 $cada" else "$total ${cada}s"

    val total: Int get() = canciones.size + albumes.orEmpty().sumOf { it.total }

    /** Si se puede ir a una canción por su número. */
    val numerada: Boolean get() = canciones.isNotEmpty() && canciones.all { it.numero != null } &&
        canciones.distinctBy { it.numero }.size == canciones.size
}

/** Una tarjeta de "Acerca de la app". El texto admite `<b>` e `<i>`. */
data class Ficha(val titulo: String?, val texto: List<String>, val centrada: Boolean)

/** Qué títulos separan la lista general. */
enum class Titulos { NINGUNO, LIBRO, LETRA }

/**
 * Cómo se ve la lista general. Viene en el archivo de coritos, para poder cambiarla sin instalar otra versión de la app.
 * [orden] son los ids; las canciones que falten van al final. Con [libro], debajo de cada una dice de qué libro viene.
 * Con [numerosDelLibro], cada una lleva el número de su libro en vez de 1, 2, 3.
 */
data class FormaDeLista(
    val orden: List<String> = emptyList(),
    val titulos: Titulos = Titulos.LIBRO,
    val libro: Boolean = false,
    val numerosDelLibro: Boolean = false,
)

data class Cancionero(
    val version: Int,
    val acerca: List<String>,
    val colecciones: List<Coleccion>,
    /** La última versión publicada de la app, si se publicó alguna. */
    val app: VersionApp? = null,
    /** Lo que dice "Acerca de la app"; si falta, se muestra [acerca]. */
    val presentacion: List<Ficha> = emptyList(),
    val lista: FormaDeLista = FormaDeLista(),
) {
    /** Los libros con su propio lugar en el menú, como el himnario quechua. Sus canciones no van en la lista general. */
    private val aparte: List<Coleccion> = colecciones.drop(1).filter { it.albumes == null }

    /** Cada libro con sus propias canciones y sus propios números. Ninguna canción está en dos. */
    val libros: List<Coleccion> = colecciones.flatMap {
        it.albumes ?: listOf(if (it in aparte) it.copy(nombre = it.titulo) else it.comoLibro())
    }

    val canciones: List<Cancion> = libros.flatMap { it.canciones }

    /**
     * Las canciones de todos los libros, menos los que van [aparte], como dice [lista].
     * Conserva el id de la primera colección, que es el que tienen guardado los marcadores.
     */
    val general: Coleccion = colecciones.first().let { primera ->
        val ids = aparte.map { it.id }
        val juntas = libros.filter { it.id !in ids }.flatMap { libro ->
            libro.canciones.map {
                val seccion = when (lista.titulos) {
                    Titulos.NINGUNO -> null
                    Titulos.LIBRO -> listOfNotNull(libro.nombre, it.seccion).joinToString(" · ")
                    Titulos.LETRA -> it.inicial
                }
                it.copy(libro = libro.nombre, numeroEnLibro = it.numero, seccion = seccion, decirLibro = lista.libro)
            }
        }
        val lugar = lista.orden.withIndex().associate { (i, id) -> id to i }
        val ordenadas = juntas.sortedBy { lugar[it.id] ?: Int.MAX_VALUE }
        val numeradas = if (lista.numerosDelLibro) ordenadas else ordenadas.mapIndexed { i, cancion -> cancion.copy(numero = i + 1) }
        Coleccion(primera.id, primera.nombre, numeradas)
    }

    /** Todas las canciones: las de la lista general y las de los libros que van [aparte], que dicen de cuál son. */
    val todas: List<Cancion> = general.canciones + aparte.flatMap { libro ->
        libro.canciones.map { it.copy(libro = libro.titulo, numeroEnLibro = it.numero, decirLibro = true) }
    }

    /** Lo que se ve en el menú: la lista general, los álbumes, con el primer libro entre ellos, y los que van [aparte]. */
    val secciones: List<Coleccion> = run {
        val primero = colecciones.first().takeIf { it.albumes == null }?.comoLibro()
        val conAlbumes = colecciones.firstOrNull { it.albumes != null }
        listOf(general) + colecciones.filter { it.albumes != null || it in aparte }.map {
            if (it === conAlbumes) it.copy(albumes = listOfNotNull(primero) + it.albumes.orEmpty()) else it
        }
    }

    /** Todas las listas que se pueden abrir. */
    val listas: List<Coleccion> = secciones.flatMap { listOf(it) + it.albumes.orEmpty() }

    /** La lista en la que está la canción [id]: la general o la de su libro, si va [aparte]. */
    fun listaDe(id: String): Coleccion = aparte.firstOrNull { libro -> libro.canciones.any { it.id == id } } ?: general

    /** Deja listo el buscador. Conviene hacerlo antes de que se escriba la primera letra, y fuera de la pantalla. */
    fun prepararBusqueda() {
        canciones.forEach { it.indice }
        todas.forEach { it.indice }
    }

    /** Los libros con canciones que no estaban en [anterior], solo con esas canciones. */
    fun nuevasDesde(anterior: Cancionero): List<Coleccion> {
        val conocidas = anterior.canciones.mapTo(HashSet()) { it.id }
        return libros
            .map { lista -> lista.copy(canciones = lista.canciones.filter { it.id !in conocidas }) }
            .filter { it.canciones.isNotEmpty() }
    }
}

private fun Coleccion.comoLibro() = copy(id = "libro-$id", nombre = titulo)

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
        lista = runCatching { raiz.optJSONObject("lista")?.let(::leerForma) }.getOrNull() ?: FormaDeLista(),
    )
    require(cancionero.canciones.isNotEmpty()) { "No hay canciones" }
    val ids = cancionero.canciones.map { it.id } + cancionero.listas.map { "lista " + it.id }
    require(ids.size == ids.toSet().size) { "Hay ids repetidos" }
    return cancionero
}

private fun leerForma(l: JSONObject) = FormaDeLista(
    orden = l.optJSONArray("orden")?.textos().orEmpty(),
    titulos = Titulos.entries.find { it.name.equals(l.optString("titulos"), ignoreCase = true) } ?: Titulos.LIBRO,
    libro = l.optBoolean("libro"),
    numerosDelLibro = l.optString("numeros") == "libro",
)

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
    cada = c.optString("cada", "corito"),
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
