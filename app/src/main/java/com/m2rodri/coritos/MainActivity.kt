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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { TemaCoritos { AppCoritos(modelo) } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    modelo.actualizar()
                    delay(PAUSA_MS)
                }
            }
        }
    }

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
