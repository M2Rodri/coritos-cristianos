package com.m2rodri.coritos

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val modelo: CoritosViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Descarga.vigilar(this)
        if (savedInstanceState == null) alTocarAviso(intent)
        setContent {
            val oscuro = modelo.tema.esOscuro()
            LaunchedEffect(oscuro) { pintarBarras(oscuro) }
            TemaCoritos(oscuro) { AppCoritos(modelo) }
        }
        lifecycleScope.launch {
            // Para avisar cuando la descarga termina con la app cerrada. Se pide una sola vez, cuando hace falta.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@launch
            modelo.versionNueva.first { it != null }
            val permiso = Manifest.permission.POST_NOTIFICATIONS
            val pedido = getPreferences(MODE_PRIVATE)
            if (checkSelfPermission(permiso) != PackageManager.PERMISSION_GRANTED && !pedido.getBoolean(permiso, false)) {
                pedido.edit().putBoolean(permiso, true).apply()
                requestPermissions(arrayOf(permiso), 0)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Descarga.porConfirmar.filterNotNull().collect { confirmar ->
                    Descarga.porConfirmar.value = null
                    try {
                        startActivity(confirmar)
                    } catch (e: RuntimeException) {
                        Log.w("Actualizador", "No se pudo abrir la confirmación", e)
                        Descarga.noSeInstalo("No se pudo abrir la pantalla de Android para instalar.")
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    modelo.actualizar()
                    // Con una parte al azar, para que miles de celulares no pregunten todos a la vez.
                    delay(BuildConfig.PAUSA_MS + Random.nextLong(BuildConfig.PAUSA_MS / 3))
                }
            }
        }
    }

    /** Elige íconos blancos o negros para la hora y la batería, según el tema. */
    private fun pintarBarras(oscuro: Boolean) = enableEdgeToEdge(
        SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { oscuro },
        // Los celulares de antes de Android 8 no tienen íconos negros abajo: necesitan un fondo gris.
        SystemBarStyle.auto(Color.TRANSPARENT, Color.argb(0x80, 0x1B, 0x1B, 0x1B)) { oscuro },
    )

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        alTocarAviso(intent)
    }

    /** Si se entró tocando "lista para instalar", se instala sin preguntar otra vez. */
    private fun alTocarAviso(intent: Intent) {
        if (!intent.getBooleanExtra(INSTALAR, false)) return
        lifecycleScope.launch {
            modelo.versionNueva.first { it is EstadoVersion.Lista }
            modelo.confirmarApp()
        }
    }

    override fun onStart() {
        super.onStart()
        Descarga.appALaVista = true
        // Lo que decía ya se ve en la app.
        quitarAviso(this)
    }

    override fun onStop() {
        super.onStop()
        Descarga.appALaVista = false
        // Si solo se apagó la pantalla, puede estar en medio de un corito: se espera.
        val pantallaPrendida = getSystemService(PowerManager::class.java).isInteractive
        if (pantallaPrendida && !isChangingConfigurations) modelo.alSalir()
    }

    companion object {
        const val INSTALAR = "instalar"
    }
}
