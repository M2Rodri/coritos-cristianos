package com.m2rodri.coritos

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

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
            if (coleccion.total > 0) Text(
                coleccion.total.toString(),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun ListaAlbumes(albumes: List<Coleccion>, alElegir: (Coleccion) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        albumes.forEach { TarjetaAlbum(it) { alElegir(it) } }
        if (albumes.isEmpty()) Aviso("Todavía no hay álbumes. Cuando se agreguen, aparecerán aquí solos.")
    }
}

/** La lista del [libro] elegido entre los [libros] y, arriba, los botones para pasar a otro. Cada una recuerda por dónde iba. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Libros(libros: List<Coleccion>, libro: Coleccion?, alElegir: (Coleccion) -> Unit, lista: @Composable (Coleccion) -> Unit) {
    val estados = rememberSaveableStateHolder()
    if (libro == null) return Aviso(SIN_CORITOS)
    Column {
        if (libros.size > 1) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                libros.forEachIndexed { i, opcion ->
                    SegmentedButton(
                        selected = opcion.id == libro.id,
                        onClick = { alElegir(opcion) },
                        shape = SegmentedButtonDefaults.itemShape(i, libros.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primary,
                            activeContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        icon = {},
                    ) { Text(opcion.clase, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
                }
            }
        }
        estados.SaveableStateProvider(libro.id) { lista(libro) }
    }
}

@Composable
fun PantallaLista(
    coleccion: Coleccion,
    favoritos: Set<String>,
    marcada: String?,
    otras: List<Cancion>,
    alVolver: () -> Unit,
    menu: @Composable () -> Unit,
    encabezado: @Composable () -> Unit,
    alElegir: (Cancion) -> Unit,
) {
    Marco(coleccion.nombre, alVolver = alVolver, barraInferior = menu) { margen ->
        Column(Modifier.padding(margen).consumeWindowInsets(margen)) {
            ListaCanciones(coleccion, favoritos, SIN_CORITOS, marcada, otras, encabezado, alElegir = alElegir)
        }
    }
}

const val SIN_CORITOS = "Todavía no hay coritos en esta sección. Cuando se agreguen, aparecerán aquí solos."

/** El buscador y, debajo, las canciones de [coleccion]. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun ListaCanciones(
    coleccion: Coleccion,
    favoritos: Set<String>,
    avisoVacio: String,
    /** El id de la canción en la que se quedó la persona. */
    marcada: String?,
    /** Donde se busca cuando en [coleccion] no hay nada. */
    otras: List<Cancion>,
    /** Va arriba de las canciones mientras no se busca. */
    encabezado: @Composable () -> Unit,
    alElegir: (Cancion) -> Unit,
) {
    if (coleccion.canciones.isEmpty()) {
        Aviso(avisoVacio)
        return
    }
    var consulta by rememberSaveable { mutableStateOf("") }
    var enBuscador by remember { mutableStateOf(false) }
    // Quitarle el foco al buscador no alcanza: a veces Android se lo devuelve. Por eso se lo lleva la lista.
    val fueraDelBuscador = remember { FocusRequester() }
    // Con "atrás" primero se deja el buscador y se vuelve a la lista entera; recién después se sale de ella.
    BackHandler(enabled = consulta.isNotEmpty() || enBuscador) {
        consulta = ""
        fueraDelBuscador.requestFocus()
    }
    val hayTeclado = WindowInsets.isImeVisible
    var habiaTeclado by remember { mutableStateOf(false) }
    var cerradoEn by remember { mutableLongStateOf(0) }
    LaunchedEffect(hayTeclado, enBuscador) {
        // El teclado también se baja sin pasar por la app: se nota porque se fue.
        if (habiaTeclado && !hayTeclado) cerradoEn = SystemClock.uptimeMillis()
        habiaTeclado = hayTeclado
        // Si Android le devuelve el cursor al buscador recién cerrado, se lo quita otra vez.
        if (enBuscador && !hayTeclado && SystemClock.uptimeMillis() - cerradoEn < 500) fueraDelBuscador.requestFocus()
    }
    var tecladoAbierto by rememberSaveable { mutableStateOf(false) }
    var marcadaVista by rememberSaveable { mutableStateOf(marcada) }
    val buscado = remember(consulta) { Consulta(consulta) }
    val buscando = buscado.terminos.isNotEmpty()
    val hallazgo = remember(coleccion.canciones, otras, buscado) { buscado.buscarEn(coleccion.canciones, otras) }
    val visibles = hallazgo.canciones
    val teclado = LocalSoftwareKeyboardController.current

    Column(Modifier.imePadding().focusRequester(fueraDelBuscador).focusable()) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Buscador(
                consulta,
                Modifier.weight(1f)
                    .onFocusChanged { enBuscador = it.isFocused }
                    // El "atrás" que baja el teclado: de una vez deja el buscador sin cursor.
                    .onPreInterceptKeyBeforeSoftKeyboard { tecla ->
                        val esAtras = tecla.key == Key.Back && hayTeclado
                        if (esAtras && tecla.type == KeyEventType.KeyUp) {
                            teclado?.hide()
                            fueraDelBuscador.requestFocus()
                        }
                        esAtras
                    },
            ) { consulta = it }
            if (coleccion.numerada) {
                FilledIconButton({ tecladoAbierto = true }, Modifier.size(56.dp)) {
                    Icon(painterResource(R.drawable.ic_teclado), "Ir a un número")
                }
            }
        }
        if (visibles.isEmpty()) {
            Aviso("No se encontró “${consulta.trim()}”.")
        } else {
            // Con otra búsqueda, la lista vuelve a empezar desde arriba.
            key(consulta) {
                val lista = rememberLazyListState()
                // Al recorrer los resultados, el teclado deja libre la pantalla.
                LaunchedEffect(lista.isScrollInProgress) { if (lista.isScrollInProgress) teclado?.hide() }
                // Al volver de una letra después de pasar a otras, la lista muestra la última.
                val grupos = remember(visibles, buscando) { if (buscando) listOf(visibles) else porGrupo(visibles) }
                LaunchedEffect(marcada) {
                    if (marcada == marcadaVista) return@LaunchedEffect
                    marcadaVista = marcada
                    val posicion = visibles.indexOfFirst { it.id == marcada }
                    if (posicion < 0) {
                        // Es de otro libro. Si la lista estaba al principio, que se vea la tarjeta para seguir con ella.
                        if (lista.firstVisibleItemIndex <= 1 && lista.firstVisibleItemScrollOffset == 0) lista.scrollToItem(0)
                        return@LaunchedEffect
                    }
                    val vista = snapshotFlow { lista.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
                    val alto = vista.viewportEndOffset
                    val seVe = vista.visibleItemsInfo.any {
                        it.key == marcada && it.offset > alto / 8 && it.offset + it.size <= alto
                    }
                    // Antes van el encabezado y los títulos de los grupos. Queda con algunas canciones arriba y abajo.
                    val titulos = if (buscando) 0 else visibles.take(posicion + 1).map { it.seccion }.tramos()
                    if (!seVe) lista.scrollToItem(1 + titulos + posicion, -alto / 3)
                }
                LazyColumn(Modifier.fillMaxSize(), lista) {
                    item {
                        when {
                            hallazgo.deOtros -> TituloGrupo(
                                "No está en ${coleccion.titulo}. " +
                                    if (hallazgo.parecidas) "Quizás buscabas, de otro libro:" else "Se encontró en otro libro:",
                            )
                            hallazgo.parecidas -> TituloGrupo("Quizás buscabas")
                            !buscando -> encabezado()
                        }
                    }
                    grupos.forEach { canciones ->
                        val seccion = canciones.first().seccion
                        // Se queda arriba mientras se recorren sus canciones.
                        if (!buscando && seccion != null) {
                            stickyHeader(key = "grupo " + canciones.first().id) { TituloGrupo(seccion) }
                        }
                        items(canciones, key = { it.id }) { cancion ->
                            Fila(cancion, buscado, cancion.id in favoritos, cancion.id == marcada) { alElegir(cancion) }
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

/** Cuánto se ve el aviso de que se pasó a otro año. */
private const val AVISO_GRUPO_MS = 2_500L

/** Las canciones separadas cada vez que cambia el grupo. */
private fun porGrupo(canciones: List<Cancion>): List<List<Cancion>> {
    val grupos = mutableListOf<MutableList<Cancion>>()
    for (cancion in canciones) {
        if (grupos.isEmpty() || grupos.last().first().seccion != cancion.seccion) grupos += mutableListOf<Cancion>()
        grupos.last() += cancion
    }
    return grupos
}

/** Cuántos títulos de grupo hay entre estas canciones: uno cada vez que cambia, si tiene. */
private fun List<String?>.tramos() = filterIndexed { i, grupo -> grupo != null && grupo != getOrNull(i - 1) }.size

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

/** Lleva a la canción en la que se quedó la persona. [libro] es de dónde viene, si no es de la lista que se ve. */
@Composable
fun TarjetaMarcador(cancion: Cancion, libro: String?, alTocar: () -> Unit) {
    Surface(
        onClick = alTocar,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_marcador), null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 12.dp)) {
                Text("Sigue donde te quedaste", fontSize = 13.sp)
                Text(cancion.tituloCompleto, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                if (libro != null) Text("De: $libro", fontSize = 13.sp)
            }
        }
    }
}

/** [texto] con las palabras buscadas en color. */
@Composable
private fun resaltado(texto: String, buscado: Consulta): AnnotatedString {
    val color = MaterialTheme.colorScheme.primary
    return remember(texto, buscado, color) {
        buildAnnotatedString {
            append(texto)
            PALABRA.findAll(texto).filter { buscado.incluye(it.value) }.forEach {
                addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1)
            }
        }
    }
}

/** Si las listas muestran cómo empieza cada canción además del libro. */
val LocalListaCompleta = compositionLocalOf { false }

@Composable
private fun Fila(cancion: Cancion, buscado: Consulta, esFavorita: Boolean, esMarcada: Boolean, alTocar: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .clickable(onClick = alTocar)
            .then(
                if (!esMarcada) Modifier else Modifier.background(color.copy(alpha = 0.14f)).drawBehind {
                    drawRect(color, size = Size(6.dp.toPx(), size.height))
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            cancion.numero?.toString() ?: "♪",
            Modifier.width(56.dp),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 6.dp, bottom = 6.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(resaltado(cancion.titulo, buscado), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                    val buscando = buscado.terminos.isNotEmpty()
                    // Los resultados van por cercanía, sin los títulos de cada grupo.
                    val datos = listOfNotNull(
                        cancion.origen?.takeIf { buscando || cancion.decirLibro },
                        cancion.grupo?.takeIf { buscando }?.let(::nombreGrupo),
                    )
                    // Sin buscar va un solo renglón, para que entren más: el libro o, dentro de un libro, el tono o el comienzo.
                    if (buscando || datos.isEmpty() || LocalListaCompleta.current) {
                        Text(
                            resaltado(
                                remember(cancion, buscado) { cancion.tono.takeIf { !buscando } ?: buscado.lineaDe(cancion) },
                                buscado,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (datos.isNotEmpty()) {
                        Text(
                            datos.joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                        )
                    }
                    if (esMarcada) {
                        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_marcador), null, Modifier.size(16.dp), tint = color)
                            Text(
                                "Estás aquí",
                                Modifier.padding(start = 4.dp),
                                color = color,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                if (esFavorita) {
                    Icon(
                        painterResource(R.drawable.ic_favorito),
                        "Favorito",
                        Modifier.padding(start = 8.dp).size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun Buscador(consulta: String, modifier: Modifier, alCambiar: (String) -> Unit) {
    val teclado = LocalSoftwareKeyboardController.current
    TextField(
        value = consulta,
        onValueChange = alCambiar,
        modifier = modifier,
        placeholder = { Text("Número o palabra", maxLines = 1) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), null) },
        trailingIcon = {
            if (consulta.isNotEmpty()) Boton(R.drawable.ic_cerrar, "Borrar búsqueda") { alCambiar("") }
        },
        singleLine = true,
        // Sin corrector: cambiaría las palabras en quechua.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { teclado?.hide() }),
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun TecladoNumerico(coleccion: Coleccion, alCerrar: () -> Unit, alElegir: (Cancion) -> Unit) {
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
) {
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
        snapshotFlow { pagina.currentPage }.drop(1).collect { paginas.getOrNull(it)?.let(alDeslizar) }
    }

    // Avisa un momento cuando se pasa a otro año o a otro libro.
    var anterior by remember { mutableStateOf(cancion) }
    var grupoNuevo by remember { mutableStateOf("") }
    var avisarGrupo by remember { mutableStateOf(false) }
    LaunchedEffect(cancion.seccion) {
        val otroLibro = cancion.libro != anterior.libro
        // En el mismo libro basta con decir el año.
        val aviso = cancion.grupo?.let(::nombreGrupo)?.takeIf { !otroLibro && cancion.seccion?.endsWith(it) == true }
            ?: cancion.seccion
        val cambio = aviso != null && cancion.seccion != anterior.seccion
        anterior = cancion
        avisarGrupo = cambio
        if (cambio) {
            grupoNuevo = aviso.orEmpty()
            delay(AVISO_GRUPO_MS)
            avisarGrupo = false
        }
    }

    Marco(
        titulo = cancion.tituloCompleto,
        subtitulo = cancion.grupo?.let(::nombreGrupo),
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
                visible.origen?.let {
                    Text(
                        it,
                        Modifier.padding(start = 8.dp, bottom = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                }
                // El tipo del libro es más menudo: un poco más grande se lee igual que el otro.
                val letra = (if (visible.tipoDeLibro) 20.sp else 18.sp) * (tamano / 100f)
                if (visible.comoHimnario) {
                    HojaConAudio(visible, letra)
                } else {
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
                            ConTipoDeLetra(visible) { Letra(visible.letra, letra, Modifier.padding(20.dp)) }
                        }
                    }
                }
            }
        }
        Box(Modifier.padding(margen).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            AnimatedVisibility(avisarGrupo, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 4.dp,
                    modifier = Modifier.padding(12.dp),
                ) {
                    Text(
                        grupoNuevo,
                        Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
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

/** El tipo de letra del himnario impreso, un Times. */
private val TIPO_DE_LIBRO = FontFamily(
    Font(R.font.tinos_regular),
    Font(R.font.tinos_cursiva, style = FontStyle.Italic),
    Font(R.font.tinos_negrita, FontWeight.Bold),
    Font(R.font.tinos_negrita_cursiva, FontWeight.Bold, FontStyle.Italic),
)

/** Muestra el [contenido] con el tipo de letra que le toca a la [cancion]. */
@Composable
private fun ConTipoDeLetra(cancion: Cancion, contenido: @Composable () -> Unit) {
    if (cancion.tipoDeLibro) {
        ProvideTextStyle(TextStyle(fontFamily = TIPO_DE_LIBRO, letterSpacing = 0.sp), contenido)
    } else {
        contenido()
    }
}

/** Una canción de un himnario: el audio y el tono arriba, la letra centrada y el autor abajo. */
@Composable
private fun ColumnScope.HojaConAudio(cancion: Cancion, letra: TextUnit) {
    val suave = MaterialTheme.colorScheme.onSurfaceVariant
    BarraAudio(cancion.audio)
    val chica = if (cancion.tipoDeLibro) 16.sp else 14.sp
    ConTipoDeLetra(cancion) {
        cancion.tonos.forEach { Text(it, Modifier.padding(top = 8.dp), color = suave, fontSize = chica, lineHeight = 20.sp) }
        HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 16.dp))
        Letra(cancion.soloLetra, letra, Modifier.align(Alignment.CenterHorizontally).width(IntrinsicSize.Max))
        cancion.autor?.let {
            Text(
                it,
                Modifier.align(Alignment.End).padding(top = 24.dp, bottom = 16.dp),
                color = suave,
                fontSize = chica,
                fontStyle = FontStyle.Italic,
            )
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
    val delLibro = LocalTextStyle.current.fontFamily == TIPO_DE_LIBRO
    val anchoLetra = with(LocalDensity.current) { letra.toDp() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(anchoLetra)) {
        estrofas.forEach { estrofa ->
            // El margen es tan ancho como la marca más larga de la estrofa.
            val marca = estrofa.maxOf { if ('\t' in it) textoPlano(it.substringBefore('\t')).length else 0 }
            Column {
                estrofa.forEach { linea ->
                    if ('\t' in linea) {
                        Row {
                            val esCoro = "Coro" in linea.substringBefore('\t')
                            Text(
                                conEstilo(linea.substringBefore('\t')),
                                Modifier.width(anchoLetra * (0.6f + 0.5f * marca.coerceAtLeast(1))),
                                fontSize = letra,
                                lineHeight = alto,
                                // Como en el himnario impreso.
                                fontWeight = if (esCoro && delLibro) FontWeight.Bold else null,
                                fontStyle = if (esCoro && delLibro) FontStyle.Italic else null,
                                textAlign = if (esCoro) TextAlign.Start else TextAlign.End,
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
fun BotonTamano(texto: String, activo: Boolean, alTocar: () -> Unit) {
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
fun Marco(
    titulo: String,
    subtitulo: String? = null,
    alVolver: (() -> Unit)? = null,
    acciones: @Composable () -> Unit = {},
    barraInferior: @Composable () -> Unit = {},
    contenido: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            titulo,
                            maxLines = if (subtitulo == null) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                        )
                        if (subtitulo != null) {
                            Text(
                                subtitulo,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 18.sp,
                            )
                        }
                    }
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

fun conEstilo(linea: String): AnnotatedString = buildAnnotatedString {
    tramos(linea).forEach { tramo ->
        val estilo = SpanStyle(
            fontWeight = if (tramo.negrita) FontWeight.Bold else null,
            fontStyle = if (tramo.cursiva) FontStyle.Italic else null,
        )
        withStyle(estilo) { append(tramo.texto) }
    }
}
