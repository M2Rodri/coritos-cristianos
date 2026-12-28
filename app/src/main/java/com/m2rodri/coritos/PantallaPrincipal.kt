package com.m2rodri.coritos

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Una sección del menú de abajo. [iconoLleno] es el que se ve cuando se está en ella. */
data class Pestana(val coleccion: Coleccion, @DrawableRes val icono: Int, @DrawableRes val iconoLleno: Int)

/** El dibujo que llegó con los coritos, o `null` si está mal escrito. */
private fun Icono.vector(elegida: Boolean): ImageVector? = runCatching {
    val negro = SolidColor(Color.Black)
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes(if (elegida) lleno else dibujo),
            pathFillType = PathFillType.EvenOdd,
            fill = if (elegida) negro else null,
            stroke = negro,
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}.getOrNull()

/** El menú de abajo, con la sección [actual] marcada, si se está en alguna. */
@Composable
fun MenuInferior(pestanas: List<Pestana>, actual: Pestana?, alElegir: (Pestana) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        pestanas.forEach { pestana ->
            val elegida = pestana.coleccion.id == actual?.coleccion?.id
            NavigationBarItem(
                selected = elegida,
                onClick = { alElegir(pestana) },
                icon = {
                    val propio = remember(pestana.coleccion.icono, elegida) { pestana.coleccion.icono?.vector(elegida) }
                    if (propio != null) {
                        Icon(propio, null)
                    } else {
                        Icon(painterResource(if (elegida) pestana.iconoLleno else pestana.icono), null)
                    }
                },
                label = {
                    Text(
                        pestana.coleccion.nombre,
                        fontWeight = if (elegida) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                // Bien marcado, para saber de un vistazo en qué sección se está.
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

/** Título, menú de abajo y, en el medio, el [contenido] de la pestaña [actual]. */
@Composable
fun PantallaPrincipal(
    actual: Pestana,
    /** Cuántas canciones tiene lo que se está viendo. */
    cuantas: String,
    menu: @Composable () -> Unit,
    alAbrirAjustes: () -> Unit,
    /** Va debajo del título, por ejemplo cuando hay una versión nueva de la app. */
    aviso: @Composable () -> Unit,
    contenido: @Composable () -> Unit,
) {
    Scaffold(
        bottomBar = menu,
    ) { margen ->
        Column(Modifier.padding(margen).consumeWindowInsets(margen).fillMaxSize()) {
            Row(
                Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        actual.coleccion.titulo,
                        Modifier.semantics { heading() },
                        fontFamily = FontFamily.Serif,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 34.sp,
                    )
                    Text(
                        cuantas,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                }
                IconButton(alAbrirAjustes) {
                    Icon(
                        painterResource(R.drawable.ic_ajustes),
                        "Ajustes",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            aviso()
            contenido()
        }
    }
}
