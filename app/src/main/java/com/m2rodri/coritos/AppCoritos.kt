package com.m2rodri.coritos

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

private const val AJUSTES = "ajustes"
private const val ACERCA = "acerca"
private const val REGISTRO = "registro"
private const val PESTANA = "pestana/"
private const val LISTA = "lista/"
private const val CANCION = "cancion/"
private const val FAVORITOS = "favoritos"

/** Al pasar a la canción siguiente la pantalla es la misma: solo cambia el id. */
private fun claveEstado(pantalla: String) = if (pantalla.startsWith(CANCION)) CANCION else pantalla

@Composable
fun AppCoritos(modelo: CoritosViewModel) {
    val cancionero = modelo.cancionero
    // Pantallas abiertas, de la primera a la actual: "pestana/<id>", "lista/<origen>", "cancion/<origen>/<id>"...
    // Vacía es la primera pestaña, que es donde se abre la app.
    var pila by rememberSaveable { mutableStateOf(emptyList<String>()) }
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

    BackHandler(enabled = pila.isNotEmpty()) { volver() }

    Surface {
        if (cancionero == null) return@Surface
        Refrescable(modelo) {
            val favoritas = remember(cancionero, modelo.favoritos) {
                Coleccion(FAVORITOS, "Favoritos", cancionero.todas.filter { it.id in modelo.favoritos })
            }
            val pestanas = cancionero.secciones.map {
                when {
                    it.aparte -> Pestana(it, R.drawable.ic_quechua, R.drawable.ic_quechua_lleno)
                    it.albumes != null -> Pestana(it, R.drawable.ic_album, R.drawable.ic_album_lleno)
                    else -> Pestana(it, R.drawable.ic_libro, R.drawable.ic_libro_lleno)
                }
            } + Pestana(favoritas, R.drawable.ic_favorito_borde, R.drawable.ic_favorito)

            fun coleccion(origen: String) =
                if (origen == FAVORITOS) favoritas else cancionero.listas.firstOrNull { it.id == origen }

            fun abrirCancion(origen: Coleccion, cancion: Cancion) = abrir("$CANCION${origen.id}/${cancion.id}")

            /** Una canción que se encontró al buscar puede ser de otro libro. */
            fun abrirHallada(lista: Coleccion, cancion: Cancion) =
                abrirCancion(if (lista.canciones.any { it.id == cancion.id }) lista else cancionero.listaDe(cancion.id), cancion)

            @Composable
            fun otras(lista: Coleccion) = remember(cancionero, lista) {
                val propias = lista.canciones.mapTo(HashSet()) { it.id }
                cancionero.todas.filter { it.id !in propias }
            }

            val marcada = modelo.marcador?.substringAfter('/')

            /** El acceso para volver a la canción en la que se quedó, si está en [lista]. */
            @Composable
            fun Marcador(lista: Coleccion, decirLibro: Boolean = false) {
                val cancion = lista.canciones.find { it.id == marcada } ?: return
                TarjetaMarcador(cancion, if (decirLibro) cancion.libro ?: lista.titulo else null) {
                    abrirCancion(lista, cancion)
                }
            }

            // Las pantallas que se abren desde una sección siguen siendo parte de ella.
            val seccion = pila.lastOrNull { it.startsWith(PESTANA) }?.removePrefix(PESTANA)
            val actual = pestanas.find { it.coleccion.id == seccion } ?: pestanas.first()
            val menu: @Composable () -> Unit = {
                // Ajustes y "Acerca de la app" no son parte de ninguna sección.
                MenuInferior(pestanas, actual.takeIf { AJUSTES !in pila }) { elegida ->
                    // Con "atrás" se vuelve siempre a la primera, y desde ahí se sale.
                    pila = if (elegida == pestanas.first()) emptyList() else listOf(PESTANA + elegida.coleccion.id)
                }
            }

            val pantalla = pila.lastOrNull() ?: (PESTANA + pestanas.first().coleccion.id)
            LaunchedEffect(pantalla) { anotar("Pantalla: $pantalla") }
            CompositionLocalProvider(LocalListaCompleta provides cancionero.lista.completa) {
                estados.SaveableStateProvider(claveEstado(pantalla)) {
                    when {
                        pantalla == AJUSTES -> PantallaAjustes(modelo, { abrir(REGISTRO) }, { abrir(ACERCA) }, ::volver, menu)

                        pantalla == REGISTRO -> PantallaRegistro(cancionero.version, ::volver, menu)

                        pantalla == ACERCA -> PantallaAcerca(cancionero, ::volver, menu)

                        pantalla.startsWith(LISTA) -> {
                            val origen = pantalla.removePrefix(LISTA)
                            val lista = coleccion(origen) ?: Coleccion(origen, "")
                            PantallaLista(
                                coleccion = lista,
                                favoritos = modelo.favoritos,
                                marcada = marcada,
                                otras = otras(lista),
                                alVolver = ::volver,
                                menu = menu,
                                encabezado = { Marcador(lista) },
                            ) { abrirHallada(lista, it) }
                        }

                        pantalla.startsWith(CANCION) -> {
                            val (origen, id) = pantalla.removePrefix(CANCION).split('/', limit = 2)
                            val lista = coleccion(origen) ?: cancionero.listaDe(id)
                            // Con el número que tiene en esa lista. Puede faltar si se le acaba de quitar el corazón.
                            val cancion = lista.canciones.find { it.id == id }
                                ?: cancionero.todas.find { it.id == id }
                            if (cancion == null) {
                                // Se quitó mientras se la veía.
                                LaunchedEffect(Unit) { volver() }
                            } else {
                                LaunchedEffect(origen, id) { modelo.marcar(origen, id) }
                                PantallaCancion(
                                    cancion = cancion,
                                    coleccion = lista,
                                    esFavorita = id in modelo.favoritos,
                                    tamano = modelo.tamano,
                                    alVolver = ::volver,
                                    alIrA = { pila = pila.dropLast(1) + "$CANCION$origen/${it.id}" },
                                    alAlternarFavorito = { modelo.alternarFavorito(id) },
                                    alCambiarTamano = modelo::cambiarTamano,
                                )
                            }
                        }

                        else -> {
                            val libros = actual.coleccion.takeIf { it.aparte }?.albumes.orEmpty()
                            var elegido by rememberSaveable { mutableStateOf("") }
                            val abierto = libros.find { it.id == elegido } ?: libros.firstOrNull()
                            PantallaPrincipal(
                                actual = actual,
                                cuantas = (abierto ?: actual.coleccion).cuantas,
                                menu = menu,
                                alAbrirAjustes = { abrir(AJUSTES) },
                                aviso = { TarjetaVersion(modelo) },
                            ) {
                                val lista = actual.coleccion
                                val esInicio = actual == pestanas.first()
                                if (lista.aparte) {
                                    Libros(libros, abierto, { elegido = it.id }) { libro ->
                                        ListaCanciones(libro, modelo.favoritos, SIN_CORITOS, marcada, otras(libro), {}) {
                                            abrirHallada(libro, it)
                                        }
                                    }
                                } else if (lista.albumes != null) {
                                    ListaAlbumes(lista.albumes) { abrir(LISTA + it.id) }
                                } else {
                                    ListaCanciones(
                                        coleccion = lista,
                                        favoritos = modelo.favoritos,
                                        avisoVacio = if (lista == favoritas) {
                                            "Toca el corazón de un corito para guardarlo aquí."
                                        } else {
                                            SIN_CORITOS
                                        },
                                        marcada = marcada,
                                        otras = otras(lista),
                                        encabezado = {
                                            // Se vuelve a la lista en la que estaba, si la canción sigue en ella.
                                            val origen = coleccion(modelo.marcador.orEmpty().substringBefore('/'))
                                                ?.takeIf { o -> o.canciones.any { it.id == marcada } }
                                            if (esInicio) Marcador(origen ?: marcada?.let(cancionero::listaDe) ?: lista, decirLibro = true)
                                        },
                                    ) { abrirHallada(lista, it) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Los avisos esperan a que se salga de la letra, para no taparla mientras se canta.
    if (pila.lastOrNull()?.startsWith(CANCION) != true) {
        val app = modelo.appPorConfirmar
        val bienvenida = modelo.bienvenida
        if (bienvenida != null) {
            AvisoBienvenida(bienvenida) { modelo.cerrarBienvenida(bienvenida) }
        } else if (modelo.huboCierre) {
            AvisoCierre(cancionero?.version, modelo::cierreVisto)
        } else if (modelo.novedades.isNotEmpty()) {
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

/** Muestra cómo va la descarga de la versión nueva o, si ya está, el botón para instalarla. */
@Composable
fun TarjetaVersion(modelo: CoritosViewModel) {
    val estado by modelo.versionNueva.collectAsState()
    val version = estado ?: return
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        when (version) {
            is EstadoVersion.Bajando -> Column(Modifier.padding(16.dp)) {
                Text("Paso 1 de 2: bajando… ${version.porcentaje} %")
                LinearProgressIndicator({ version.porcentaje / 100f }, Modifier.fillMaxWidth().padding(top = 8.dp))
            }

            is EstadoVersion.Lista -> Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
                val instalado by produceState<Int?>(null, version.instalando) {
                    while (version.instalando) {
                        value = modelo.porcentajeInstalado()
                        delay(500)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            version.instalando -> "Paso 2 de 2: instalando…" + instalado?.let { " $it %" }.orEmpty()
                            else -> "La versión ${version.version.nombre} está lista"
                        },
                        Modifier.weight(1f).padding(top = 8.dp, bottom = 8.dp, end = 8.dp),
                    )
                    if (!version.instalando) Button(modelo::confirmarApp) { Text("Actualizar") }
                }
                if (version.instalando) {
                    Text(
                        "Espera un momento. La app se cerrará sola al terminar.",
                        Modifier.padding(end = 8.dp),
                        fontSize = 14.sp,
                    )
                    // El porcentaje de Android se detiene mientras revisa: la barra en movimiento muestra que no se trabó.
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp, end = 8.dp, bottom = 8.dp))
                }
                version.problema?.let { problema ->
                    val navegador = LocalUriHandler.current
                    Text("No se instaló. $problema", Modifier.padding(top = 4.dp, end = 8.dp))
                    TextButton({ runCatching { navegador.openUri(version.version.url) } }) { Text("Bajarla con el navegador") }
                }
            }
        }
    }
}

@Composable
private fun AvisoApp(app: VersionApp, alActualizar: () -> Unit, alPosponer: () -> Unit) {
    AlertDialog(
        onDismissRequest = alPosponer,
        confirmButton = { TextButton(alActualizar) { Text("Actualizar ahora") } },
        dismissButton = { TextButton(alPosponer) { Text("Más tarde") } },
        title = { Text("Hay una versión nueva de la app") },
        text = {
            Text(
                "Ya está descargada la versión ${app.nombre}. ¿Quieres actualizar ahora? Android te pedirá confirmar. " +
                    "Tus favoritos no se pierden.",
            )
        },
    )
}

/** Después de un error que cerró la app: ofrece enviar el registro, para poder corregirlo. */
@Composable
private fun AvisoCierre(version: Int?, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    AlertDialog(
        onDismissRequest = alCerrar,
        confirmButton = {
            TextButton({
                alCerrar()
                enviarRegistro(contexto, version)
            }) { Text("Enviar") }
        },
        dismissButton = { TextButton(alCerrar) { Text("Ahora no") } },
        title = { Text("La app se cerró por un error") },
        text = {
            Text(
                "¿Nos ayudas a corregirlo? Toca Enviar y mándale el registro a quien te pasó la app. " +
                    "No lleva tu nombre, tu número ni tus archivos.",
            )
        },
    )
}

@Composable
private fun AvisoBienvenida(bienvenida: Bienvenida, alCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        properties = DialogProperties(dismissOnClickOutside = false),
        confirmButton = { Button(alCerrar, Modifier.fillMaxWidth()) { Text(bienvenida.boton) } },
        icon = { IconoApp(76.dp) },
        title = { Text(bienvenida.titulo, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                bienvenida.texto.forEach {
                    Text(conEstilo(it), Modifier.fillMaxWidth(), fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
                }
            }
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
