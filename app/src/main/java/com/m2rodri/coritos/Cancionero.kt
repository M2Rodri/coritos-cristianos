package com.m2rodri.coritos

import java.text.Normalizer
import org.json.JSONArray
import org.json.JSONObject

/**
 * Una canción. Cada elemento de [letra] es una línea; una línea vacía separa estrofas.
 * Lo que va antes de un tabulador es la marca del margen ("*", "Coro:", "1.").
 * El texto admite `<b>` e `<i>`.
 * [grupo] es la parte del álbum a la que pertenece, como el año; las canciones de un grupo van seguidas.
 */
data class Cancion(
    val id: String,
    val numero: Int?,
    val titulo: String,
    val letra: List<String>,
    val grupo: String? = null,
) {
    val primeraLinea: String by lazy {
        letra.firstOrNull { it.contains('\t') }?.let { textoPlano(it.substringAfter('\t')) }.orEmpty()
    }

    private val textoBusqueda: String by lazy {
        paraBuscar(titulo + " " + letra.joinToString(" ") { textoPlano(it) })
    }

    /** [consulta] puede ser un número de canción o palabras del título o de la letra. */
    fun coincide(consulta: String): Boolean {
        val soloNumero = consulta.trim()
        if (numero != null && soloNumero.isNotEmpty() && soloNumero.all(Char::isDigit)) {
            return numero.toString().startsWith(soloNumero)
        }
        return textoBusqueda.contains(paraBuscar(consulta))
    }
}

/** Una lista de canciones, o una sección con álbumes si [albumes] no es `null`. */
data class Coleccion(
    val id: String,
    val nombre: String,
    val canciones: List<Cancion> = emptyList(),
    val detalle: String? = null,
    val albumes: List<Coleccion>? = null,
) {
    val total: Int get() = canciones.size + albumes.orEmpty().sumOf { it.total }

    /** Si se puede ir a una canción por su número. */
    val numerada: Boolean get() = canciones.isNotEmpty() && canciones.all { it.numero != null } &&
        canciones.distinctBy { it.numero }.size == canciones.size
}

data class Cancionero(
    val version: Int,
    val acerca: List<String>,
    val colecciones: List<Coleccion>,
    /** La última versión publicada de la app, si se publicó alguna. */
    val app: VersionApp? = null,
) {
    /** Todas las listas, también las que están dentro de una sección con álbumes. */
    val listas: List<Coleccion> = colecciones.flatMap { listOf(it) + it.albumes.orEmpty() }

    val canciones: List<Cancion> = listas.flatMap { it.canciones }

    /** Todas las canciones juntas, agrupadas por la lista de la que vienen. */
    val todas = Coleccion("todas", "Buscar", listas.flatMap { l -> l.canciones.map { it.copy(grupo = l.nombre) } })

    /** La lista en la que está una canción. */
    fun listaDe(cancion: Cancion): Coleccion = listas.first { lista -> lista.canciones.any { it.id == cancion.id } }

    /** Las listas con canciones que no estaban en [anterior], solo con esas canciones. */
    fun nuevasDesde(anterior: Cancionero): List<Coleccion> {
        val conocidas = anterior.canciones.mapTo(HashSet()) { it.id }
        return listas
            .map { lista -> lista.copy(canciones = lista.canciones.filter { it.id !in conocidas }) }
            .filter { it.canciones.isNotEmpty() }
    }
}

private const val FORMATO = 1

/** Lee el archivo de canciones. Lanza una excepción si está dañado o es de un formato que esta app no conoce. */
fun leerCancionero(json: String): Cancionero {
    val raiz = JSONObject(json)
    require(raiz.getInt("formato") == FORMATO) { "Formato desconocido" }
    val colecciones = raiz.getJSONArray("colecciones").objetos().map(::leerColeccion)
    val cancionero = Cancionero(
        version = raiz.getInt("version"),
        acerca = raiz.getJSONArray("acerca").textos(),
        colecciones = colecciones,
        // Un error aquí no puede dejar a nadie sin coritos.
        app = raiz.optJSONObject("app")?.let { runCatching { leerVersionApp(it) }.getOrNull() },
    )
    require(cancionero.canciones.isNotEmpty()) { "No hay canciones" }
    val ids = cancionero.canciones.map { it.id } + cancionero.listas.map { "lista " + it.id }
    require(ids.size == ids.toSet().size) { "Hay ids repetidos" }
    return cancionero
}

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

private val APOSTROFOS_Y_ORDINALES = Regex("['’‘´`ʼªº°]")
private val TILDES = Regex("\\p{Mn}+")
private val SEPARADORES = Regex("[^\\p{L}\\p{Nd}]+")

/** Quita mayúsculas, tildes, apóstrofos y signos, para que se encuentre aunque se escriba distinto. */
fun paraBuscar(texto: String): String =
    Normalizer.normalize(texto.replace(APOSTROFOS_Y_ORDINALES, ""), Normalizer.Form.NFD)
        .replace(TILDES, "")
        .lowercase()
        .replace(SEPARADORES, " ")
        .trim()
