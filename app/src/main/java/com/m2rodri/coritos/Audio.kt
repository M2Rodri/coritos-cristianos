package com.m2rodri.coritos

import android.media.MediaPlayer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner

private enum class Sonido { PARADO, CARGANDO, SONANDO, FALLO }

/** Toca una grabación desde internet. */
private class Reproductor(private val url: String) {
    var estado by mutableStateOf(Sonido.PARADO)
        private set
    private var tocador: MediaPlayer? = null

    fun alternar() {
        val listo = tocador
        when {
            estado == Sonido.SONANDO -> pausar()
            estado == Sonido.CARGANDO -> soltar()
            listo != null -> {
                listo.start()
                estado = Sonido.SONANDO
            }
            else -> cargar()
        }
    }

    private fun cargar() {
        estado = Sonido.CARGANDO
        val nuevo = MediaPlayer()
        tocador = nuevo
        nuevo.setOnPreparedListener {
            it.start()
            estado = Sonido.SONANDO
        }
        nuevo.setOnCompletionListener { estado = Sonido.PARADO }
        nuevo.setOnErrorListener { _, tipo, detalle ->
            fallar("$tipo, $detalle")
            true
        }
        runCatching {
            nuevo.setDataSource(url)
            nuevo.prepareAsync()
        }.onFailure { fallar(it.toString()) }
    }

    private fun fallar(causa: String) {
        anotar("Audio: no se pudo reproducir $url: $causa")
        soltar()
        estado = Sonido.FALLO
    }

    /** Al salir de la app. Si todavía estaba cargando, no empieza a sonar después. */
    fun pausar() {
        when (estado) {
            Sonido.SONANDO -> {
                tocador?.pause()
                estado = Sonido.PARADO
            }
            Sonido.CARGANDO -> soltar()
            else -> Unit
        }
    }

    fun soltar() {
        tocador?.release()
        tocador = null
        estado = Sonido.PARADO
    }
}

/** El botón para escuchar la grabación de [url], que se detiene al pasar a otra canción o salir de la app. */
@Composable
fun BarraAudio(url: String?) {
    val reproductor = remember(url) { url?.let(::Reproductor) }
    val vista = LocalView.current
    DisposableEffect(reproductor) {
        val ciclo = vista.findViewTreeLifecycleOwner()?.lifecycle
        val alSalir = LifecycleEventObserver { _, evento -> if (evento == Lifecycle.Event.ON_STOP) reproductor?.pausar() }
        ciclo?.addObserver(alSalir)
        onDispose {
            ciclo?.removeObserver(alSalir)
            reproductor?.soltar()
        }
    }
    val sonando = reproductor?.estado == Sonido.SONANDO
    val texto = when (reproductor?.estado) {
        null -> "Audio no disponible"
        Sonido.PARADO -> "Escuchar"
        Sonido.CARGANDO -> "Cargando el audio…"
        Sonido.SONANDO -> "Pausar"
        Sonido.FALLO -> "No se pudo reproducir. Revisa tu conexión a internet."
    }
    val colores = MaterialTheme.colorScheme
    Surface(
        onClick = { reproductor?.alternar() },
        enabled = reproductor != null,
        shape = CircleShape,
        color = Color.Transparent,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = if (reproductor == null) colores.surfaceContainerHighest else colores.primary) {
                Icon(
                    painterResource(if (sonando) R.drawable.ic_pausa else R.drawable.ic_reproducir),
                    null,
                    Modifier.padding(6.dp).size(24.dp),
                )
            }
            Text(
                texto,
                Modifier.padding(start = 14.dp, end = 16.dp),
                color = colores.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
