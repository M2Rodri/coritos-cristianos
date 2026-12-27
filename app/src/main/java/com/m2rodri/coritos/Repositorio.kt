package com.m2rodri.coritos

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Decide qué canciones mostrar: las que vinieron dentro del APK o unas más nuevas ya descargadas,
 * y busca en internet si hay otras todavía más nuevas.
 */
class Repositorio(
    private val carpeta: File,
    private val url: String,
    private val incluido: () -> String,
) {
    private val descargado get() = File(carpeta, "coritos.json")
    private val etiqueta get() = File(carpeta, "coritos.etag")

    fun cargar(): Cancionero {
        val delApk = leerCancionero(incluido())
        val guardado = runCatching { leerCancionero(descargado.readText()) }.getOrNull()
        return if (guardado != null && guardado.version > delApk.version) guardado else delApk
    }

    /** Devuelve las canciones de internet si son más nuevas que [actual]; si no, o si algo falla, `null`. */
    fun buscarActualizacion(actual: Cancionero): Cancionero? = try {
        descargar(actual)
    } catch (_: IOException) {
        null // Sin internet: se sigue con lo que ya hay.
    }

    private fun descargar(actual: Cancionero): Cancionero? {
        val conexion = URL(url).openConnection() as HttpURLConnection
        try {
            conexion.connectTimeout = 10_000
            conexion.readTimeout = 20_000
            conexion.useCaches = false
            // Con la etiqueta, GitHub responde "sin cambios" y no se gastan datos.
            if (etiqueta.exists()) conexion.setRequestProperty("If-None-Match", etiqueta.readText())
            if (conexion.responseCode != HttpURLConnection.HTTP_OK) return null

            val texto = conexion.inputStream.use { it.readBytes().decodeToString() }
            // Un archivo dañado se ignora y se vuelve a pedir la próxima vez.
            val nuevo = runCatching { leerCancionero(texto) }.getOrNull() ?: return null
            val hayCambios = nuevo.version > actual.version
            if (hayCambios) guardar(descargado, texto)
            conexion.getHeaderField("ETag")?.let { guardar(etiqueta, it) }
            return nuevo.takeIf { hayCambios }
        } finally {
            conexion.disconnect()
        }
    }

    /** Escribe en un archivo aparte y lo renombra, para no dejar nunca uno a medias. */
    private fun guardar(destino: File, texto: String) {
        val temporal = File(carpeta, destino.name + ".tmp")
        temporal.writeText(texto)
        if (!temporal.renameTo(destino)) throw IOException("No se pudo guardar ${destino.name}")
    }
}
