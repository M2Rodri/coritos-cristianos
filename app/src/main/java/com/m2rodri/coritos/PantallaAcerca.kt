package com.m2rodri.coritos

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PantallaAcerca(cancionero: Cancionero, alVolver: () -> Unit, menu: @Composable () -> Unit) {
    Marco(titulo = "Acerca de la app", alVolver = alVolver, barraInferior = menu) { margen ->
        Column(
            Modifier.padding(margen).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconoApp(104.dp, Modifier.padding(top = 28.dp, bottom = 16.dp))
            Text(
                stringResource(R.string.app_name),
                Modifier.semantics { heading() },
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Versión ${BuildConfig.VERSION_NAME}",
                Modifier.padding(top = 4.dp, bottom = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            cancionero.presentacion.ifEmpty { listOf(Ficha(null, cancionero.acerca, centrada = false)) }.forEach { Tarjeta(it) }
        }
    }
}

/** El icono de la app, como se ve en el inicio del celular. */
@Composable
fun IconoApp(lado: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(lado).clip(RoundedCornerShape(23)), contentAlignment = Alignment.Center) {
        // De los 108 puntos que mide cada capa, Android muestra los 72 del medio.
        for (capa in listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground)) {
            Image(painterResource(capa), null, Modifier.requiredSize(lado * 1.5f))
        }
    }
}

@Composable
private fun Tarjeta(ficha: Ficha) {
    Column(Modifier.fillMaxWidth()) {
        ficha.titulo?.let { Seccion(it) }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(
                start = 20.dp,
                end = 20.dp,
                top = if (ficha.titulo == null) 20.dp else 0.dp,
            ),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ficha.texto.forEach { parrafo ->
                    Text(
                        conEstilo(parrafo),
                        Modifier.fillMaxWidth(),
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                        textAlign = if (ficha.centrada) TextAlign.Center else TextAlign.Start,
                    )
                }
            }
        }
    }
}
