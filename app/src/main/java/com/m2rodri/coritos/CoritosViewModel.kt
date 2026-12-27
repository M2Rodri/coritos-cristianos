package com.m2rodri.coritos

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** De dónde se bajan las canciones. Los tests lo cambian por un servidor local. */
var fuente = Fuente(BuildConfig.URL_RAMAS, BuildConfig.URL_CORITOS)

class CoritosViewModel(app: Application) : AndroidViewModel(app) {
    private val preferencias = app.getSharedPreferences("coritos", Context.MODE_PRIVATE)
    private val repositorio = Repositorio(app.filesDir, fuente) {
        app.assets.open("coritos.json").use { it.readBytes().decodeToString() }
    }
    private val actualizador = Actualizador(app)
    private var trabajo: Job? = null
    private var descargaApp: Job? = null
    private var proximoIntentoApp = 0L
    private var apk: File? = null

    /** `null` mientras se cargan las canciones. */
    var cancionero by mutableStateOf<Cancionero?>(null)
        private set

    var tema by mutableStateOf(Tema.entries.find { it.name == preferencias.getString(TEMA, null) } ?: Tema.CLARO)
        private set

    /** Dónde se quedó la persona: la lista y la última canción que abrió, como "<lista>/<canción>". */
    var marcador by mutableStateOf(preferencias.getString(MARCADOR, null))
        private set

    /** Canciones recién llegadas de internet que todavía no se avisaron, por lista. */
    var novedades by mutableStateOf<List<Coleccion>>(emptyList())
        private set

    var favoritos by mutableStateOf(preferencias.getStringSet(FAVORITOS, null).orEmpty().toSet())
        private set

    /** Tamaño de la letra, en porcentaje. */
    var tamano by mutableIntStateOf(preferencias.getInt(TAMANO, 100))
        private set

    /** Versión nueva de la app, ya descargada, que hay que ofrecer porque no se puede instalar sola. */
    var appPorConfirmar by mutableStateOf<VersionApp?>(null)
        private set

    /** `true` mientras gira el círculo de refrescar. */
    var refrescando by mutableStateOf(false)
        private set

    /** Respuesta corta a quien deslizó para refrescar, hasta que se muestra. */
    var mensaje by mutableStateOf<String?>(null)
        private set

    /** Carga las canciones la primera vez y busca nuevas. Se repite sola mientras la app está a la vista. */
    fun actualizar() {
        if (trabajo?.isActive == true) return
        trabajo = viewModelScope.launch { buscar() }
    }

    /** Busca canciones nuevas porque la persona lo pidió, y le dice qué pasó. */
    fun refrescar() {
        if (refrescando) return
        refrescando = true
        val anterior = trabajo
        trabajo = viewModelScope.launch {
            anterior?.join()
            // La búsqueda automática pudo encontrarlas un instante antes: por eso se miran las novedades.
            val resultado = buscar()
            mensaje = when {
                novedades.isNotEmpty() -> "Llegaron coritos nuevos"
                resultado is Resultado.Nuevo -> "Coritos actualizados"
                resultado is Resultado.SinCambios -> "Ya tienes los últimos coritos"
                else -> "No hay conexión a internet"
            }
            refrescando = false
        }
    }

    private suspend fun buscar(): Resultado {
        val actual = cancionero
            ?: withContext(Dispatchers.IO) { repositorio.cargar() }.also(::mostrar)
        val resultado = withContext(Dispatchers.IO) { repositorio.buscarActualizacion(actual) }
        if (resultado is Resultado.Nuevo) {
            novedades = novedades + resultado.cancionero.nuevasDesde(actual)
            mostrar(resultado.cancionero)
        }
        if (resultado !is Resultado.SinInternet) prepararApp()
        return resultado
    }

    private fun mostrar(nuevo: Cancionero) {
        cancionero = nuevo
        viewModelScope.launch(Dispatchers.Default) { nuevo.prepararBusqueda() }
    }

    /** Si hay una versión nueva de la app, la baja sin interrumpir. */
    private fun prepararApp() {
        val version = cancionero?.app ?: return
        if (version.codigo <= BuildConfig.VERSION_CODE || apk != null || descargaApp?.isActive == true) return
        if (SystemClock.elapsedRealtime() < proximoIntentoApp) return
        // Si falla, no insiste enseguida, para no gastar datos.
        proximoIntentoApp = SystemClock.elapsedRealtime() + REINTENTO_APP_MS
        descargaApp = viewModelScope.launch {
            apk = withContext(Dispatchers.IO) {
                try {
                    bajarApk(version, actualizador.carpeta)
                } catch (_: IOException) {
                    null
                }
            }
            if (apk != null && actualizador.necesitaPermiso(version)) appPorConfirmar = version
        }
    }

    /** Al salir de la app se instala la versión nueva, porque Android la cierra para cambiarla. */
    fun alSalir() {
        val version = cancionero?.app ?: return
        if (!actualizador.necesitaPermiso(version)) instalarApp(version, callada = true)
    }

    fun confirmarApp() {
        appPorConfirmar?.let { instalarApp(it, callada = false) }
        appPorConfirmar = null
    }

    fun posponerApp() {
        appPorConfirmar = null
    }

    private fun instalarApp(version: VersionApp, callada: Boolean) {
        val archivo = apk ?: return
        try {
            actualizador.instalar(archivo, version, callada)
        } catch (_: IOException) {
            // Por ejemplo, sin espacio. Se vuelve a intentar la próxima vez.
        }
        // Si Android no la dejó instalarse sola, se ofrece apenas se vuelva a la app; si no se aceptó, más tarde.
        apk = null
        proximoIntentoApp = if (callada) 0 else SystemClock.elapsedRealtime() + REINTENTO_APP_MS
    }

    fun mensajeVisto() {
        mensaje = null
    }

    fun novedadesVistas() {
        novedades = emptyList()
    }

    fun alternarFavorito(id: String) {
        favoritos = if (id in favoritos) favoritos - id else favoritos + id
        preferencias.edit().putStringSet(FAVORITOS, favoritos).apply()
    }

    fun marcar(lista: String, cancion: String) {
        marcador = "$lista/$cancion"
        preferencias.edit().putString(MARCADOR, marcador).apply()
    }

    fun cambiarTema(nuevo: Tema) {
        tema = nuevo
        preferencias.edit().putString(TEMA, nuevo.name).apply()
    }

    fun cambiarTamano(diferencia: Int) {
        tamano = (tamano + diferencia).coerceIn(TAMANO_MINIMO, TAMANO_MAXIMO)
        preferencias.edit().putInt(TAMANO, tamano).apply()
    }

    companion object {
        const val TAMANO_MINIMO = 70
        const val TAMANO_MAXIMO = 250
        const val PASO_TAMANO = 10
        private const val REINTENTO_APP_MS = 10 * 60_000L
        private const val TEMA = "tema"
        // Estos nombres y los ids de las canciones no pueden cambiar: se perderían los favoritos y el marcador.
        private const val MARCADOR = "marcador"
        private const val FAVORITOS = "favoritos"
        private const val TAMANO = "tamano"
    }
}
