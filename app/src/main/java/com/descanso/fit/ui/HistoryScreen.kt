package com.descanso.fit.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.descanso.fit.data.Session
import com.descanso.fit.data.Store
import com.descanso.fit.health.HealthRepo
import com.descanso.fit.rest.Notifs.fmt
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(modifier: Modifier) {
    val ctx = LocalContext.current
    val data by Store.data.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<Session?>(null) }
    var steps by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf<Session?>(null) }

    LaunchedEffect(Unit) {
        steps = runCatching { if (HealthRepo.hasPermissions(ctx)) HealthRepo.stepsToday(ctx) else null }.getOrNull()
    }

    val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
    val week = data.sessions.filter { it.start >= weekAgo }
    val allRests = data.sessions.flatMap { it.rests }
    val limit = data.settings.maxRestSec
    val onTime = allRests.count { it.durationSec <= it.targetSec + 15 }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Historial", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp)) }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Últimos 7 días", color = Orange, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Stat("Entrenos", "${week.size}", Modifier.weight(1f))
                        Stat("Series", "${week.sumOf { it.sets.size }}", Modifier.weight(1f))
                        Stat("Volumen", "${"%.0f".format(week.sumOf { it.volumeKg })} kg", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Disciplina de descanso (total)", color = Orange, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Stat("Media", if (allRests.isEmpty()) "–" else fmt(allRests.sumOf { it.durationSec } / allRests.size), Modifier.weight(1f))
                        Stat("A tiempo", if (allRests.isEmpty()) "–" else "${onTime * 100 / allRests.size}%", Modifier.weight(1f))
                        Stat("> ${fmt(limit)}", "${allRests.count { it.durationSec > limit }}", Modifier.weight(1f),
                            if (allRests.any { it.durationSec > limit }) Bad else null)
                    }
                    steps?.let {
                        Spacer(Modifier.height(12.dp))
                        Text("Pasos hoy (reloj vía Health Connect): $it", color = Color.Gray)
                    }
                }
            }
        }
        if (data.sessions.isEmpty()) item { Text("Aún no hay entrenos guardados.", color = Color.Gray) }
        items(data.sessions, key = { it.id }) { s ->
            Card(Modifier.fillMaxWidth().clickable { open = s }) {
                Column(Modifier.padding(16.dp)) {
                    Text("${dateFmt(s.start)} · ${s.routineName ?: "Entreno libre"}", fontWeight = FontWeight.Bold)
                    Text("${fmtLong(((s.end ?: s.start) - s.start) / 1000)} · ${s.sets.size} series · ${"%.0f".format(s.volumeKg)} kg · descanso medio ${fmt(s.avgRestSec())}",
                        color = Color.Gray, fontSize = 14.sp)
                    val over = s.restsOver(limit)
                    if (over > 0) Text("$over descanso(s) por encima de ${fmt(limit)}", color = Bad, fontSize = 13.sp)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    open?.let { s -> SessionDetail(s, limit, onDismiss = { open = null }, onDelete = { open = null; confirmDelete = s }) }
    confirmDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("¿Borrar este entreno?") },
            text = { Text("${dateFmt(s.start)} · no se puede deshacer.") },
            confirmButton = { TextButton(onClick = {
                Store.update { d -> d.copy(sessions = d.sessions.filter { it.id != s.id }) }; confirmDelete = null
            }) { Text("Borrar", color = Bad) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun SessionDetail(s: Session, limit: Int, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var hr by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.routineName ?: "Entreno libre") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(dateFmt(s.start), color = Color.Gray)
                s.sets.groupBy { it.exercise }.forEach { (ex, sets) ->
                    run {
                        Text(ex, color = Orange, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                        Text(sets.joinToString("  ·  ") { "${fmtW(it.weight)}×${it.reps}" })
                        val rests = s.rests.filter { it.exercise == ex }
                        if (rests.isNotEmpty()) Text(
                            "Descansos: " + rests.joinToString(" ") { fmt(it.durationSec) + if (it.byDismiss) "⌚" else "" },
                            color = if (rests.any { it.durationSec > limit }) Bad else Color.Gray, fontSize = 13.sp
                        )
                    }
                }
                run {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            hr = runCatching {
                                if (!HealthRepo.hasPermissions(ctx)) "Da permiso a Health Connect en Ajustes."
                                else HealthRepo.heartRate(ctx, s.start, s.end ?: System.currentTimeMillis())
                                    ?.let { "Pulso: media ${it.avg} · mín ${it.min} · máx ${it.max} lpm (${it.samples} medidas)" }
                                    ?: "No hay pulso en Health Connect para esa hora. Sincroniza el reloj en Mi Fitness y vuelve a probar."
                            }.getOrElse { "Error leyendo Health Connect: ${it.message}" }
                        }
                    }) { Text("❤ Cargar pulso del reloj") }
                    hr?.let { Text(it, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        dismissButton = { TextButton(onClick = onDelete) { Text("Borrar", color = Bad) } }
    )
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, color: Color? = null) {
    Column(modifier) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color ?: Color.Unspecified)
        Text(label, color = Color.Gray, fontSize = 12.sp)
    }
}

private fun dateFmt(ms: Long) = SimpleDateFormat("EEE d MMM, HH:mm", Locale.forLanguageTag("es-ES")).format(Date(ms))
