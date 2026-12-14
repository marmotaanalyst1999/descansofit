package com.descanso.fit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.descanso.fit.data.Routine
import com.descanso.fit.data.RoutineExercise
import com.descanso.fit.data.Store
import com.descanso.fit.rest.Notifs.fmt
import com.descanso.fit.rest.RestEngine

@Composable
fun RoutinesScreen(modifier: Modifier, onStarted: () -> Unit) {
    val ctx = LocalContext.current
    val data by Store.data.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Routine?>(null) }

    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Rutinas", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp)) }
            items(data.routines, key = { it.id }) { r ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(r.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        r.exercises.forEach { Text("• ${it.name} — descanso ${fmt(it.restSec)}", color = Color.Gray) }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = data.active == null, onClick = {
                                RestEngine.startSession(ctx, r.name, r.exercises); onStarted()
                            }) { Text("Empezar") }
                            OutlinedButton(onClick = { editing = r }) { Text("Editar") }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = Routine(System.currentTimeMillis(), "", emptyList()) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Text("+ Nueva rutina") }
    }

    editing?.let { r ->
        RoutineEditor(r, data.settings.defaultRestSec, onDismiss = { editing = null }, onDelete = {
            Store.update { d -> d.copy(routines = d.routines.filter { it.id != r.id }) }
            editing = null
        }) { saved ->
            Store.update { d ->
                val exists = d.routines.any { it.id == saved.id }
                d.copy(routines = if (exists) d.routines.map { if (it.id == saved.id) saved else it } else d.routines + saved)
            }
            editing = null
        }
    }
}

@Composable
private fun RoutineEditor(r: Routine, defRest: Int, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (Routine) -> Unit) {
    var name by remember { mutableStateOf(r.name) }
    val rows = remember { mutableStateListOf<Pair<String, String>>().apply { addAll(r.exercises.map { it.name to it.restSec.toString() }) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (r.name.isEmpty()) "Nueva rutina" else "Editar rutina") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                rows.forEachIndexed { i, (n, rest) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(n, { rows[i] = it to rest }, label = { Text("Ejercicio") }, singleLine = true, modifier = Modifier.weight(2f))
                        Spacer(Modifier.padding(2.dp))
                        NumField("Desc. s", rest, Modifier.weight(1f)) { rows[i] = n to it }
                        IconButton(onClick = { rows.removeAt(i) }) { Icon(Icons.Filled.Close, "Quitar") }
                    }
                }
                TextButton(onClick = { rows.add("" to defRest.toString()) }) { Text("+ Añadir ejercicio") }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(r.copy(name = name.trim(), exercises = rows.filter { it.first.isNotBlank() }
                    .map { RoutineExercise(it.first.trim(), it.second.toIntOrNull()?.coerceIn(10, 900) ?: defRest) }))
            }) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                if (r.name.isNotEmpty()) TextButton(onClick = onDelete) { Text("Borrar", color = Bad) }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}
