package com.m2rodri.coritos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lo que se anotó en este celular, lo más nuevo primero, y el botón para enviarlo. */
@Composable
fun PantallaRegistro(version: Int, alVolver: () -> Unit, menu: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val entradas by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) { registro(contexto).entradas().asReversed() }
    }
    Marco(titulo = "Registro de la app", alVolver = alVolver, barraInferior = menu) { margen ->
        LazyColumn(Modifier.padding(margen).fillMaxSize()) {
            item {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        "Si algo falla, envía este registro a quien te pasó la app. Dice qué celular es, qué pantallas y coritos " +
                            "se abrieron y qué errores hubo. No lleva tu nombre, tu número ni tus archivos, y no se envía solo.",
                        lineHeight = 22.sp,
                    )
                    Button({ enviarRegistro(contexto, version) }, Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Text("Enviar registro")
                    }
                    Text(
                        resumenDelCelular(contexto, version),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
            items(entradas) {
                HorizontalDivider()
                Text(
                    it,
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
    }
}
