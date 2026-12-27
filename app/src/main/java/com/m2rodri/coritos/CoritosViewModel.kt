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

/** Dirección de donde se bajan las canciones. Los tests la cambian por un servidor local. */
var urlCoritos: String = BuildConfig.URL_CORITOS

class CoritosViewModel(app: Application) : AndroidViewModel(app) {
    private val preferencias = app.getSharedPreferences("coritos", Context.MODE_PRIVATE)
    private val repositorio = Repositorio(app.filesDir, urlCoritos) {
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

    /** Carga las canciones la primera vez y busca nuevas. Se llama cada vez que se abre la app. */
    fun actualizar() {
        if (trabajo?.isActive == true) return
        trabajo = viewModelScope.launch {
            val actual = cancionero
                ?: withContext(Dispatchers.IO) { repositorio.cargar() }.also { cancionero = it }
            val nuevo = withContext(Dispatchers.IO) { repositorio.buscarActualizacion(actual) } ?: return@launch
            novedades = novedades + nuevo.nuevasDesde(actual)
            cancionero = nuevo
        }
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
