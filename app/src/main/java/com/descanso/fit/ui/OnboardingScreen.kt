package com.descanso.fit.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch

private const val PAGES = 5

/** Tutorial de inicio. Se muestra la primera vez y se puede repetir con el botón "?". */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
            if (pager.currentPage < PAGES - 1) TextButton(onClick = onDone) { Text("Saltar", color = Color.Gray) }
            else Spacer(Modifier.height(48.dp))
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (page) {
                    0 -> Page(Icons.Filled.Timer, "Que no se te vaya el tiempo",
                        "DescansoFit cronometra tus descansos entre series y te avisa cuando toca volver, " +
                            "en el móvil y en tu Redmi Watch. Así no descansas 4 minutos sin darte cuenta.")
                    1 -> {
                        Page(Icons.Filled.FitnessCenter, "Cómo se usa", "Solo hay un ciclo que repetir:")
                        Spacer(Modifier.height(16.dp))
                        CycleStep(1, "Elige el ejercicio", "o empieza una rutina que ya lo trae")
                        CycleStep(2, "Haz tu serie", "y al terminar pulsa  TERMINÉ LA SERIE")
                        CycleStep(3, "Descansa", "la cuenta atrás va sola; te avisa al acabar")
                        CycleStep(4, "Pulsa EMPEZAR SERIE", "y vuelve al paso 2")
                    }
                    2 -> Page(Icons.Filled.NotificationsActive, "Funciona con el móvil bloqueado",
                        "Puedes cerrar la app, ver Instagram o bloquear la pantalla: el cronómetro sigue en la " +
                            "notificación.\n\nDesde la propia notificación puedes pulsar «Serie hecha» y «Empezar serie» " +
                            "sin abrir la app.\n\nSi sigues descansando, el aviso se repite cada 30 s, y cuando pasas el " +
                            "límite te avisa de que «te has pasado».")
                    3 -> {
                        Page(Icons.Filled.Watch, "Enlaza tu Redmi Watch",
                            "El reloj vibra con los avisos gracias a Mi Fitness. Configúralo una vez:")
                        Spacer(Modifier.height(16.dp))
                        CycleStep(1, "Abre Mi Fitness", "Perfil → tu reloj")
                        CycleStep(2, "Notificaciones de apps", "actívalas")
                        CycleStep(3, "Marca DescansoFit", "en la lista de apps")
                        Text("Luego puedes probarlo en Ajustes → «Probar aviso en el reloj».",
                            color = Color.Gray, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    }
                    else -> PermissionsPage()
                }
            }
        }
        // Puntos + botón
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(PAGES) { i ->
                    Box(Modifier.size(if (i == pager.currentPage) 22.dp else 8.dp, 8.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) Orange else Color(0xFF3A414B)))
                }
            }
            val last = pager.currentPage == PAGES - 1
            Button(onClick = {
                if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }) { Text(if (last) "¡Empezar!" else "Siguiente") }
        }
    }
}

@Composable
private fun Page(icon: ImageVector, title: String, text: String) {
    Box(Modifier.size(96.dp).clip(CircleShape).background(Orange.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Orange, modifier = Modifier.size(52.dp))
    }
    Spacer(Modifier.height(24.dp))
    Text(title, fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    Spacer(Modifier.height(12.dp))
    Text(text, fontSize = 16.sp, color = Color(0xFFC9CED6), textAlign = TextAlign.Center, lineHeight = 22.sp)
}

@Composable
fun CycleStep(n: Int, title: String, sub: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Orange), contentAlignment = Alignment.Center) {
            Text("$n", color = Color.Black, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold)
            Text(sub, color = Color.Gray, fontSize = 13.sp)
        }
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun PermissionsPage() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val notifOk = tick.let { _ -> NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val batteryOk = tick.let { _ -> ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }

    Page(Icons.Filled.Layers, "Último paso: permisos",
        "Sin estos dos permisos el móvil puede cortar los avisos cuando la app está en segundo plano.")
    Spacer(Modifier.height(20.dp))
    PermRow("Notificaciones", "para avisarte a ti y al reloj", notifOk) {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
    }
    PermRow("Batería sin restricciones", "para que no cierre la app", batteryOk) {
        runCatching {
            ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                "package:${ctx.packageName}".toUri()))
        }
    }
}

@Composable
private fun PermRow(title: String, sub: String, ok: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(sub, color = Color.Gray, fontSize = 13.sp)
        }
        if (ok) Text("✅ Listo", color = Ok, fontWeight = FontWeight.Bold)
        else OutlinedButton(onClick = onClick) { Text("Activar") }
    }
}
