package com.m2rodri.coritos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PantallaAjustes(
    modelo: CoritosViewModel,
    alAbrirRegistro: () -> Unit,
    alAbrirAcerca: () -> Unit,
    alVolver: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Marco(titulo = "Ajustes", alVolver = alVolver, barraInferior = menu) { margen ->
        Column(Modifier.padding(margen).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Seccion("Tema")
            Column(Modifier.selectableGroup()) {
                Tema.entries.forEach { opcion ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(opcion == modelo.tema, role = Role.RadioButton) { modelo.cambiarTema(opcion) }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = opcion == modelo.tema, onClick = null)
                        Text(opcion.nombre, Modifier.padding(start = 16.dp), fontSize = 17.sp)
                    }
                }
            }

            HorizontalDivider(Modifier.padding(top = 12.dp))
            Seccion("Tamaño de la letra")
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonTamano("A−", modelo.tamano > CoritosViewModel.TAMANO_MINIMO) {
                    modelo.cambiarTamano(-CoritosViewModel.PASO_TAMANO)
                }
                Text("${modelo.tamano} %", Modifier.padding(horizontal = 12.dp), fontSize = 17.sp)
                BotonTamano("A+", modelo.tamano < CoritosViewModel.TAMANO_MAXIMO) {
                    modelo.cambiarTamano(CoritosViewModel.PASO_TAMANO)
                }
            }
            Text(
                "Así se verá la letra",
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                fontSize = 18.sp * (modelo.tamano / 100f),
                lineHeight = 26.sp * (modelo.tamano / 100f),
            )

            HorizontalDivider(Modifier.padding(top = 12.dp))
            Seccion("Actualizaciones")
            Text(
                "Los coritos nuevos llegan solos cuando hay internet. Para actualizar la app, siempre se te pregunta.",
                Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TarjetaVersion(modelo)
            OutlinedButton(
                modelo::refrescar,
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                enabled = !modelo.refrescando,
            ) { Text("Buscar actualizaciones") }

            HorizontalDivider(Modifier.padding(top = 12.dp))
            Enlace("Registro de la app", alAbrirRegistro)
            HorizontalDivider()
            Enlace("Acerca de la app", alAbrirAcerca)
        }
    }
}

@Composable
private fun Enlace(texto: String, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Icon(painterResource(R.drawable.ic_siguiente), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Seccion(titulo: String) {
    Text(
        titulo,
        Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
    )
}
