package com.descanso.fit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.descanso.fit.data.ActiveRest
import com.descanso.fit.data.AppData
import com.descanso.fit.data.Session
import com.descanso.fit.data.Settings
import com.descanso.fit.data.Store
import com.descanso.fit.rest.Notifs.fmt
import com.descanso.fit.rest.RestEngine
import kotlinx.coroutines.delay

@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    return now
}

@Composable
fun TrainScreen(modifier: Modifier, onHelp: () -> Unit) {
    val data by Store.data.collectAsStateWithLifecycle()
    val s = data.active
    if (s == null) NoSession(modifier, data, onHelp)
    else ActiveSession(modifier, s, data, onHelp)
}

// ============================ SIN ENTRENO ============================

@Composable
private fun NoSession(modifier: Modifier, data: AppData, onHelp: () -> Unit) {
    val ctx = LocalContext.current
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("DescansoFit", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Orange)
                    Text("¿Qué entrenamos hoy?", color = Color.Gray)
                }
                IconButton(onClick = onHelp) { Icon(Icons.AutoMirrored.Filled.HelpOutline, "Ver tutorial", tint = Color.Gray) }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Así funciona", color = Orange, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    CycleStep(1, "Elige ejercicio", "o empieza una rutina")
                    CycleStep(2, "Haz la serie", "y pulsa TERMINÉ LA SERIE")
                    CycleStep(3, "Descansa", "te avisamos en el móvil y en el reloj")
                }
            }
        }
        if (data.routines.isNotEmpty()) {
            item { Text("Empieza una rutina", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 4.dp)) }
            items(data.routines, key = { it.id }) { r ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(r.exercises.joinToString(" · ") { it.name }, color = Color.Gray, fontSize = 13.sp, maxLines = 2)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { RestEngine.startSession(ctx, r.name, r.exercises) }) { Text("Empezar") }
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { RestEngine.startSession(ctx, null, emptyList()) },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) { Text("Entreno libre (eliges los ejercicios sobre la marcha)") }
            Text("Puedes crear tus propias rutinas en la pestaña Rutinas.", color = Color.Gray, fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
        }
    }
}

// ============================ ENTRENO EN CURSO ============================

@Composable
private fun ActiveSession(modifier: Modifier, s: Session, data: AppData, onHelp: () -> Unit) {
    val ctx = LocalContext.current
    val st = data.settings
    val now = rememberNow()
    var confirmEnd by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val rest = s.activeRest
    val phase = when {
        rest != null -> 2
        s.currentExercise == null || picking -> 0
        else -> 1
    }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.routineName ?: "Entreno libre", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("⏱ ${fmtLong((now - s.start) / 1000)} · ${s.sets.size} series · ${"%.0f".format(s.volumeKg)} kg",
                        color = Color.Gray, fontSize = 13.sp)
                }
                IconButton(onClick = onHelp) { Icon(Icons.AutoMirrored.Filled.HelpOutline, "Ver tutorial", tint = Color.Gray) }
                OutlinedButton(onClick = { confirmEnd = true }) { Text("Terminar") }
            }
            Spacer(Modifier.height(12.dp))
            PhaseBar(phase)
            Spacer(Modifier.height(12.dp))
            when (phase) {
                0 -> ExercisePicker(s, data, canCancel = s.currentExercise != null, onDone = { picking = false })
                1 -> SetCard(s, st, now, onChange = { picking = true })
                else -> RestCard(rest!!, s, st, now)
            }
            Spacer(Modifier.height(20.dp))
            if (s.sets.isNotEmpty()) Text("Series de hoy", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        s.sets.groupBy { it.exercise }.forEach { (ex, sets) ->
            item(key = "h-$ex") { Text(ex, color = Orange, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp)) }
            items(sets.withIndex().reversed().toList(), key = { it.value.at }) { (i, set) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Serie ${i + 1}", color = Color.Gray, modifier = Modifier.width(70.dp))
                    Text("${fmtW(set.weight)} kg × ${set.reps}", Modifier.weight(1f))
                    IconButton(onClick = { RestEngine.deleteSet(ctx, set) }) {
                        Icon(Icons.Filled.Close, "Borrar serie", tint = Color.Gray)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("¿Terminar entreno?") },
            text = { Text(if (s.sets.isEmpty()) "No has registrado series, así que no se guardará nada."
                else "Se guardará en el Historial con ${s.sets.size} series.") },
            confirmButton = { TextButton(onClick = { confirmEnd = false; RestEngine.finishSession(ctx) }) { Text("Guardar y terminar") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmEnd = false; RestEngine.discardSession(ctx) }) { Text("Descartar", color = Bad) }
                    TextButton(onClick = { confirmEnd = false }) { Text("Seguir") }
                }
            }
        )
    }
}

/** Barra de pasos: ① Ejercicio → ② Serie → ③ Descanso. */
@Composable
private fun PhaseBar(phase: Int) {
    val labels = listOf("Ejercicio", "Serie", "Descanso")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { i, l ->
            val active = i == phase
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (active) Orange else MaterialTheme.colorScheme.surfaceVariant)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${i + 1}  $l", color = if (active) Color.Black else Color.Gray,
                    fontWeight = if (active) FontWeight.Black else FontWeight.Normal, fontSize = 14.sp)
            }
            if (i < labels.lastIndex) Text(" › ", color = Color.Gray)
        }
    }
}

@Composable
private fun StepTitle(n: Int, text: String, sub: String? = null) {
    Text("PASO $n", color = Orange, fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 13.sp)
    Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    sub?.let { Text(it, color = Color.Gray, fontSize = 14.sp) }
}

// ---------- Paso 1: ejercicio ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExercisePicker(s: Session, data: AppData, canCancel: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    val inPlan = s.plan.map { it.name }
    val suggestions = data.knownExercises().filter { k -> inPlan.none { it.equals(k, true) } }
        .filter { name.isBlank() || it.contains(name.trim(), true) }.take(12)
    fun pick(n: String) { if (n.isNotBlank()) { RestEngine.selectExercise(ctx, n.trim()); onDone() } }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            StepTitle(1, "¿Qué ejercicio vas a hacer?", "Tócalo en la lista o escribe uno nuevo.")
            if (s.plan.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("De este entreno", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                s.plan.forEach { p ->
                    val done = s.sets.count { it.exercise == p.name }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.Bold)
                            Text(if (done == 0) "Sin empezar · descanso ${fmt(p.restSec)}" else "$done series hechas · descanso ${fmt(p.restSec)}",
                                color = if (done == 0) Color.Gray else Ok, fontSize = 13.sp)
                        }
                        TextButton(onClick = { pick(p.name) }) { Text(if (s.currentExercise == p.name) "Seguir" else "Elegir") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                name, { name = it }, label = { Text("Escribe un ejercicio nuevo") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { pick(name) }),
                trailingIcon = { if (name.isNotBlank()) TextButton(onClick = { pick(name) }) { Text("Añadir") } }
            )
            if (suggestions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Sugerencias", color = Color.Gray, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { AssistChip(onClick = { pick(it) }, label = { Text(it) }) }
                }
            }
            if (canCancel) TextButton(onClick = onDone, modifier = Modifier.align(Alignment.End)) { Text("Cancelar") }
        }
    }
}

// ---------- Paso 2: serie ----------
@Composable
private fun SetCard(s: Session, st: Settings, now: Long, onChange: () -> Unit) {
    val ctx = LocalContext.current
    val ex = s.currentExercise ?: return
    val doneSets = s.sets.count { it.exercise == ex }
    val last = s.sets.lastOrNull { it.exercise == ex }
    var weight by remember(ex, s.sets.size) { mutableStateOf(last?.weight?.let(::fmtW) ?: "") }
    var reps by remember(ex, s.sets.size) { mutableStateOf(last?.reps?.toString() ?: "") }
    val restSec = s.restTargetFor(ex, st.defaultRestSec)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            val lastRest = s.rests.lastOrNull()
            if (lastRest != null && lastRest.byDismiss && now - lastRest.endedAt < 90_000) {
                Text("⌚ Descanso terminado al borrar el aviso (${fmt(lastRest.durationSec)})",
                    color = Ok, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(Ok.copy(alpha = 0.12f)).padding(10.dp))
                Spacer(Modifier.height(10.dp))
            }
            StepTitle(2, "Haz tu serie ahora", "Cuando la termines, apunta peso y reps y pulsa el botón naranja.")
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(ex, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("Serie ${doneSets + 1}" + (last?.let { " · la anterior: ${fmtW(it.weight)} kg × ${it.reps}" } ?: ""),
                        color = Color.Gray, fontSize = 14.sp)
                }
                TextButton(onClick = onChange) { Text("Cambiar\nejercicio", textAlign = TextAlign.Center, fontSize = 13.sp) }
            }
            Spacer(Modifier.height(12.dp))
            Stepper("Peso (kg)", weight, step = 2.5, decimal = true) { weight = it }
            Spacer(Modifier.height(8.dp))
            Stepper("Repeticiones", reps, step = 1.0) { reps = it }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Descanso después:", color = Color.Gray, modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = { RestEngine.selectExercise(ctx, ex, (restSec - 15).coerceAtLeast(15)) }) {
                    Icon(Icons.Filled.Remove, "Menos descanso")
                }
                Text(fmt(restSec), fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                FilledTonalIconButton(onClick = { RestEngine.selectExercise(ctx, ex, (restSec + 15).coerceAtMost(900)) }) {
                    Icon(Icons.Filled.Add, "Más descanso")
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { RestEngine.setDone(ctx, weight.replace(',', '.').toDoubleOrNull() ?: 0.0, reps.toIntOrNull() ?: 0) },
                modifier = Modifier.fillMaxWidth().height(76.dp), shape = RoundedCornerShape(18.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TERMINÉ LA SERIE", fontSize = 21.sp, fontWeight = FontWeight.Black)
                    Text("empieza el descanso de ${fmt(restSec)}", fontSize = 13.sp)
                }
            }
            Text("💡 También puedes pulsar «Serie hecha» en la notificación sin abrir la app (repite peso y reps).",
                color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Campo numérico con botones − y + grandes, cómodo con las manos ocupadas. */
@Composable
private fun Stepper(label: String, value: String, step: Double, decimal: Boolean = false, onChange: (String) -> Unit) {
    fun bump(sign: Int) {
        val v = (value.replace(',', '.').toDoubleOrNull() ?: 0.0) + sign * step
        onChange(fmtW(v.coerceAtLeast(0.0)))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { bump(-1) }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Remove, "Menos") }
        OutlinedTextField(
            value, onChange, singleLine = true, modifier = Modifier.width(96.dp).padding(horizontal = 6.dp),
            textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.Bold),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            placeholder = { Text("0", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
        )
        FilledTonalIconButton(onClick = { bump(1) }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Add, "Más") }
    }
}

// ---------- Paso 3: descanso ----------
@Composable
private fun RestCard(rest: ActiveRest, s: Session, st: Settings, now: Long) {
    val ctx = LocalContext.current
    val elapsed = ((now - rest.startedAt) / 1000).toInt().coerceAtLeast(0)
    val left = rest.targetSec - elapsed
    val color = when {
        left > 0 -> Ok
        elapsed < st.maxRestSec -> Warn
        else -> Bad
    }
    val nextSet = s.sets.count { it.exercise == rest.exercise } + 1
    val last = s.sets.lastOrNull { it.exercise == rest.exercise }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth()) {
                StepTitle(3, when {
                    left > 0 -> "Descansa"
                    elapsed < st.maxRestSec -> "¡Se acabó el descanso!"
                    else -> "Te has pasado del límite"
                }, if (left > 0) "Puedes bloquear el móvil o usar otra app: te avisaremos."
                   else "Vuelve a la serie y pulsa EMPEZAR SERIE.")
            }
            Spacer(Modifier.height(16.dp))
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { (elapsed.toFloat() / rest.targetSec).coerceIn(0f, 1f) }, modifier = Modifier.size(210.dp),
                    color = color, strokeWidth = 12.dp, trackColor = Color(0xFF2A3038)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (left > 0) "quedan" else "pasados", color = Color.Gray)
                    Text(fmt(kotlin.math.abs(left)), fontSize = 60.sp, fontWeight = FontWeight.Bold, color = if (left > 0) Color.White else color)
                    Text("de ${fmt(rest.targetSec)}", color = Color.Gray)
                }
            }
            if (left > 0) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { RestEngine.adjustRest(ctx, -15) }) { Text("−15 s") }
                    OutlinedButton(onClick = { RestEngine.adjustRest(ctx, 30) }) { Text("+30 s") }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Orange))
                Spacer(Modifier.width(10.dp))
                Text("Siguiente: ${rest.exercise} · serie $nextSet" + (last?.let { " · ${fmtW(it.weight)} kg × ${it.reps}" } ?: ""),
                    fontSize = 14.sp)
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { RestEngine.endRest(ctx) }, modifier = Modifier.fillMaxWidth().height(76.dp),
                shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = color)
            ) { Text("EMPEZAR SERIE", fontSize = 22.sp, fontWeight = FontWeight.Black) }
            Text("Límite: ${fmt(st.maxRestSec)}. Si sigues descansando, el aviso se repite cada ${st.repeatSec} s.",
                color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
fun NumField(label: String, value: String, modifier: Modifier, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier, textStyle = MaterialTheme.typography.titleMedium
    )
}

fun fmtW(w: Double): String = if (w % 1.0 == 0.0) w.toInt().toString() else "%.1f".format(w)
fun fmtLong(sec: Long): String = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60)
    else "%d:%02d".format(sec / 60, sec % 60)
