package com.m2rodri.coritos

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lo que va pasando en la app, para averiguar qué falló en un celular que no se tiene a mano.
 * Queda solo en ese celular: sale únicamente si la persona lo envía.
 */
class Registro(private val carpeta: File, private val maximo: Int = 200 * 1024) {
    private val archivo get() = File(carpeta, "registro.txt")
    private val marcaCierre get() = File(carpeta, "registro.cierre")

    /** La app se cerró por un error y todavía no se le ofreció a la persona enviarlo. */
    var cierrePendiente: Boolean
        get() = marcaCierre.exists()
        set(pendiente) {
            // Que no se pueda anotar nunca tiene que romper la app.
            runCatching { if (pendiente) marcaCierre.writeText("") else marcaCierre.delete() }
        }

    @Synchronized
    fun anotar(que: String, hora: Date = Date()) {
        runCatching {
            // Lo que ocupa varias líneas va con sangría: así se sabe dónde empieza cada anotación.
            val texto = que.trimEnd().replace("\n", "\n    ")
            carpeta.mkdirs()
            archivo.appendText("${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(hora)}  $texto\n")
            if (archivo.length() > maximo) {
                val quedan = entradas().let { todas ->
                    var largo = 0
                    todas.takeLastWhile { entrada ->
                        largo += entrada.toByteArray().size + 1
                        largo <= maximo / 2
                    }
                }
                archivo.writeText(quedan.joinToString("") { "$it\n" })
            }
        }
    }

    /** Las anotaciones, de la más vieja a la más nueva. */
    @Synchronized
    fun entradas(): List<String> {
        val lineas = runCatching { archivo.readLines() }.getOrDefault(emptyList())
        val entradas = mutableListOf<StringBuilder>()
        for (linea in lineas) {
            if (linea.startsWith(" ") && entradas.isNotEmpty()) entradas.last().append('\n').append(linea)
            else entradas += StringBuilder(linea)
        }
        return entradas.map { it.toString() }
    }
}

private var registro: Registro? = null

fun registro(contexto: Context): Registro =
    registro ?: Registro(contexto.applicationContext.filesDir).also { registro = it }

/** Anota algo en el registro de la app. */
fun anotar(que: String) {
    Log.i("Coritos", que)
    registro?.anotar(que)
}

/** Se crea antes que cualquier pantalla o trabajo en segundo plano: así no se escapa ningún error. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val registro = registro(this)
        val deAndroid = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            registro.anotar("LA APP SE CERRÓ POR UN ERROR (${hilo.name})\n${error.stackTraceToString().take(MAXIMO_ERROR)}")
            registro.cierrePendiente = true
            deAndroid?.uncaughtException(hilo, error)
        }
        anotar("Empieza la app: versión ${version()}, ${celular()}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching { anotarCierresAnteriores(registro) }
    }

    /** Lo que la app no alcanza a ver por sí misma, porque Android la cerró: trabas, falta de memoria... */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun anotarCierresAnteriores(registro: Registro) {
        val preferencias = getSharedPreferences("registro", MODE_PRIVATE)
        val visto = preferencias.getLong(VISTO, 0)
        val nuevos = getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 10)
            .filter { it.timestamp > visto }.sortedBy { it.timestamp }
        if (nuevos.isEmpty()) return
        preferencias.edit().putLong(VISTO, nuevos.last().timestamp).apply()
        for (cierre in nuevos) {
            val grave = cierre.reason == ApplicationExitInfo.REASON_ANR || cierre.reason == ApplicationExitInfo.REASON_CRASH_NATIVE
            val motivo = when (cierre.reason) {
                ApplicationExitInfo.REASON_ANR -> "LA APP SE TRABÓ"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "LA APP SE CERRÓ POR UN ERROR INTERNO"
                ApplicationExitInfo.REASON_CRASH -> "se cerró por un error"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "Android la cerró por falta de memoria"
                ApplicationExitInfo.REASON_USER_REQUESTED -> "se cerró a pedido de la persona o al actualizarla"
                else -> "motivo ${cierre.reason}"
            }
            val hora = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(cierre.timestamp))
            // Dónde estaba trabada la pantalla.
            val traba = if (cierre.reason == ApplicationExitInfo.REASON_ANR) {
                runCatching {
                    cierre.traceInputStream?.bufferedReader()?.useLines { lineas ->
                        lineas.dropWhile { !it.startsWith("\"main\"") }.takeWhile { it.isNotBlank() }.take(40).joinToString("\n")
                    }
                }.getOrNull()
            } else {
                null
            }
            anotar(listOfNotNull("Cierre anterior ($hora): $motivo. ${cierre.description.orEmpty()}", traba).joinToString("\n"))
            // La primera vez pueden ser de una versión anterior: se anotan, pero no se molesta a nadie.
            if (grave && visto > 0) registro.cierrePendiente = true
        }
    }

    private companion object {
        const val VISTO = "visto"
        const val MAXIMO_ERROR = 12_000
    }
}

private fun version() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

private fun celular() = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

/** Lo que conviene saber del celular para entender un error. Nada que diga de quién es. */
fun resumenDelCelular(contexto: Context, coritos: Int?): String {
    val pantalla = contexto.resources.configuration
    fun siNo(valor: Boolean) = if (valor) "sí" else "no"
    val instala = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) contexto.packageManager.canRequestPackageInstalls() else null
    return listOfNotNull(
        "App: versión ${version()}",
        "Coritos: versión ${coritos ?: "?"}",
        "Celular: ${celular()}",
        "Pantalla: ${pantalla.screenWidthDp} x ${pantalla.screenHeightDp}, letra ${(pantalla.fontScale * 100).toInt()} %",
        "Idioma: ${Locale.getDefault().toLanguageTag()}",
        "Espacio libre: ${contexto.filesDir.usableSpace / (1024 * 1024)} MB",
        instala?.let { "Permiso para instalar: ${siNo(it)}" },
        "Notificaciones: ${siNo(NotificationManagerCompat.from(contexto).areNotificationsEnabled())}",
    ).joinToString("\n")
}

/** Abre WhatsApp, el correo o lo que la persona elija, con el registro en un archivo adjunto. */
fun enviarRegistro(contexto: Context, coritos: Int?) {
    try {
        val archivo = File(contexto.cacheDir, "registro/registro-coritos.txt")
        archivo.parentFile?.mkdirs()
        archivo.writeText(
            resumenDelCelular(contexto, coritos) + "\n\n" + registro(contexto).entradas().joinToString("\n") + "\n",
        )
        val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.archivos", archivo)
        val enviar = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        enviar.clipData = ClipData.newRawUri(null, uri)
        contexto.startActivity(Intent.createChooser(enviar, "Enviar registro"))
    } catch (e: Exception) {
        anotar("No se pudo enviar el registro: $e")
    }
}
