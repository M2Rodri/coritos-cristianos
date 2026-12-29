package com.m2rodri.coritos

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.HttpURLConnection.HTTP_NOT_MODIFIED
import java.net.HttpURLConnection.HTTP_OK
import java.net.URL
import java.security.PublicKey

/** De dónde se bajan las canciones. */
data class Fuente(
    /** Lista de ramas del repositorio. GitHub la responde siempre al día. */
    val ramas: String,
    /** El archivo de canciones, con `%s` en lugar de la rama o la versión del repositorio. */
    val archivo: String,
    /** Una copia del mismo archivo en otro servicio, por si GitHub no atiende. Puede estar atrasada unas horas. */
    val respaldo: String,
    /** Comprueba la firma del archivo, venga de donde venga. */
    val llave: PublicKey,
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
    /** Recibe lo que falle, para el registro. */
    private val anotar: (String) -> Unit = {},
    private val incluido: () -> String,
) {
    /** Lo último que se revisó, para no volver a bajarlo. */
    private data class Marca(val commit: String, val etag: String, val version: Int)

    private val descargado get() = File(carpeta, "coritos.json")
    private val archivoMarca get() = File(carpeta, "coritos.marca")

    fun cargar(): Cancionero {
        val delApk = leerCancionero(incluido())
        val guardado = runCatching { leerCancionero(descargado.readText()) }
            .onFailure { if (descargado.exists()) anotar("Coritos: no se pudo leer lo descargado: $it") }.getOrNull()
        return if (guardado != null && guardado.version > delApk.version) guardado else delApk
    }

    /**
     * Con [alInstante] se entera de lo recién publicado; si no, puede tardar unos 5 minutos.
     * A cambio, la consulta normal es muy liviana para GitHub, y pueden hacerla miles de celulares.
     */
    fun buscarActualizacion(actual: Cancionero, alInstante: Boolean = false): Resultado = try {
        // Si se perdió lo descargado, la marca ya no vale y hay que bajarlo de nuevo.
        val marca = leerMarca()?.takeIf { it.version <= actual.version }
        val commit = if (alInstante) ultimoCommit() else null
        if (commit != null && commit == marca?.commit) Resultado.SinCambios else descargar(actual, commit, marca)
    } catch (e: IOException) {
        anotar("Coritos: no se pudo buscar: $e")
        Resultado.SinInternet // Se sigue con lo que ya hay.
    }

    /** Lo que hay publicado ahora, sin guardarlo. Es `null` si el archivo no sirve. */
    fun publicado(): Cancionero? {
        val actual = cargar()
        val bajado = bajar(null, leerMarca()?.takeIf { it.version <= actual.version }?.etag) ?: return actual
        return bajado.cancionero()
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

    private fun descargar(actual: Cancionero, commit: String?, marca: Marca?): Resultado {
        val bajado = bajar(commit, marca?.etag)
        if (bajado == null) {
            if (marca != null && commit != null) guardarMarca(marca.copy(commit = commit))
            return Resultado.SinCambios
        }
        // Un archivo dañado o sin firma se ignora y se vuelve a pedir la próxima vez.
        val nuevo = bajado.cancionero() ?: return Resultado.SinCambios
        // La caché de GitHub y el respaldo pueden dar uno anterior al que ya se tiene.
        if (nuevo.version < actual.version) return Resultado.SinCambios
        val hayCambios = nuevo.version > actual.version
        if (hayCambios) guardar(descargado, bajado.texto)
        guardarMarca(Marca(commit.orEmpty(), bajado.etag, nuevo.version))
        return if (hayCambios) Resultado.Nuevo(nuevo) else Resultado.SinCambios
    }

    private class Bajado(val texto: String, val etag: String)

    private fun Bajado.cancionero(): Cancionero? =
        if (firmaValida(texto, fuente.llave)) {
            runCatching { leerCancionero(texto) }.onFailure { anotar("Coritos: el archivo publicado no se pudo leer: $it") }.getOrNull()
        } else {
            anotar("Coritos: el archivo publicado no tiene una firma válida")
            null
        }

    /** Baja el archivo de GitHub o, si no atiende, del respaldo. Es `null` si no cambió desde [etag]. */
    private fun bajar(commit: String?, etag: String?): Bajado? = try {
        bajarDe(fuente.archivo.format(commit ?: RAMA), etag)
    } catch (e: IOException) {
        anotar("Coritos: GitHub no atendió, se prueba el respaldo: $e")
        // La etiqueta es de GitHub: no sirve para el respaldo, ni la del respaldo para GitHub.
        bajarDe(fuente.respaldo, null)?.let { Bajado(it.texto, etag = "") }
    }

    private fun bajarDe(url: String, etag: String?): Bajado? = pedir(url, etag) { conexion ->
        when (val codigo = conexion.responseCode) {
            HTTP_OK -> Bajado(conexion.texto(), conexion.getHeaderField("ETag").orEmpty())
            HTTP_NOT_MODIFIED -> null
            else -> throw IOException("El servidor respondió $codigo")
        }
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

    private fun HttpURLConnection.texto(): String = inputStream.use { entrada ->
        val leido = ByteArrayOutputStream()
        val parte = ByteArray(16 * 1024)
        while (true) {
            val cantidad = entrada.read(parte)
            if (cantidad < 0) break
            leido.write(parte, 0, cantidad)
            if (leido.size() > MAXIMO) throw IOException("El archivo es demasiado grande")
        }
        leido.toByteArray().decodeToString()
    }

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

        /** Unas treinta veces lo que pesan hoy los coritos: nadie puede llenar el celular con un archivo sin fin. */
        const val MAXIMO = 5 * 1024 * 1024
        val COMMIT_PRINCIPAL = Regex("([0-9a-f]{40}) refs/heads/$RAMA\n")
    }
}
