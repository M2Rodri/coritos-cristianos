package com.m2rodri.coritos

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.os.Build
import android.util.Log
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
 * La primera vez, Android pide permiso y confirmación. Después, desde Android 12, se actualiza sin preguntar;
 * en los anteriores hay que confirmar siempre.
 */
class Actualizador(private val contexto: Context) {
    private val preferencias = contexto.getSharedPreferences("actualizador", Context.MODE_PRIVATE)
    val carpeta = File(contexto.filesDir, "actualizacion")

    /** Si para instalar [version] hay que pedírselo a la persona. */
    fun necesitaPermiso(version: VersionApp): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !contexto.packageManager.canRequestPackageInstalls() ||
            preferencias.getInt(PREGUNTAR, 0) == version.codigo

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
     * Si la instalación [callada] necesita confirmación, no molesta: queda anotado para preguntar después.
     * Si no es callada, Android siempre muestra su pantalla: sin ella, Play Protect puede rechazarla sin decir nada.
     */
    fun instalar(apk: File, version: VersionApp, callada: Boolean) {
        val instalador = contexto.packageManager.packageInstaller
        // Android también avisa que se canceló cada intento anterior: eso ya no le interesa a nadie.
        terminada()
        instalador.mySessions.forEach { runCatching { instalador.abandonSession(it.sessionId) } }
        val opciones = SessionParams(SessionParams.MODE_FULL_INSTALL)
        opciones.setAppPackageName(contexto.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            opciones.setRequireUserAction(
                if (callada) SessionParams.USER_ACTION_NOT_REQUIRED else SessionParams.USER_ACTION_REQUIRED,
            )
        }
        val id = instalador.createSession(opciones)
        preferencias.edit().putInt(SESION, id).putLong(EMPEZADA, System.currentTimeMillis())
            .putInt(CONFIRMADA, if (callada) 0 else version.codigo).apply()
        instalador.openSession(id).use { sesion ->
            sesion.openWrite("app", 0, apk.length()).use { salida ->
                apk.inputStream().use { it.copyTo(salida) }
                sesion.fsync(salida)
            }
            val respuesta = Intent(contexto, RespuestaInstalador::class.java)
                .putExtra(CALLADA, callada)
                .putExtra(CODIGO, version.codigo)
            // Android agrega el resultado a este aviso, por eso tiene que poder modificarse.
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val aviso = PendingIntent.getBroadcast(contexto, id, respuesta, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
            sesion.commit(aviso.intentSender)
        }
    }

    /** Si la versión que está instalada la instaló la persona desde la app, y no se instaló sola. Solo lo dice una vez. */
    fun seAcabaDeConfirmar(): Boolean {
        val confirmada = preferencias.getInt(CONFIRMADA, 0) == BuildConfig.VERSION_CODE
        preferencias.edit().remove(CONFIRMADA).apply()
        return confirmada
    }

    fun preguntarLaProximaVez(codigo: Int) = preferencias.edit().putInt(PREGUNTAR, codigo).apply()

    companion object {
        const val CALLADA = "callada"
        const val CODIGO = "codigo"
        private const val PREGUNTAR = "preguntar"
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
        val callada = intent.getBooleanExtra(Actualizador.CALLADA, false)
        Log.i("Actualizador", "estado $estado: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")

        if (estado == PackageInstaller.STATUS_PENDING_USER_ACTION && !callada) {
            @Suppress("DEPRECATION") // La forma nueva falla en Android 13.
            Descarga.porConfirmar.value = intent.getParcelableExtra(Intent.EXTRA_INTENT)
            return
        }
        val sesion = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        // Que falte confirmar no es un problema: se pregunta la próxima vez.
        val actualizador = Actualizador(contexto)
        val esLaUltima = actualizador.esLaUltima(sesion)
        if (esLaUltima) actualizador.terminada()
        if (estado != PackageInstaller.STATUS_PENDING_USER_ACTION && esLaUltima) {
            Descarga.noSeInstalo(problemaAlInstalar(estado, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)))
        }
        if (callada) {
            if (esLaUltima) actualizador.preguntarLaProximaVez(intent.getIntExtra(Actualizador.CODIGO, 0))
            runCatching { contexto.packageManager.packageInstaller.abandonSession(sesion) }
        }
    }
}
