package com.m2rodri.coritos

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.HttpURLConnection.HTTP_NOT_MODIFIED
import java.net.HttpURLConnection.HTTP_OK
import java.net.URL

/** De dónde se bajan las canciones. */
data class Fuente(
    /** Lista de ramas del repositorio. GitHub la responde siempre al día. */
    val ramas: String,
    /** El archivo de canciones, con `%s` en lugar de la rama o la versión del repositorio. */
    val archivo: String,
)

sealed interface Resultado {
    data class Nuevo(val cancionero: Cancionero) : Resultado
    data object SinCambios : Resultado
    data object SinInternet : Resultado
}

/**
 * Decide qué canciones mostrar: las que vinieron dentro del APK o unas más nuevas ya descargadas,
 * y busca en internet si hay otras todavía más nuevas.
 */
class Repositorio(
    private val carpeta: File,
    private val fuente: Fuente,
    private val incluido: () -> String,
) {
    /** Lo último que se revisó, para no volver a bajarlo. */
    private data class Marca(val commit: String, val etag: String, val version: Int)

    private val descargado get() = File(carpeta, "coritos.json")
    private val archivoMarca get() = File(carpeta, "coritos.marca")

    fun cargar(): Cancionero {
        val delApk = leerCancionero(incluido())
        val guardado = runCatching { leerCancionero(descargado.readText()) }.getOrNull()
        return if (guardado != null && guardado.version > delApk.version) guardado else delApk
    }

    fun buscarActualizacion(actual: Cancionero): Resultado = try {
        // Si se perdió lo descargado, la marca ya no vale y hay que bajarlo de nuevo.
        val marca = leerMarca()?.takeIf { it.version <= actual.version }
        val commit = ultimoCommit()
        if (commit != null && commit == marca?.commit) Resultado.SinCambios else descargar(actual, commit, marca)
    } catch (_: IOException) {
        Resultado.SinInternet // Se sigue con lo que ya hay.
    }

    /** Lo que hay publicado ahora, sin guardarlo. Es `null` si el archivo está dañado. */
    fun publicado(): Cancionero? = pedir(fuente.archivo.format(ultimoCommit() ?: RAMA)) { conexion ->
        if (conexion.responseCode != HTTP_OK) throw IOException("GitHub respondió ${conexion.responseCode}")
        runCatching { leerCancionero(conexion.texto()) }.getOrNull()
    }

    /**
     * La última versión del repositorio. Con ella se pide el archivo exacto: el de la rama lo guarda
     * GitHub en caché unos 5 minutos. Es `null` si no se pudo saber, y entonces se usa el de la rama.
     */
    private fun ultimoCommit(): String? = try {
        pedir(fuente.ramas) { conexion ->
            if (conexion.responseCode == HTTP_OK) COMMIT_PRINCIPAL.find(conexion.texto())?.groupValues?.get(1) else null
        }
    } catch (_: IOException) {
        null
    }

    private fun descargar(actual: Cancionero, commit: String?, marca: Marca?): Resultado =
        pedir(fuente.archivo.format(commit ?: RAMA), marca?.etag) { conexion ->
            val codigo = conexion.responseCode
            if (codigo == HTTP_NOT_MODIFIED && marca != null) {
                guardarMarca(marca.copy(commit = commit.orEmpty()))
                return@pedir Resultado.SinCambios
            }
            if (codigo != HTTP_OK) throw IOException("GitHub respondió $codigo")

            val texto = conexion.texto()
            // Un archivo dañado se ignora y se vuelve a pedir la próxima vez.
            val nuevo = runCatching { leerCancionero(texto) }.getOrNull() ?: return@pedir Resultado.SinCambios
            val hayCambios = nuevo.version > actual.version
            if (hayCambios) guardar(descargado, texto)
            guardarMarca(Marca(commit.orEmpty(), conexion.getHeaderField("ETag").orEmpty(), nuevo.version))
            if (hayCambios) Resultado.Nuevo(nuevo) else Resultado.SinCambios
        }

    private fun <T> pedir(url: String, etag: String? = null, leer: (HttpURLConnection) -> T): T {
        val conexion = URL(url).openConnection() as HttpURLConnection
        try {
            conexion.connectTimeout = 10_000
            conexion.readTimeout = 20_000
            conexion.useCaches = false
            // Con la etiqueta, GitHub responde "sin cambios" y no se gastan datos.
            if (!etag.isNullOrEmpty()) conexion.setRequestProperty("If-None-Match", etag)
            return leer(conexion)
        } finally {
            conexion.disconnect()
        }
    }

    private fun HttpURLConnection.texto() = inputStream.use { it.readBytes().decodeToString() }

    private fun leerMarca(): Marca? = runCatching {
        val (commit, etag, version) = archivoMarca.readLines()
        Marca(commit, etag, version.toInt())
    }.getOrNull()

    private fun guardarMarca(marca: Marca) =
        guardar(archivoMarca, "${marca.commit}\n${marca.etag}\n${marca.version}")

    /** Escribe en un archivo aparte y lo renombra, para no dejar nunca uno a medias. */
    private fun guardar(destino: File, texto: String) {
        val temporal = File(carpeta, destino.name + ".tmp")
        temporal.writeText(texto)
        if (!temporal.renameTo(destino)) throw IOException("No se pudo guardar ${destino.name}")
    }

    private companion object {
        const val RAMA = "main"
        val COMMIT_PRINCIPAL = Regex("([0-9a-f]{40}) refs/heads/$RAMA\n")
    }
}
