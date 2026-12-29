package com.m2rodri.coritos

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Cómo va la versión nueva de la app. */
sealed interface EstadoVersion {
    val version: VersionApp

    data class Bajando(override val version: VersionApp, val porcentaje: Int) : EstadoVersion

    /** Ya está en el celular: solo falta instalarla. */
    data class Lista(
        override val version: VersionApp,
        /** Se le pidió a Android que la instale y todavía no contestó. */
        val instalando: Boolean = false,
        /** Por qué no se instaló la última vez que se intentó. */
        val problema: String? = null,
    ) : EstadoVersion
}

/** Lo comparten la pantalla y el trabajo en segundo plano. */
object Descarga {
    /** `null` si no hay ninguna versión nueva. */
    val estado = MutableStateFlow<EstadoVersion?>(null)

    /** La pantalla de Android para confirmar la instalación. La abre la app, porque desde atrás no siempre se puede. */
    val porConfirmar = MutableStateFlow<Intent?>(null)

    fun noSeInstalo(problema: String) = estado.update {
        if (it is EstadoVersion.Lista) it.copy(instalando = false, problema = problema) else it
    }

    @Volatile
    var appALaVista = false

    /** Baja [version] aunque se salga de la app. Si se corta internet, Android la sigue cuando vuelve. */
    fun empezar(contexto: Context, version: VersionApp) {
        if (estado.value?.version == version) return
        anotar("Actualización: empieza a bajar la versión ${version.nombre} (${version.codigo})")
        estado.value = EstadoVersion.Bajando(version, 0)
        val datos = PersistableBundle().apply {
            putInt("codigo", version.codigo)
            putString("nombre", version.nombre)
            putString("url", version.url)
            putString("sha256", version.sha256)
        }
        val trabajo = trabajo(contexto, TrabajoActualizar.BAJAR).setExtras(datos)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) trabajo.setExpedited(true)
        contexto.getSystemService(JobScheduler::class.java).schedule(trabajo.build())
    }

    /** Con la app cerrada, mira de vez en cuando si se publicó una versión nueva. */
    @SuppressLint("MissingPermission") // RECEIVE_BOOT_COMPLETED está en el manifiesto.
    fun vigilar(contexto: Context) {
        val agenda = contexto.getSystemService(JobScheduler::class.java)
        val cada = TimeUnit.HOURS.toMillis(3)
        // Si quedó agendado con otra frecuencia por una versión anterior, se cambia.
        if (agenda.getPendingJob(TrabajoActualizar.VIGILAR)?.intervalMillis == cada) return
        val trabajo = trabajo(contexto, TrabajoActualizar.VIGILAR)
        agenda.schedule(trabajo.setPeriodic(cada).setPersisted(true).build())
    }

    private fun trabajo(contexto: Context, id: Int) =
        JobInfo.Builder(id, ComponentName(contexto, TrabajoActualizar::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
}

class TrabajoActualizar : JobService() {
    private val ambito = CoroutineScope(Dispatchers.IO)
    private val tareas = mutableMapOf<Int, Job>()

    override fun onStartJob(parametros: JobParameters): Boolean {
        tareas[parametros.jobId] = ambito.launch {
            val repetir = try {
                if (parametros.jobId == BAJAR) bajar(parametros.extras) else vigilar()
                false
            } catch (e: IOException) {
                anotar("Segundo plano: no se pudo ${if (parametros.jobId == BAJAR) "bajar la actualización" else "buscar versiones"}, se intentará otra vez: $e")
                true
            }
            jobFinished(parametros, repetir)
        }
        return true
    }

    override fun onStopJob(parametros: JobParameters): Boolean {
        tareas.remove(parametros.jobId)?.cancel()
        return true
    }

    private fun vigilar() {
        val repositorio = Repositorio(filesDir, fuente, ::anotar) {
            assets.open("coritos.json").use { it.readBytes().decodeToString() }
        }
        // Los coritos nuevos no se guardan aquí, para que la app los anuncie cuando se abra.
        val version = repositorio.publicado()?.app ?: return
        if (version.codigo > BuildConfig.VERSION_CODE) Descarga.empezar(this, version)
    }

    private fun bajar(datos: PersistableBundle) {
        val version = VersionApp(
            datos.getInt("codigo"),
            datos.getString("nombre").orEmpty(),
            datos.getString("url").orEmpty(),
            datos.getString("sha256").orEmpty(),
        )
        val actualizador = Actualizador(this)
        val tarea = tareas[BAJAR]
        var avisado = 0L
        bajarApk(version, actualizador.carpeta) { porcentaje ->
            tarea?.ensureActive()
            val nuevo = EstadoVersion.Bajando(version, porcentaje)
            if (Descarga.estado.value != nuevo) {
                Descarga.estado.value = nuevo
                val ahora = SystemClock.elapsedRealtime()
                if (!Descarga.appALaVista && ahora - avisado >= 1_000) {
                    avisado = ahora
                    avisar(this, "Bajando la versión ${version.nombre}", porcentaje)
                }
            }
        }
        Descarga.estado.value = EstadoVersion.Lista(version)
        anotar("Actualización: la versión ${version.nombre} (${version.codigo}) está bajada")
        NotificationManagerCompat.from(this).cancel(AVISO_BAJANDO)
        // Nunca se instala sola: la persona decide cuándo.
        if (!Descarga.appALaVista && !actualizador.enCurso() && actualizador.tocaNotificar(version)) {
            avisar(this, "La versión ${version.nombre} está lista. Toca para actualizar", instalar = true)
        }
    }

    companion object {
        const val BAJAR = 1
        const val VIGILAR = 2
    }
}

/** Android cierra la app para cambiarla por la nueva: avisa que ya se puede volver a entrar. */
class RecienActualizada : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        anotar("Actualización: quedó instalada la ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        if (Actualizador(contexto).seAcabaDeConfirmar()) avisar(contexto, "Ya está actualizada. Toca para abrir")
    }
}

private const val AVISO = 1

/** Va aparte: Android descarta los cambios muy seguidos de una notificación, y se perdería el aviso de que está lista. */
private const val AVISO_BAJANDO = 2
private const val CANAL = "versiones"

fun quitarAviso(contexto: Context) = NotificationManagerCompat.from(contexto).run {
    cancel(AVISO)
    cancel(AVISO_BAJANDO)
}

/** Muestra una notificación; con [porcentaje], la de la descarga. Con [instalar], al tocarla se instala la versión nueva. */
@SuppressLint("MissingPermission")
private fun avisar(contexto: Context, texto: String, porcentaje: Int? = null, instalar: Boolean = false) {
    val avisos = NotificationManagerCompat.from(contexto)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    avisos.createNotificationChannel(
        NotificationChannelCompat.Builder(CANAL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName("Versiones nuevas de la app").build(),
    )
    val abrir = Intent(contexto, MainActivity::class.java)
        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(MainActivity.INSTALAR, instalar)
    val alTocar = PendingIntent.getActivity(
        contexto, 0, abrir, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val aviso = NotificationCompat.Builder(contexto, CANAL)
        .setSmallIcon(R.drawable.ic_libro)
        .setContentTitle(contexto.getString(R.string.app_name))
        .setContentText(if (porcentaje == null) texto else "$texto: $porcentaje %")
        .setContentIntent(alTocar)
        .setAutoCancel(true)
        .setSilent(porcentaje != null)
    if (porcentaje != null) aviso.setProgress(100, porcentaje, false)
    avisos.notify(if (porcentaje == null) AVISO else AVISO_BAJANDO, aviso.build())
}
