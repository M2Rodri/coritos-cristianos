package com.m2rodri.coritos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private const val INICIO = "inicio"
private const val ACERCA = "acerca"
private const val LISTA = "lista/"
private const val CANCION = "cancion/"
private const val FAVORITOS = "favoritos"

@Composable
fun AppCoritos(modelo: CoritosViewModel) {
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
        estados.removeState(cerrada)
    }

    BackHandler(enabled = pila.size > 1) { volver() }

    Surface {
        if (cancionero == null) return@Surface
        val favoritas = Coleccion(FAVORITOS, "Favoritos", cancionero.canciones.filter { it.id in modelo.favoritos })
        fun coleccion(origen: String) =
            if (origen == FAVORITOS) favoritas else cancionero.listas.firstOrNull { it.id == origen }

        val pantalla = pila.last()
        // Al pasar a la canción siguiente la pantalla es la misma: solo cambia el id.
        val clave = if (pantalla.startsWith(CANCION)) CANCION else pantalla
        estados.SaveableStateProvider(clave) {
            when {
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
                        PantallaLista(Coleccion("", ""), "Este corito ya no está.", ::volver) {}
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
                        )
                    }
                }

                else -> PantallaInicio(
                    colecciones = cancionero.colecciones + favoritas,
                    alElegir = { abrir(LISTA + it.id) },
                    alAbrirAcerca = { abrir(ACERCA) },
                )
            }
        }
    }

    if (modelo.novedades.isNotEmpty()) AvisoNovedades(modelo.novedades, modelo::novedadesVistas)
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
