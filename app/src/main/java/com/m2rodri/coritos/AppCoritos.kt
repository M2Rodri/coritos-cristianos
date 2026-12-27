package com.m2rodri.coritos

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private const val INICIO = "inicio"
private const val ACERCA = "acerca"
private const val BUSCAR = "buscar"
private const val LISTA = "lista/"
private const val CANCION = "cancion/"
private const val FAVORITOS = "favoritos"

/** Al pasar a la canción siguiente la pantalla es la misma: solo cambia el id. */
private fun claveEstado(pantalla: String) = if (pantalla.startsWith(CANCION)) CANCION else pantalla

@Composable
fun AppCoritos(modelo: CoritosViewModel, alPintarBarras: (barraSuperiorOscura: Boolean) -> Unit) {
    val cancionero = modelo.cancionero
    // Pantallas abiertas, de la primera a la actual: "inicio", "lista/<origen>", "cancion/<origen>/<id>"...
    var pila by rememberSaveable { mutableStateOf(listOf(INICIO)) }
    val estados = rememberSaveableStateHolder()

    fun abrir(pantalla: String) {
        pila = pila + pantalla
    }

    fun volver() {
        val cerrada = pila.last()
        pila = pila.dropLast(1)
        // Así, al entrar de nuevo, la lista empieza desde arriba.
        estados.removeState(claveEstado(cerrada))
    }

    val enInicio = pila.last() == INICIO
    val temaOscuro = modelo.tema.esOscuro()
    LaunchedEffect(enInicio, temaOscuro) { alPintarBarras(enInicio) }

    BackHandler(enabled = pila.size > 1) { volver() }

    Surface {
        if (cancionero == null) return@Surface
        Refrescable(modelo) {
            val favoritas = Coleccion(
                FAVORITOS,
                "Favoritos",
                cancionero.canciones.filter { it.id in modelo.favoritos },
                "Los que marcaste con el corazón",
            )
            fun coleccion(origen: String) =
                if (origen == FAVORITOS) favoritas else cancionero.listas.firstOrNull { it.id == origen }

            fun abrirCancion(cancion: Cancion) = abrir("$CANCION${cancionero.listaDe(cancion).id}/${cancion.id}")

            val pantalla = pila.last()
            estados.SaveableStateProvider(claveEstado(pantalla)) {
                when {
                    pantalla == BUSCAR -> PantallaLista(
                        coleccion = cancionero.todas,
                        avisoVacio = "",
                        alVolver = ::volver,
                        paraBuscar = true,
                        alElegir = ::abrirCancion,
                    )

                    pantalla == ACERCA -> PantallaAcerca(cancionero, ::volver)

                    pantalla.startsWith(LISTA) -> {
                        val origen = pantalla.removePrefix(LISTA)
                        val lista = coleccion(origen) ?: Coleccion(origen, "")
                        if (lista.albumes != null) {
                            PantallaAlbumes(lista, ::volver) { abrir(LISTA + it.id) }
                        } else PantallaLista(
                            coleccion = lista,
                            avisoVacio = if (origen == FAVORITOS) {
                                "Toca el corazón de un corito para guardarlo aquí."
                            } else {
                                "Todavía no hay coritos en esta sección. Cuando se agreguen, aparecerán aquí solos."
                            },
                            alVolver = ::volver,
                            alElegir = { abrir("$CANCION$origen/${it.id}") },
                        )
                    }

                    pantalla.startsWith(CANCION) -> {
                        val (origen, id) = pantalla.removePrefix(CANCION).split('/', limit = 2)
                        val cancion = cancionero.canciones.firstOrNull { it.id == id }
                        if (cancion == null) {
                            PantallaLista(Coleccion("", ""), "Este corito ya no está.", ::volver, alElegir = {})
                        } else {
                            PantallaCancion(
                                cancion = cancion,
                                coleccion = coleccion(origen) ?: favoritas,
                                esFavorita = id in modelo.favoritos,
                                tamano = modelo.tamano,
                                alVolver = ::volver,
                                alIrA = { pila = pila.dropLast(1) + "$CANCION$origen/${it.id}" },
                                alAlternarFavorito = { modelo.alternarFavorito(id) },
                                alCambiarTamano = modelo::cambiarTamano,
                                alCantar = { modelo.cantar(id) },
                            )
                        }
                    }

                    else -> PantallaInicio(
                        colecciones = cancionero.colecciones,
                        favoritas = favoritas,
                        recientes = modelo.recientes.mapNotNull { id -> cancionero.canciones.find { it.id == id } },
                        tema = modelo.tema,
                        alCambiarTema = modelo::cambiarTema,
                        alBuscar = { abrir(BUSCAR) },
                        alElegir = { abrir(LISTA + it.id) },
                        alAbrir = ::abrirCancion,
                        alAbrirAcerca = { abrir(ACERCA) },
                    )
                }
            }
        }
    }

    // Los avisos esperan a que se salga de la letra, para no taparla mientras se canta.
    if (!pila.last().startsWith(CANCION)) {
        val app = modelo.appPorConfirmar
        if (modelo.novedades.isNotEmpty()) {
            AvisoNovedades(modelo.novedades, modelo::novedadesVistas)
        } else if (app != null) {
            AvisoApp(app, alActualizar = modelo::confirmarApp, alPosponer = modelo::posponerApp)
        }
    }
}

/** Permite deslizar hacia abajo, en cualquier pantalla, para buscar coritos nuevos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Refrescable(modelo: CoritosViewModel, contenido: @Composable BoxScope.() -> Unit) {
    val contexto = LocalContext.current
    val estado = rememberPullToRefreshState()
    LaunchedEffect(modelo.mensaje) {
        modelo.mensaje?.let {
            Toast.makeText(contexto, it, Toast.LENGTH_SHORT).show()
            modelo.mensajeVisto()
        }
    }
    PullToRefreshBox(
        isRefreshing = modelo.refrescando,
        onRefresh = modelo::refrescar,
        state = estado,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = estado,
                isRefreshing = modelo.refrescando,
                // Debajo de la barra del título.
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp),
            )
        },
        content = contenido,
    )
}

@Composable
private fun AvisoApp(app: VersionApp, alActualizar: () -> Unit, alPosponer: () -> Unit) {
    AlertDialog(
        onDismissRequest = alPosponer,
        confirmButton = { TextButton(alActualizar) { Text("Actualizar") } },
        dismissButton = { TextButton(alPosponer) { Text("Después") } },
        title = { Text("Hay una versión nueva de la app") },
        text = {
            Text(
                "Ya está descargada la versión ${app.nombre}. Toca Actualizar y luego acepta lo que pregunte Android. " +
                    "Tus favoritos no se pierden.",
            )
        },
    )
}

@Composable
private fun AvisoNovedades(nuevas: List<Coleccion>, alCerrar: () -> Unit) {
    val total = nuevas.sumOf { it.canciones.size }
    AlertDialog(
        onDismissRequest = alCerrar,
        confirmButton = { TextButton(alCerrar) { Text("Entendido") } },
        title = {
            Text(if (total == 1) "Se agregó 1 corito" else "Se agregaron $total coritos")
        },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                nuevas.forEach { lista ->
                    Text(lista.nombre, Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold)
                    lista.canciones.forEach { Text("• ${it.titulo}") }
                }
            }
        },
    )
}
