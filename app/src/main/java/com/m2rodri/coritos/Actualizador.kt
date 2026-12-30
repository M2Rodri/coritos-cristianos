package com.m2rodri.coritos

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.roundToInt

/** Una versión de la app publicada junto a los coritos. */
data class VersionApp(
    /** El `versionCode` del APK. */
    val codigo: Int,
    val nombre: String,
    val url: String,
    val sha256: String,
)

/** El APK de [version], si ya se bajó entero a [carpeta]. */
fun apkBajado(version: VersionApp, carpeta: File): File? =
    File(carpeta, "app-${version.codigo}.apk").takeIf { it.exists() && sha256(it) == version.sha256 }

/** Para que una descarga interrumpida que todavía no terminó de cerrarse no escriba a la vez que la que la continúa. */
private val unaALaVez = Any()

/**
 * Deja el APK de [version] en [carpeta] y lo devuelve; si ya estaba, no lo baja otra vez.
 * Si se corta internet, lo que ya llegó queda guardado, y la próxima vez sigue desde ahí.
 */
fun bajarApk(version: VersionApp, carpeta: File, alAvanzar: (porcentaje: Int) -> Unit = {}): File = synchronized(unaALaVez) {
    apkBajado(version, carpeta)?.let { return it }
    val apk = File(carpeta, "app-${version.codigo}.apk")
    val temporal = File(carpeta, "bajando-${version.sha256}.tmp")
    carpeta.mkdirs()
    carpeta.listFiles()?.forEach { if (it != temporal) it.delete() }

    while (true) {
        val antes = temporal.length()
        try {
            seguirBajando(version.url, temporal, alAvanzar)
            break
        } catch (e: IOException) {
            // Mientras cada intento avance algo, se sigue enseguida; si no, se espera a que vuelva internet.
            if (temporal.length() <= antes) throw e
        }
    }
    if (sha256(temporal) != version.sha256) {
        temporal.delete()
        throw IOException("El APK llegó dañado")
    }
    if (!temporal.renameTo(apk)) throw IOException("No se pudo guardar el APK")
    apk
}

/** Baja [url] a [destino], continuando lo que ya tenga. */
private fun seguirBajando(url: String, destino: File, alAvanzar: (porcentaje: Int) -> Unit) {
    val conexion = URL(url).openConnection() as HttpURLConnection
    try {
        conexion.connectTimeout = 10_000
        conexion.readTimeout = 30_000
        conexion.setRequestProperty("Accept-Encoding", "identity")
        val tenia = destino.length()
        if (tenia > 0) conexion.setRequestProperty("Range", "bytes=$tenia-")
        val codigo = conexion.responseCode
        // Ya estaba entero: solo faltaba comprobarlo.
        if (codigo == NO_HAY_MAS && tenia > 0) return
        val continua = codigo == HttpURLConnection.HTTP_PARTIAL &&
            conexion.getHeaderField("Content-Range").orEmpty().startsWith("bytes $tenia-")
        if (!continua && codigo != HttpURLConnection.HTTP_OK) throw IOException("No está el APK: $codigo")
        var bajado = if (continua) tenia else 0L
        val total = if (conexion.contentLength > 0) bajado + conexion.contentLength else 0L
        conexion.inputStream.use { entrada ->
            FileOutputStream(destino, continua).use { salida ->
                val parte = ByteArray(32 * 1024)
                while (true) {
                    val leido = entrada.read(parte)
                    if (leido < 0) break
                    salida.write(parte, 0, leido)
                    bajado += leido
                    if (total > 0) alAvanzar((bajado * 100 / total).toInt())
                }
            }
        }
        if (bajado < total) throw IOException("Se cortó la descarga")
    } finally {
        conexion.disconnect()
    }
}

/** El servidor no tiene nada después de lo que ya se bajó. */
private const val NO_HAY_MAS = 416

private fun sha256(archivo: File): String =
    MessageDigest.getInstance("SHA-256").digest(archivo.readBytes()).joinToString("") { "%02x".format(it) }

/**
 * Instala una versión nueva encima de esta. Android solo la acepta si está firmada con la misma llave.
 *
 * Solo se instala cuando la persona lo pide, y Android siempre le pide confirmar.
 */
class Actualizador(private val contexto: Context) {
    private val preferencias = contexto.getSharedPreferences("actualizador", Context.MODE_PRIVATE)
    val carpeta = File(contexto.filesDir, "actualizacion")

    /**
     * Si Android todavía está con una instalación: revisándola, o esperando que se acepte.
     * Empezar otra la cancelaría, aunque la persona ya la haya aceptado en Play Protect.
     */
    fun enCurso(): Boolean {
        val id = preferencias.getInt(SESION, -1)
        val hace = System.currentTimeMillis() - preferencias.getLong(EMPEZADA, 0)
        return hace in 0 until MAXIMO_EN_CURSO_MS && contexto.packageManager.packageInstaller.mySessions.any { it.sessionId == id }
    }

    /** Cuánto dice Android que lleva de la instalación, o `null` si no hay ninguna. */
    fun porcentaje(): Int? = contexto.packageManager.packageInstaller
        .getSessionInfo(preferencias.getInt(SESION, -1))?.let { (it.progress * 100).roundToInt() }

    /** Si [sesion] es la última que se empezó, y no una anterior que se canceló. */
    fun esLaUltima(sesion: Int) = sesion == preferencias.getInt(SESION, -1)

    fun terminada() = preferencias.edit().remove(SESION).apply()

    /**
     * Le pide a Android que muestre siempre su pantalla: sin ella, Play Protect puede rechazarla sin decir nada.
     */
    fun instalar(apk: File, version: VersionApp) {
        val instalador = contexto.packageManager.packageInstaller
        // Android también avisa que se canceló cada intento anterior: eso ya no le interesa a nadie.
        terminada()
        instalador.mySessions.forEach { runCatching { instalador.abandonSession(it.sessionId) } }
        val opciones = SessionParams(SessionParams.MODE_FULL_INSTALL)
        opciones.setAppPackageName(contexto.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            opciones.setRequireUserAction(SessionParams.USER_ACTION_REQUIRED)
        }
        val id = instalador.createSession(opciones)
        preferencias.edit().putInt(SESION, id).putLong(EMPEZADA, System.currentTimeMillis())
            .putInt(CONFIRMADA, version.codigo).apply()
        instalador.openSession(id).use { sesion ->
            sesion.openWrite("app", 0, apk.length()).use { salida ->
                apk.inputStream().use { it.copyTo(salida) }
                sesion.fsync(salida)
            }
            val respuesta = Intent(contexto, RespuestaInstalador::class.java)
            // Android agrega el resultado a este aviso, por eso tiene que poder modificarse.
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val aviso = PendingIntent.getBroadcast(contexto, id, respuesta, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
            sesion.commit(aviso.intentSender)
        }
    }

    /** Si la versión que está instalada la pidió la persona desde la app. Solo lo dice una vez. */
    fun seAcabaDeConfirmar(): Boolean {
        val confirmada = preferencias.getInt(CONFIRMADA, 0) == BuildConfig.VERSION_CODE
        preferencias.edit().remove(CONFIRMADA).apply()
        return confirmada
    }

    /** La persona eligió "Más tarde": no se le vuelve a preguntar por [version] hasta el día siguiente. */
    fun posponer(version: VersionApp) = preferencias.edit().putInt(POSPUESTA, version.codigo)
        .putLong(POSPUESTA_HORA, System.currentTimeMillis()).putInt(AVISADA, version.codigo).apply()

    fun pospuesta(version: VersionApp): Boolean {
        val hace = System.currentTimeMillis() - preferencias.getLong(POSPUESTA_HORA, 0)
        return preferencias.getInt(POSPUESTA, 0) == version.codigo && hace in 0 until UN_DIA_MS
    }

    /** Si falta la notificación de que [version] está lista. Se muestra una sola vez por versión, para no insistir. */
    fun tocaNotificar(version: VersionApp): Boolean {
        if (preferencias.getInt(AVISADA, 0) == version.codigo) return false
        preferencias.edit().putInt(AVISADA, version.codigo).apply()
        return true
    }

    companion object {
        private const val POSPUESTA = "pospuesta"
        private const val POSPUESTA_HORA = "pospuestaHora"
        private const val AVISADA = "avisada"
        private const val UN_DIA_MS = 24 * 60 * 60_000L
        private const val SESION = "sesion"
        private const val CONFIRMADA = "confirmada"
        private const val EMPEZADA = "empezada"
        private const val MAXIMO_EN_CURSO_MS = 10 * 60_000L
    }
}

/** Qué decirle a la persona cuando Android no instaló; lo que va entre paréntesis sirve para averiguar la causa. */
fun problemaAlInstalar(estado: Int, detalle: String?): String {
    val causa = when {
        "VERIFICATION" in detalle.orEmpty() -> "Play Protect, la seguridad de Google, no la dejó instalar."
        estado == PackageInstaller.STATUS_FAILURE_STORAGE -> "No hay espacio suficiente en el celular."
        estado == PackageInstaller.STATUS_FAILURE_ABORTED -> "Se canceló la instalación."
        else -> "Android no la dejó instalar."
    }
    return "$causa (${listOfNotNull(estado, detalle?.takeIf { it.isNotBlank() }).joinToString(": ")})"
}

/** Recibe lo que Android contesta a una instalación pedida por [Actualizador]. */
class RespuestaInstalador : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val estado = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (estado == PackageInstaller.STATUS_SUCCESS) return
        val detalle = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        if (estado == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            anotar("Actualización: Android pide confirmar")
            @Suppress("DEPRECATION") // La forma nueva falla en Android 13.
            Descarga.porConfirmar.value = intent.getParcelableExtra(Intent.EXTRA_INTENT)
            return
        }
        anotar("Actualización: no se instaló, estado $estado: $detalle")
        // La respuesta puede ser de un intento anterior que se canceló al empezar otro.
        val actualizador = Actualizador(contexto)
        if (!actualizador.esLaUltima(intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1))) return
        actualizador.terminada()
        Descarga.noSeInstalo(problemaAlInstalar(estado, detalle))
    }
}
