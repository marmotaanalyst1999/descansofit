package com.descanso.fit.ui

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.descanso.fit.data.Store
import com.descanso.fit.health.HealthRepo
import com.descanso.fit.rest.Notifs

@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(modifier: Modifier, onTutorial: () -> Unit) {
    val ctx = LocalContext.current
    val data by Store.data.collectAsStateWithLifecycle()
    val st = data.settings
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    var hcGranted by remember { mutableStateOf(false) }
    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { tick++ }
    LaunchedEffect(tick) { hcGranted = runCatching { HealthRepo.hasPermissions(ctx) }.getOrDefault(false) }

    // "tick" cambia al volver a la app, así se recalculan los estados de los permisos.
    val notifOk = tick.let { _ -> NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val alarmOk = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    val batteryOk = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    val hcStatus = HealthRepo.status(ctx)

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ajustes", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = onTutorial, modifier = Modifier.fillMaxWidth()) { Text("Ver el tutorial de nuevo") }

        Section("Tiempos de descanso") {
            SettingNum("Descanso por defecto (s)", st.defaultRestSec, 10..900) { v -> Store.update { it.copy(settings = it.settings.copy(defaultRestSec = v)) } }
            SettingNum("Límite máximo (s) — aviso \"te has pasado\"", st.maxRestSec, 30..1200) { v -> Store.update { it.copy(settings = it.settings.copy(maxRestSec = v)) } }
            SettingNum("Repetir aviso cada (s)", st.repeatSec, 10..300) { v -> Store.update { it.copy(settings = it.settings.copy(repeatSec = v)) } }
            SettingNum("Aviso previo (s antes, 0 = no)", st.preWarnSec, 0..60) { v -> Store.update { it.copy(settings = it.settings.copy(preWarnSec = v)) } }
        }

        Section("Permisos para funcionar en segundo plano") {
            Perm("Notificaciones", notifOk) {
                ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
            }
            Perm("Alarmas exactas", alarmOk) {
                if (Build.VERSION.SDK_INT >= 31) ctx.startActivity(
                    Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${ctx.packageName}".toUri()))
            }
            Perm("Sin restricción de batería", batteryOk) {
                ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    "package:${ctx.packageName}".toUri()))
            }
            Text("Algunas marcas (Samsung, Huawei, Oppo…) cierran apps en segundo plano. Si el aviso no llega, " +
                "busca en Ajustes del móvil > Batería la app DescansoFit y ponla en \"Sin restricciones\".",
                color = Color.Gray, fontSize = 13.sp)
        }

        Section("Redmi Watch 3 Active") {
            Text("1. Abre Mi Fitness > Perfil > tu reloj > Notificaciones de apps.\n" +
                "2. Activa las notificaciones y marca DescansoFit en la lista.\n" +
                "3. Pulsa el botón de abajo con la pantalla del móvil bloqueada: el reloj debería vibrar.",
                fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { Notifs.postAlert(ctx, 49, "¡A la serie! 💪 (prueba)", "Si ves esto en el reloj, ya está enlazado") },
                modifier = Modifier.fillMaxWidth()) { Text("Probar aviso en el reloj") }
            Text("Mi Fitness a veces solo reenvía avisos con la pantalla del móvil apagada; revisa esa opción si no llega.",
                color = Color.Gray, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Borrar el aviso = empezar serie", fontWeight = FontWeight.Bold)
                    Text("Al borrar «¡A la serie!» en el reloj (o en el móvil) se para el descanso, sin tocar el móvil.",
                        color = Color.Gray, fontSize = 13.sp)
                }
                Switch(checked = st.dismissStartsSet, onCheckedChange = { v ->
                    Store.update { it.copy(settings = it.settings.copy(dismissStartsSet = v)) }
                })
            }
            Text("Cómo probarlo: empieza un descanso corto, espera al aviso y bórralo en el reloj. Si funciona, " +
                "en la pantalla Entrenar verás «⌚ Descanso terminado al borrar el aviso». Depende de que Mi Fitness " +
                "sincronice el borrado con el móvil.", color = Color.Gray, fontSize = 13.sp)
        }

        Section("Pulso y pasos (Health Connect)") {
            when (hcStatus) {
                HealthConnectClient.SDK_AVAILABLE -> {
                    Perm("Permiso de lectura de pulso y pasos", hcGranted) { hcLauncher.launch(HealthRepo.PERMISSIONS) }
                    Text("Para que lleguen los datos del reloj: en Mi Fitness > Perfil > Ajustes / Servicios de terceros, " +
                        "activa Health Connect (o Google Fit, que también lo vuelca). Los datos aparecen cuando el reloj se sincroniza.",
                        color = Color.Gray, fontSize = 13.sp)
                }
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                    Text("Hace falta instalar o actualizar Health Connect.")
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW,
                            "market://details?id=com.google.android.apps.healthdata".toUri()))
                    }) { Text("Abrir Play Store") }
                }
                else -> Text("Health Connect no está disponible en este móvil.", color = Color.Gray)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Orange, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun Perm(label: String, ok: Boolean, fix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text((if (ok) "✅ " else "⚠️ ") + label, Modifier.weight(1f))
        if (!ok) OutlinedButton(onClick = { runCatching(fix) }) { Text("Activar") }
    }
}

@Composable
private fun SettingNum(label: String, value: Int, range: IntRange, onSet: (Int) -> Unit) {
    var txt by remember(value) { mutableStateOf(value.toString()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        NumField("", txt, Modifier.weight(0.45f)) {
            txt = it
            it.toIntOrNull()?.takeIf { v -> v in range }?.let(onSet)
        }
    }
}
