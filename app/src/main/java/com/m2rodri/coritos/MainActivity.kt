package com.m2rodri.coritos

import android.graphics.Color
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val modelo: CoritosViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val oscuro = modelo.tema.esOscuro()
            TemaCoritos(oscuro) {
                AppCoritos(modelo) { barraSuperiorOscura -> pintarBarras(barraSuperiorOscura || oscuro, oscuro) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    modelo.actualizar()
                    delay(PAUSA_MS)
                }
            }
        }
    }

    /** Elige íconos blancos o negros para la hora y la batería, según lo que tengan detrás. */
    private fun pintarBarras(arribaOscura: Boolean, abajoOscura: Boolean) = enableEdgeToEdge(
        SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { arribaOscura },
        // Los celulares de antes de Android 8 no tienen íconos negros abajo: necesitan un fondo gris.
        SystemBarStyle.auto(Color.TRANSPARENT, Color.argb(0x80, 0x1B, 0x1B, 0x1B)) { abajoOscura },
    )

    override fun onStop() {
        super.onStop()
        // Si solo se apagó la pantalla, puede estar en medio de un corito: se espera.
        val pantallaPrendida = getSystemService(PowerManager::class.java).isInteractive
        if (pantallaPrendida && !isChangingConfigurations) modelo.alSalir()
    }

    private companion object {
        /** Cada cuánto se buscan coritos nuevos con la app a la vista. Cada consulta gasta menos de 2 KB. */
        const val PAUSA_MS = 20_000L
    }
}
