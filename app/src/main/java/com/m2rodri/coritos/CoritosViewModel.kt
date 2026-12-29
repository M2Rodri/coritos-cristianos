package com.m2rodri.coritos

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** De dónde se bajan las canciones. Los tests lo cambian por un servidor local. */
var fuente = Fuente(
    BuildConfig.URL_RAMAS,
    BuildConfig.URL_CORITOS,
    BuildConfig.URL_RESPALDO,
    leerLlave(BuildConfig.LLAVE_CORITOS),
)

class CoritosViewModel(app: Application) : AndroidViewModel(app) {
    private val preferencias = app.getSharedPreferences("coritos", Context.MODE_PRIVATE)
    private val repositorio = Repositorio(app.filesDir, fuente, ::anotar) {
        app.assets.open("coritos.json").use { it.readBytes().decodeToString() }
    }
    private val actualizador = Actualizador(app)
    private var trabajo: Job? = null
    private var espera: Job? = null
    /** Ya se le preguntó y tocó "Actualizar ahora": si no se pudo instalar, el botón sigue en la pantalla. */
    private var aceptada = false

    /** `null` mientras se cargan las canciones. */
    var cancionero by mutableStateOf<Cancionero?>(null)
        private set

    var tema by mutableStateOf(Tema.entries.find { it.name == preferencias.getString(TEMA, null) } ?: Tema.CLARO)
        private set

    /** Dónde se quedó la persona: la lista y la última canción que abrió, como "<lista>/<canción>". */
    var marcador by mutableStateOf(preferencias.getString(MARCADOR, null))
        private set

    /** El id de la última [Bienvenida] que se cerró. */
    private var bienvenidaVista by mutableStateOf(preferencias.getString(BIENVENIDA, null))

    /** El mensaje para mostrar antes que nada, si todavía no se vio. */
    val bienvenida get() = cancionero?.bienvenida?.takeIf { it.id != bienvenidaVista }

    /** Canciones recién llegadas de internet que todavía no se avisaron, por lista. */
    var novedades by mutableStateOf<List<Coleccion>>(emptyList())
        private set

    var favoritos by mutableStateOf(preferencias.getStringSet(FAVORITOS, null).orEmpty().toSet())
        private set

    /** Tamaño de la letra, en porcentaje. */
    var tamano by mutableIntStateOf(preferencias.getInt(TAMANO, 100))
        private set

    /** Cómo va la versión nueva de la app, o `null` si no hay. */
    val versionNueva = Descarga.estado

    /** Versión nueva, ya descargada, por la que hay que preguntar: "Actualizar ahora" o "Más tarde". */
    var appPorConfirmar by mutableStateOf<VersionApp?>(null)
        private set

    /** La app se cerró por un error la última vez, y hay que ofrecer enviar el registro. */
    var huboCierre by mutableStateOf(registro(app).cierrePendiente)
        private set

    /** `true` mientras gira el círculo de refrescar. */
    var refrescando by mutableStateOf(false)
        private set

    /** Respuesta corta a quien deslizó para refrescar, hasta que se muestra. */
    var mensaje by mutableStateOf<String?>(null)
        private set

    init {
        val anterior = preferencias.getInt(VERSION, 0)
        if (anterior in 1 until BuildConfig.VERSION_CODE) mensaje = "La app se actualizó a la versión ${BuildConfig.VERSION_NAME}"
        if (anterior != BuildConfig.VERSION_CODE) {
            preferencias.edit().putInt(VERSION, BuildConfig.VERSION_CODE).apply()
            // Ya no hace falta el APK que se acaba de instalar.
            actualizador.carpeta.deleteRecursively()
        }
    }

    /** Carga las canciones la primera vez y busca nuevas. Se repite sola mientras la app está a la vista. */
    fun actualizar() {
        if (trabajo?.isActive == true) return
        trabajo = viewModelScope.launch { if (tocaConsultar()) buscar() else prepararApp() }
    }

    /** Busca canciones nuevas porque la persona lo pidió, y le dice qué pasó. */
    fun refrescar() {
        if (refrescando) return
        refrescando = true
        val anterior = trabajo
        trabajo = viewModelScope.launch {
            anterior?.join()
            // La búsqueda automática pudo encontrarlas un instante antes: por eso se miran las novedades.
            val resultado = buscar(alInstante = true)
            mensaje = when {
                novedades.isNotEmpty() -> "Llegaron coritos nuevos"
                resultado is Resultado.Nuevo -> "Coritos actualizados"
                resultado is Resultado.SinCambios && hayVersionNueva() -> "Nueva versión disponible"
                resultado is Resultado.SinCambios -> "La aplicación está actualizada"
                else -> "Sin conexión a internet"
            }
            refrescando = false
        }
    }

    /** Carga las canciones si hace falta. Es `false` si se consultó hace muy poco, por ejemplo al salir y volver a entrar. */
    private suspend fun tocaConsultar(): Boolean {
        cargadas()
        val hace = System.currentTimeMillis() - preferencias.getLong(CONSULTA, 0)
        return hace !in 0 until BuildConfig.MINIMO_ENTRE_CONSULTAS_MS
    }

    private suspend fun cargadas(): Cancionero =
        cancionero ?: withContext(Dispatchers.IO) { repositorio.cargar() }.also(::mostrar)

    private suspend fun buscar(alInstante: Boolean = false): Resultado {
        val actual = cargadas()
        val resultado = withContext(Dispatchers.IO) { repositorio.buscarActualizacion(actual, alInstante) }
        if (resultado !is Resultado.SinInternet) {
            preferencias.edit().putLong(CONSULTA, System.currentTimeMillis()).apply()
        }
        if (resultado is Resultado.Nuevo) {
            anotar("Coritos: llegó la versión ${resultado.cancionero.version}")
            novedades = novedades + resultado.cancionero.nuevasDesde(actual)
            mostrar(resultado.cancionero)
        }
        prepararApp()
        return resultado
    }

    private fun mostrar(nuevo: Cancionero) {
        cancionero = nuevo
        viewModelScope.launch(Dispatchers.Default) { nuevo.prepararBusqueda() }
    }

    private fun hayVersionNueva() = (cancionero?.app?.codigo ?: 0) > BuildConfig.VERSION_CODE

    /** Si hay una versión nueva de la app, la baja sin interrumpir; si ya está bajada, la ofrece. */
    private suspend fun prepararApp() {
        val version = cancionero?.app ?: return
        if (!hayVersionNueva()) return
        val estado = versionNueva.value
        if (estado !is EstadoVersion.Lista || estado.version != version) {
            if (withContext(Dispatchers.IO) { apkBajado(version, actualizador.carpeta) } == null) {
                Descarga.empezar(getApplication(), version)
                return
            }
            val enCurso = actualizador.enCurso()
            versionNueva.value = EstadoVersion.Lista(version, instalando = enCurso)
            if (enCurso) esperarRespuesta()
        }
        if (!aceptada && !actualizador.pospuesta(version) && !actualizador.enCurso()) appPorConfirmar = version
    }

    fun porcentajeInstalado(): Int? = actualizador.porcentaje()

    /** Instala ya la versión descargada, porque la persona lo pidió. */
    fun confirmarApp() {
        aceptada = true
        appPorConfirmar = null
        val lista = versionNueva.value as? EstadoVersion.Lista ?: return
        if (lista.instalando) return
        anotar("Actualización: tocó actualizar")
        versionNueva.value = lista.copy(instalando = true, problema = null)
        instalarApp(lista.version)
        esperarRespuesta()
    }

    private fun esperarRespuesta() {
        espera?.cancel()
        espera = viewModelScope.launch {
            delay(ESPERA_MS)
            if ((versionNueva.value as? EstadoVersion.Lista)?.instalando == true) {
                anotar("Actualización: Android no contestó")
                Descarga.noSeInstalo("Android todavía no contestó.")
            }
        }
    }

    /** "Más tarde": se vuelve a preguntar al día siguiente. Mientras, puede actualizar con el botón de la pantalla. */
    fun posponerApp() {
        appPorConfirmar?.let(actualizador::posponer)
        appPorConfirmar = null
        anotar("Actualización: eligió más tarde")
    }

    private fun instalarApp(version: VersionApp) {
        val apk = File(actualizador.carpeta, "app-${version.codigo}.apk")
        try {
            actualizador.instalar(apk, version)
        } catch (e: Exception) {
            anotar("Actualización: no se pudo pedir la instalación\n${e.stackTraceToString()}")
            // Si se borró el archivo, se baja otra vez.
            if (!apk.exists()) versionNueva.value = null else Descarga.noSeInstalo("No se pudo preparar la instalación. ($e)")
        }
    }

    fun cierreVisto() {
        huboCierre = false
        registro(getApplication()).cierrePendiente = false
    }

    fun mensajeVisto() {
        mensaje = null
    }

    fun cerrarBienvenida(vista: Bienvenida) {
        bienvenidaVista = vista.id
        preferencias.edit().putString(BIENVENIDA, vista.id).apply()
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
        /** Cuánto se espera antes de ofrecer otra salida. Play Protect puede tardar más de un minuto en revisar. */
        private const val ESPERA_MS = 4 * 60_000L
        private const val TEMA = "tema"
        private const val VERSION = "version"
        private const val CONSULTA = "consulta"
        private const val BIENVENIDA = "bienvenida"
        // Estos nombres y los ids de las canciones no pueden cambiar: se perderían los favoritos y el marcador.
        private const val MARCADOR = "marcador"
        private const val FAVORITOS = "favoritos"
        private const val TAMANO = "tamano"
    }
}
