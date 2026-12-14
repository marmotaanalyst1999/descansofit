package com.descanso.fit.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.descanso.fit.data.Store
import com.descanso.fit.rest.Notifs
import com.descanso.fit.rest.WorkoutService

val Orange = Color(0xFFFF7A1A)
val Ok = Color(0xFF3DDC84)
val Warn = Color(0xFFFFC233)
val Bad = Color(0xFFFF4D4D)

class MainActivity : ComponentActivity() {
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        Notifs.createChannels(this)
        enableEdgeToEdge()
        // La primera vez los permisos se piden dentro del tutorial, explicando para qué sirven.
        if (Build.VERSION.SDK_INT >= 33 && Store.current.settings.onboardingDone) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        // Si había un entreno en curso (p. ej. tras reiniciar), recupera el servicio.
        if (Store.current.active != null) {
            ContextCompat.startForegroundService(this, Intent(this, WorkoutService::class.java))
        }
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Orange,
                    onPrimary = Color.Black,
                    secondary = Orange,
                    background = Color(0xFF111418),
                    surface = Color(0xFF111418),
                    surfaceVariant = Color(0xFF1E232A),
                )
            ) { App() }
        }
    }
}

@Composable
fun App() {
    val data by Store.data.collectAsStateWithLifecycle()
    var showTutorial by rememberSaveable { mutableStateOf(false) }
    if (!data.settings.onboardingDone || showTutorial) {
        OnboardingScreen(onDone = {
            showTutorial = false
            Store.update { it.copy(settings = it.settings.copy(onboardingDone = true)) }
        })
        return
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        "Entrenar" to Icons.Filled.FitnessCenter,
        "Rutinas" to Icons.Filled.ListAlt,
        "Historial" to Icons.Filled.History,
        "Ajustes" to Icons.Filled.Settings,
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icon, null) }, label = { Text(label) }
                    )
                }
            }
        }
    ) { pad ->
        val m = Modifier.padding(pad)
        when (tab) {
            0 -> TrainScreen(m, onHelp = { showTutorial = true })
            1 -> RoutinesScreen(m, onStarted = { tab = 0 })
            2 -> HistoryScreen(m)
            else -> SettingsScreen(m, onTutorial = { showTutorial = true })
        }
    }
}
