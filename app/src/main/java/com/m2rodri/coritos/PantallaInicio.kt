package com.m2rodri.coritos

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AZUL = Color(0xFF3B55B8)
private val AZUL_NOCHE = Color(0xFF1B2560)
private val DORADO = Color(0xFFB97A1E)
private val GRANATE = Color(0xFFB23A55)

/** [recientes] son los últimos coritos cantados, del más nuevo al más viejo. */
@Composable
fun PantallaInicio(
    colecciones: List<Coleccion>,
    favoritas: Coleccion,
    recientes: List<Cancion>,
    tema: Tema,
    alCambiarTema: (Tema) -> Unit,
    alBuscar: () -> Unit,
    alElegir: (Coleccion) -> Unit,
    alAbrir: (Cancion) -> Unit,
    alAbrirAcerca: () -> Unit,
) {
    var tecladoAbierto by rememberSaveable { mutableStateOf(false) }
    val numerada = colecciones.firstOrNull { it.numerada }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Box {
            Fondo(Modifier.matchParentSize().padding(bottom = ALTO_BUSCADOR / 2))
            Column(Modifier.statusBarsPadding()) {
                Encabezado(colecciones.sumOf { it.total }, tema, alCambiarTema)
                Spacer(Modifier.height(24.dp))
                BotonBuscar(alBuscar, alAbrirTeclado = if (numerada == null) null else ({ tecladoAbierto = true }))
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            colecciones.forEach {
                val esAlbumes = it.albumes != null
                Tarjeta(
                    it,
                    icono = if (esAlbumes) R.drawable.ic_album else R.drawable.ic_libro,
                    color = if (esAlbumes) DORADO else AZUL,
                ) { alElegir(it) }
            }
            Tarjeta(favoritas, R.drawable.ic_favorito_borde, GRANATE) { alElegir(favoritas) }
        }
        if (recientes.isNotEmpty()) {
            Text(
                "Últimos que cantaste",
                Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp).semantics { heading() },
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            recientes.forEach { Fila(it) { alAbrir(it) } }
        }
        TextButton(alAbrirAcerca, Modifier.align(Alignment.CenterHorizontally).padding(8.dp)) { Text("Acerca de") }
    }

    if (tecladoAbierto && numerada != null) {
        TecladoNumerico(numerada, alCerrar = { tecladoAbierto = false }) {
            tecladoAbierto = false
            alAbrir(it)
        }
    }
}

private val ALTO_BUSCADOR = 56.dp

@Composable
private fun Fondo(modifier: Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(Brush.verticalGradient(listOf(AZUL, AZUL_NOCHE))),
    ) {
        Icon(
            painterResource(R.drawable.hojas),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomEnd).size(150.dp),
            tint = Color.White.copy(alpha = 0.1f),
        )
    }
}

@Composable
private fun Encabezado(total: Int, tema: Tema, alCambiarTema: (Tema) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // El dibujo del ícono de la app trae un margen alrededor, que aquí sobra.
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(64.dp).scale(1.9f))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                stringResource(R.string.app_name),
                Modifier.semantics { heading() },
                color = Color.White,
                fontFamily = FontFamily.Serif,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 28.sp,
            )
            Text("$total coritos para cantar", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
        }
        BotonTema(tema, alCambiarTema)
    }
}

@Composable
private fun BotonTema(tema: Tema, alCambiar: (Tema) -> Unit) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton({ abierto = true }) {
            Icon(
                painterResource(if (tema.esOscuro()) R.drawable.ic_luna else R.drawable.ic_sol),
                "Tema blanco u oscuro",
                tint = Color.White,
            )
        }
        DropdownMenu(abierto, onDismissRequest = { abierto = false }) {
            Tema.entries.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(opcion.nombre) },
                    leadingIcon = { RadioButton(selected = opcion == tema, onClick = null) },
                    onClick = {
                        abierto = false
                        alCambiar(opcion)
                    },
                )
            }
        }
    }
}

@Composable
private fun BotonBuscar(alBuscar: () -> Unit, alAbrirTeclado: (() -> Unit)?) {
    Surface(
        onClick = alBuscar,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceBright,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(ALTO_BUSCADOR),
    ) {
        Row(Modifier.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val tenue = MaterialTheme.colorScheme.onSurfaceVariant
            Icon(painterResource(R.drawable.ic_buscar), null, tint = tenue)
            Text(
                "Buscar en todos los coritos",
                Modifier.weight(1f).padding(start = 12.dp),
                color = tenue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            alAbrirTeclado?.let {
                IconButton(it) { Icon(painterResource(R.drawable.ic_teclado), "Ir a un número", tint = tenue) }
            }
        }
    }
}

@Composable
private fun Tarjeta(coleccion: Coleccion, @DrawableRes icono: Int, color: Color, alTocar: () -> Unit) {
    Surface(
        onClick = alTocar,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).background(color, RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(icono), null, Modifier.size(28.dp), tint = Color.White) }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(coleccion.nombre, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                coleccion.detalle?.let {
                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
            }
            Text(
                coleccion.total.toString(),
                Modifier.padding(end = 6.dp),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
