package com.m2rodri.coritos

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

@Composable
private fun TarjetaAlbum(coleccion: Coleccion, alTocar: () -> Unit) {
    Surface(
        onClick = alTocar,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(coleccion.nombre, style = MaterialTheme.typography.titleLarge)
                coleccion.detalle?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Text(
                coleccion.total.toString(),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun PantallaAlbumes(seccion: Coleccion, alVolver: () -> Unit, alElegir: (Coleccion) -> Unit) {
    val albumes = seccion.albumes.orEmpty()
    Marco(titulo = seccion.nombre, alVolver = alVolver) { margen ->
        Column(
            Modifier.padding(margen).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            albumes.forEach { TarjetaAlbum(it) { alElegir(it) } }
            if (albumes.isEmpty()) Aviso("Todavía no hay álbumes. Cuando se agreguen, aparecerán aquí solos.")
        }
    }
}

@Composable
fun PantallaAcerca(cancionero: Cancionero, alVolver: () -> Unit) {
    Marco(titulo = "Acerca de", alVolver = alVolver) { margen ->
        Column(Modifier.padding(margen).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
            cancionero.acerca.forEach { Text(conEstilo(it), style = MaterialTheme.typography.bodyLarge) }
            Text(
                "\nVersión de la app: ${BuildConfig.VERSION_NAME}\nVersión de los coritos: ${cancionero.version}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PantallaLista(
    coleccion: Coleccion,
    avisoVacio: String,
    alVolver: () -> Unit,
    /** Abre el teclado al entrar, para escribir enseguida. */
    paraBuscar: Boolean = false,
    alElegir: (Cancion) -> Unit,
) {
    var consulta by rememberSaveable { mutableStateOf("") }
    var tecladoAbierto by rememberSaveable { mutableStateOf(false) }
    var enfocar by rememberSaveable { mutableStateOf(paraBuscar) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (enfocar) foco.requestFocus()
        enfocar = false
    }
    val visibles = remember(coleccion.canciones, consulta) { coleccion.canciones.filter { it.coincide(consulta) } }

    Marco(
        titulo = coleccion.nombre,
        alVolver = alVolver,
        acciones = {
            if (coleccion.numerada) {
                Boton(R.drawable.ic_teclado, "Ir a un número") { tecladoAbierto = true }
            }
        },
    ) { margen ->
        if (coleccion.canciones.isEmpty()) {
            Aviso(avisoVacio, Modifier.padding(margen))
            return@Marco
        }
        Column(Modifier.padding(margen).consumeWindowInsets(margen).imePadding()) {
            Buscador(consulta, Modifier.focusRequester(foco)) { consulta = it }
            if (visibles.isEmpty()) {
                Aviso("No se encontró “${consulta.trim()}”.")
            } else {
                // Con otra búsqueda, la lista vuelve a empezar desde arriba.
                key(consulta) {
                    LazyColumn(Modifier.fillMaxSize(), rememberLazyListState()) {
                        itemsIndexed(visibles, key = { _, cancion -> cancion.id }) { i, cancion ->
                            if (cancion.grupo != null && cancion.grupo != visibles.getOrNull(i - 1)?.grupo) {
                                TituloGrupo(cancion.grupo)
                            }
                            Fila(cancion) { alElegir(cancion) }
                        }
                    }
                }
            }
        }
    }

    if (tecladoAbierto) {
        TecladoNumerico(coleccion, alCerrar = { tecladoAbierto = false }) {
            tecladoAbierto = false
            alElegir(it)
        }
    }
}

@Composable
private fun TituloGrupo(grupo: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Text(
            grupo,
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun Fila(cancion: Cancion, alTocar: () -> Unit) {
    Row(Modifier.clickable(onClick = alTocar), verticalAlignment = Alignment.CenterVertically) {
        Text(
            cancion.numero?.toString() ?: "♪",
            Modifier.width(64.dp),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Column {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(top = 10.dp, bottom = 10.dp, end = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(cancion.titulo, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(
                    cancion.primeraLinea,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun Buscador(consulta: String, modifier: Modifier, alCambiar: (String) -> Unit) {
    TextField(
        value = consulta,
        onValueChange = alCambiar,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text("Buscar por número o palabra") },
        leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), null) },
        trailingIcon = {
            if (consulta.isNotEmpty()) Boton(R.drawable.ic_cerrar, "Borrar búsqueda") { alCambiar("") }
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
fun TecladoNumerico(coleccion: Coleccion, alCerrar: () -> Unit, alElegir: (Cancion) -> Unit) {
    var numero by rememberSaveable { mutableStateOf("") }
    val elegida = coleccion.canciones.firstOrNull { it.numero?.toString() == numero }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(numero.ifEmpty { "Número" }) },
        text = {
            Column {
                Text(
                    when {
                        elegida != null -> elegida.titulo
                        numero.isEmpty() -> "Escribe el número del corito"
                        else -> "No existe ese número"
                    },
                    Modifier.padding(bottom = 12.dp),
                )
                listOf("123", "456", "789", "⌫0").forEach { fila ->
                    Row {
                        fila.forEach { tecla ->
                            TextButton(
                                onClick = {
                                    numero = if (tecla == '⌫') numero.dropLast(1) else (numero + tecla).take(4)
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(tecla.toString(), fontSize = 24.sp) }
                        }
                        if (fila.length < 3) Spacer(Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { elegida?.let(alElegir) }, enabled = elegida != null) { Text("Ir") }
        },
        dismissButton = { TextButton(alCerrar) { Text("Cancelar") } },
    )
}

/** Lo que hay que quedarse en una canción para que cuente como cantada, y no solo de paso. */
private const val CANTADO_MS = 5_000L

@Composable
fun PantallaCancion(
    cancion: Cancion,
    coleccion: Coleccion,
    esFavorita: Boolean,
    tamano: Int,
    alVolver: () -> Unit,
    alIrA: (Cancion) -> Unit,
    alAlternarFavorito: () -> Unit,
    alCambiarTamano: (Int) -> Unit,
    alCantar: () -> Unit,
) {
    LaunchedEffect(cancion.id) {
        delay(CANTADO_MS)
        alCantar()
    }
    var tecladoAbierto by rememberSaveable { mutableStateOf(false) }
    // -1 si se abrió desde Favoritos y se le acaba de quitar el corazón.
    val posicion = coleccion.canciones.indexOfFirst { it.id == cancion.id }

    // Cada canción es una página, para pasar a otra deslizando hacia los costados.
    val paginas by rememberUpdatedState(if (posicion < 0) listOf(cancion) else coleccion.canciones)
    val alDeslizar by rememberUpdatedState(alIrA)
    val pagina = rememberPagerState(posicion.coerceAtLeast(0)) { paginas.size }
    LaunchedEffect(cancion.id, paginas) {
        if (paginas.getOrNull(pagina.currentPage)?.id != cancion.id) pagina.scrollToPage(posicion.coerceAtLeast(0))
    }
    LaunchedEffect(pagina) {
        snapshotFlow { pagina.settledPage }.drop(1).collect { paginas.getOrNull(it)?.let(alDeslizar) }
    }

    Marco(
        titulo = listOfNotNull(cancion.numero, cancion.titulo).joinToString(". "),
        alVolver = alVolver,
        acciones = {
            if (coleccion.numerada) {
                Boton(R.drawable.ic_teclado, "Ir a un número") { tecladoAbierto = true }
            }
            Boton(
                if (esFavorita) R.drawable.ic_favorito else R.drawable.ic_favorito_borde,
                if (esFavorita) "Quitar de favoritos" else "Agregar a favoritos",
                alTocar = alAlternarFavorito,
            )
        },
        barraInferior = {
            BarraCancion(
                anterior = coleccion.canciones.getOrNull(posicion - 1),
                siguiente = if (posicion < 0) null else coleccion.canciones.getOrNull(posicion + 1),
                contador = if (posicion < 0) "" else "${posicion + 1} de ${coleccion.canciones.size}",
                tamano = tamano,
                alIrA = alIrA,
                alAbrirLista = alVolver,
                alCambiarTamano = alCambiarTamano,
            )
        },
    ) { margen ->
        HorizontalPager(pagina, key = { paginas.getOrNull(it)?.id ?: it }) { i ->
            val visible = paginas.getOrNull(i) ?: return@HorizontalPager
            Column(Modifier.padding(margen).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box {
                        Icon(
                            painterResource(R.drawable.hojas),
                            contentDescription = null,
                            modifier = Modifier.align(Alignment.TopEnd).size(190.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        )
                        Letra(visible.letra, 18.sp * (tamano / 100f), Modifier.padding(20.dp))
                    }
                }
            }
        }
    }

    if (tecladoAbierto) {
        TecladoNumerico(coleccion, alCerrar = { tecladoAbierto = false }) {
            tecladoAbierto = false
            alIrA(it)
        }
    }
}

/** Dibuja la letra con sus marcas ("*", "Coro:") en un margen aparte, como en el libro. */
@Composable
private fun Letra(lineas: List<String>, letra: TextUnit, modifier: Modifier = Modifier) {
    val estrofas = remember(lineas) {
        lineas.fold(mutableListOf(mutableListOf<String>())) { estrofas, linea ->
            if (linea.isEmpty()) estrofas += mutableListOf<String>() else estrofas.last() += linea
            estrofas
        }
    }
    val alto = letra * 1.45f
    val anchoLetra = with(LocalDensity.current) { letra.toDp() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(anchoLetra)) {
        estrofas.forEach { estrofa ->
            // El margen es tan ancho como la marca más larga de la estrofa.
            val marca = estrofa.maxOf { if ('\t' in it) textoPlano(it.substringBefore('\t')).length else 0 }
            Column {
                estrofa.forEach { linea ->
                    if ('\t' in linea) {
                        Row {
                            Text(
                                conEstilo(linea.substringBefore('\t')),
                                Modifier.width(anchoLetra * (0.6f + 0.5f * marca.coerceAtLeast(1))),
                                fontSize = letra,
                                lineHeight = alto,
                                textAlign = if ("Coro" in linea.substringBefore('\t')) TextAlign.Start else TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                conEstilo(linea.substringAfter('\t')),
                                Modifier.weight(1f).padding(start = anchoLetra * 0.4f),
                                fontSize = letra,
                                lineHeight = alto,
                            )
                        }
                    } else {
                        Text(conEstilo(linea), fontSize = letra, lineHeight = alto)
                    }
                }
            }
        }
    }
}

@Composable
private fun BarraCancion(
    anterior: Cancion?,
    siguiente: Cancion?,
    contador: String,
    tamano: Int,
    alIrA: (Cancion) -> Unit,
    alAbrirLista: () -> Unit,
    alCambiarTamano: (Int) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Boton(R.drawable.ic_anterior, "Anterior", anterior != null) { anterior?.let(alIrA) }
                TextButton(alAbrirLista) {
                    Icon(painterResource(R.drawable.ic_lista), "Volver a la lista", Modifier.size(20.dp))
                    Text(contador, Modifier.padding(start = 8.dp))
                }
                Boton(R.drawable.ic_siguiente, "Siguiente", siguiente != null) { siguiente?.let(alIrA) }
            }
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BotonTamano("A−", tamano > CoritosViewModel.TAMANO_MINIMO) {
                    alCambiarTamano(-CoritosViewModel.PASO_TAMANO)
                }
                Text("$tamano %")
                BotonTamano("A+", tamano < CoritosViewModel.TAMANO_MAXIMO) {
                    alCambiarTamano(CoritosViewModel.PASO_TAMANO)
                }
            }
        }
    }
}

@Composable
private fun BotonTamano(texto: String, activo: Boolean, alTocar: () -> Unit) {
    Surface(
        onClick = alTocar,
        enabled = activo,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(52.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Text(texto, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Marco(
    titulo: String,
    alVolver: (() -> Unit)? = null,
    acciones: @Composable () -> Unit = {},
    barraInferior: @Composable () -> Unit = {},
    contenido: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(titulo, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 20.sp, lineHeight = 24.sp)
                },
                navigationIcon = { alVolver?.let { Boton(R.drawable.ic_atras, "Volver", alTocar = it) } },
                actions = { acciones() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        bottomBar = barraInferior,
        content = contenido,
    )
}

@Composable
private fun Boton(@DrawableRes icono: Int, descripcion: String, activo: Boolean = true, alTocar: () -> Unit) {
    IconButton(alTocar, enabled = activo) { Icon(painterResource(icono), descripcion) }
}

@Composable
private fun Aviso(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        modifier.fillMaxWidth().padding(32.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

private fun conEstilo(linea: String): AnnotatedString = buildAnnotatedString {
    tramos(linea).forEach { tramo ->
        val estilo = SpanStyle(
            fontWeight = if (tramo.negrita) FontWeight.Bold else null,
            fontStyle = if (tramo.cursiva) FontStyle.Italic else null,
        )
        withStyle(estilo) { append(tramo.texto) }
    }
}
