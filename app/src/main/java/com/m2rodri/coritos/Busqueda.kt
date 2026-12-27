package com.m2rodri.coritos

import java.text.Normalizer

/** El texto de una canción, preparado una sola vez para que buscar sea inmediato. */
class IndiceCancion(cancion: Cancion) {
    val numero = cancion.numero?.toString()
    val numeroEnLibro = cancion.numeroEnLibro?.toString()
    val grupo = cancion.grupo?.let(::paraBuscar)

    // Empiezan con un espacio para buscar " palabra" y encontrar solo comienzos de palabra.
    val titulo = " " + paraBuscar(cancion.titulo)
    val comienzo = " " + paraBuscar(cancion.primeraLinea)
    val todo = titulo + " " + paraBuscar(cancion.letra.joinToString(" ", transform = ::textoPlano))
    val pegado = todo.replace(" ", "")

    /** Cómo suena cada palabra, para encontrarla aunque esté mal escrita. */
    val sonidos: List<String> by lazy { todo.trim().split(' ').distinct().map(::sonido).distinct() }
}

/**
 * [parecidas] es `true` si nada coincide de verdad y solo se encontraron canciones con palabras similares;
 * [deOtros], si en la lista no había nada y son de otros libros.
 */
data class Hallazgo(val canciones: List<Cancion>, val parecidas: Boolean = false, val deOtros: Boolean = false)

/** Lo que la persona escribió, ya entendido: un número de canción o palabras en cualquier orden. */
class Consulta(texto: String) {
    private val frase = paraBuscar(texto)
        // "salmo23" es "salmo 23", "1ra corintios" es "1 corintios" y "n° 35" es "35".
        .replace(ORDINAL, "$1")
        .replace(LETRA_Y_NUMERO, " ")
        .replace(ANTES_DEL_NUMERO, "")
    val terminos = frase.split(' ').filter { it.isNotEmpty() }
    private val numero = frase.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.let { it.trimStart('0').ifEmpty { "0" } }

    /** Las canciones encontradas, primero las que mejor coinciden. En [otras] busca solo si en [canciones] no hay. */
    fun buscarEn(canciones: List<Cancion>, otras: List<Cancion> = emptyList()): Hallazgo {
        if (terminos.isEmpty()) return Hallazgo(canciones)
        val sonidos = terminos.map(::sonido)
        for (parecidas in listOf(false, true)) {
            if (parecidas && numero != null) break
            for ((donde, deOtros) in listOf(canciones to false, otras to true)) {
                val halladas = ordenar(donde) { if (parecidas) parecido(it.indice, sonidos) else puntaje(it.indice) }
                if (halladas.isNotEmpty()) return Hallazgo(halladas, parecidas, deOtros)
            }
        }
        return Hallazgo(emptyList())
    }

    private fun ordenar(canciones: List<Cancion>, puntaje: (Cancion) -> Int?) =
        canciones.mapNotNull { cancion -> puntaje(cancion)?.let { cancion to it } }.sortedBy { it.second }.map { it.first }

    /** Menos es mejor; `null` si no coincide. */
    private fun puntaje(i: IndiceCancion): Int? = if (numero != null) puntajeNumero(i, numero) else puntajePalabras(i)

    private fun puntajeNumero(i: IndiceCancion, numero: String): Int? = when {
        i.numero == numero -> 0
        i.numeroEnLibro == numero -> 1
        i.numero?.startsWith(numero) == true -> 2
        i.grupo == numero -> 3
        i.titulo.tienePalabra(numero) -> 4
        i.todo.tienePalabra(numero) -> 5
        else -> null
    }

    private fun puntajePalabras(i: IndiceCancion): Int? {
        val inicio = " $frase"
        val puntaje = when {
            i.titulo.startsWith(inicio) -> 0
            i.comienzo.startsWith(inicio) -> 1
            inicio in i.titulo -> 2
            terminos.all { " $it" in i.titulo } -> 3
            // Con una sola letra, casi todas las canciones tienen alguna palabra que empieza así.
            frase.length == 1 -> return null
            inicio in i.todo -> 4
            terminos.all { " $it" in i.todo || it == i.numero } -> 5
            // En medio de una palabra, o con los espacios puestos de otra manera.
            frase.length >= 3 && frase.replace(" ", "") in i.pegado -> 6
            else -> return null
        }
        // Entre dos que coinciden igual, va antes la que tiene las palabras completas: "salmos 2" antes que "salmos 23".
        return puntaje * 2 + if (terminos.all { i.todo.tienePalabra(it) }) 0 else 1
    }

    private fun parecido(i: IndiceCancion, sonidos: List<String>): Int? {
        var total = 0
        for (buscado in sonidos) {
            val permitidas = when {
                buscado.length < 4 || buscado.first().isDigit() -> 0
                buscado.length < 8 -> 1
                else -> 2
            }
            total += i.sonidos.minOf { diferencias(buscado, it, permitidas) }.takeIf { it <= permitidas } ?: return null
        }
        return total
    }

    /** Si [palabra], tal como está en la canción, es una de las buscadas. */
    fun incluye(palabra: String): Boolean = paraBuscar(palabra).let { p -> terminos.any { p.startsWith(it) } }

    /** La línea que conviene mostrar en la lista: la que tiene lo que se buscó o, si está en el título, la primera. */
    fun lineaDe(cancion: Cancion): String {
        val i = cancion.indice
        if (terminos.isEmpty() || numero != null || terminos.all { " $it" in i.titulo }) return cancion.primeraLinea
        val lineas = cancion.letra.map { textoPlano(it.substringAfter('\t')).trim() }
        val mejor = lineas.maxByOrNull { linea ->
            val preparada = " " + paraBuscar(linea)
            terminos.count { " $it" in preparada } * 2 + if (" $frase" in preparada) 1 else 0
        }
        return mejor?.takeIf { linea -> PALABRA.findAll(linea).any { incluye(it.value) } } ?: cancion.primeraLinea
    }

    private companion object {
        val ORDINAL = Regex("\\b([1-3])(ra|er|ro|da|do|a|o)\\b")
        val LETRA_Y_NUMERO = Regex("(?<=\\p{L})(?=\\d)|(?<=\\d)(?=\\p{L})")
        val ANTES_DEL_NUMERO = Regex("^(n|no|nro|num|numero|corito|coro|ano) (?=\\d+$)")
    }
}

/** Una palabra con sus apóstrofos y tildes. */
val PALABRA = Regex("[\\p{L}\\p{Nd}\\p{Mn}'’‘´`ʼªº°]+")

private fun String.tienePalabra(palabra: String) = " $palabra " in this || endsWith(" $palabra")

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

private val C_SUAVE = Regex("c(?=[ei])")
private val G_SUAVE = Regex("g(?=[ei])")
private val QU = Regex("qu(?=[ei])")
private val REPETIDAS = Regex("(.)\\1+")

/** Iguala las letras que se confunden al escribir: "b" y "v", "s", "c" y "z", "ll" e "y", la "h"... */
private fun sonido(palabra: String): String = palabra
    .replace("ch", "x")
    .replace("hu", "w")
    .replace("h", "")
    .replace("ll", "y")
    .replace(C_SUAVE, "s")
    .replace(G_SUAVE, "j")
    .replace(QU, "k")
    .replace('c', 'k')
    .replace('q', 'k')
    .replace('v', 'b')
    .replace('z', 's')
    .replace(REPETIDAS, "$1")

/** Cuántas letras hay que cambiar, poner o quitar en [buscado] para que [palabra] empiece así. */
private fun diferencias(buscado: String, palabra: String, maximo: Int): Int {
    if (palabra.startsWith(buscado)) return 0
    if (maximo == 0 || palabra.length < buscado.length - maximo) return maximo + 1
    var fila = IntArray(palabra.length + 1) { it }
    for (i in 1..buscado.length) {
        val nueva = IntArray(palabra.length + 1)
        nueva[0] = i
        for (j in 1..palabra.length) {
            val cambio = fila[j - 1] + if (buscado[i - 1] == palabra[j - 1]) 0 else 1
            nueva[j] = minOf(cambio, fila[j] + 1, nueva[j - 1] + 1)
        }
        fila = nueva
        if (fila.min() > maximo) return maximo + 1
    }
    return fila.min()
}
