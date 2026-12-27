package com.m2rodri.coritos

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
    private var trabajo: Job? = null

    /** `null` mientras se cargan las canciones. */
    var cancionero by mutableStateOf<Cancionero?>(null)
        private set

    /** Canciones recién llegadas de internet que todavía no se avisaron, por lista. */
    var novedades by mutableStateOf<List<Coleccion>>(emptyList())
        private set

    var favoritos by mutableStateOf(preferencias.getStringSet(FAVORITOS, null).orEmpty().toSet())
        private set

    /** Tamaño de la letra, en porcentaje. */
    var tamano by mutableIntStateOf(preferencias.getInt(TAMANO, 100))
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
            ?: withContext(Dispatchers.IO) { repositorio.cargar() }.also { cancionero = it }
        val resultado = withContext(Dispatchers.IO) { repositorio.buscarActualizacion(actual) }
        if (resultado is Resultado.Nuevo) {
            novedades = novedades + resultado.cancionero.nuevasDesde(actual)
            cancionero = resultado.cancionero
        }
        return resultado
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

    fun cambiarTamano(diferencia: Int) {
        tamano = (tamano + diferencia).coerceIn(TAMANO_MINIMO, TAMANO_MAXIMO)
        preferencias.edit().putInt(TAMANO, tamano).apply()
    }

    companion object {
        const val TAMANO_MINIMO = 70
        const val TAMANO_MAXIMO = 250
        const val PASO_TAMANO = 10
        private const val FAVORITOS = "favoritos"
        private const val TAMANO = "tamano"
    }
}
