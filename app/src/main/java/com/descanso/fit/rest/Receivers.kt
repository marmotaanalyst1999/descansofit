package com.descanso.fit.rest

import android.app.Notification
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.descanso.fit.data.Store

/** Se dispara con las alarmas del descanso (aviso previo, fin de descanso y repeticiones). */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        Notifs.createChannels(ctx)
        val rest = Store.current.active?.activeRest ?: return
        // Ignora alarmas de un descanso anterior.
        if (intent.getLongExtra("token", -1) != rest.startedAt) return
        val st = Store.current.settings
        val elapsed = ((System.currentTimeMillis() - rest.startedAt) / 1000).toInt()

        when (intent.getStringExtra("kind")) {
            RestEngine.KIND_PRE -> Notifs.postPreWarn(ctx, rest.targetSec - elapsed)
            RestEngine.KIND_DUE -> {
                Notifs.postAlert(ctx, 0, "¡A la serie! 💪", "Descanso de ${Notifs.fmt(rest.targetSec)} cumplido · ${rest.exercise}", rest.startedAt)
                RestEngine.scheduleRepeat(ctx, rest.startedAt)
            }
            RestEngine.KIND_REPEAT -> {
                if (RestEngine.shouldGiveUp(rest)) return
                val n = (elapsed - rest.targetSec) / st.repeatSec.coerceAtLeast(1) + 1
                if (elapsed >= st.maxRestSec) {
                    Notifs.postAlert(ctx, n, "⚠ Te has pasado: ${Notifs.fmt(elapsed)}",
                        "Límite ${Notifs.fmt(st.maxRestSec)}. ¡Vuelve ya a ${rest.exercise}!", rest.startedAt)
                } else {
                    Notifs.postAlert(ctx, n, "Sigues descansando: ${Notifs.fmt(elapsed)}",
                        "Objetivo era ${Notifs.fmt(rest.targetSec)} · ${rest.exercise}", rest.startedAt)
                }
                RestEngine.scheduleRepeat(ctx, rest.startedAt)
            }
        }
    }
}

/** Botones de la notificación ("Serie hecha", "Empezar serie"), sin abrir la app. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        when (intent.action) {
            // Repite peso/reps de la última serie. Sin ejercicio elegido no hace nada.
            SET_DONE -> if (Store.current.active?.currentExercise != null) RestEngine.setDone(ctx, null, null)
            END_REST -> RestEngine.endRest(ctx)
            // Has borrado el aviso (en el reloj o en el móvil): cuenta como empezar la serie,
            // solo si es el aviso del descanso que sigue en curso.
            DISMISSED -> {
                val rest = Store.current.active?.activeRest ?: return
                if (!Store.current.settings.dismissStartsSet) return
                if (intent.getLongExtra("token", -1) != rest.startedAt) return
                RestEngine.endRest(ctx, byDismiss = true)
            }
        }
    }

    companion object {
        const val SET_DONE = "com.descanso.fit.SET_DONE"
        const val END_REST = "com.descanso.fit.END_REST"
        const val DISMISSED = "com.descanso.fit.ALERT_DISMISSED"
    }
}

/**
 * Al reiniciar el móvil o actualizar la app, Android borra las alarmas programadas.
 * Si había un entreno en curso, se recupera el servicio y se vuelven a programar los avisos.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Store.init(ctx)
        Notifs.createChannels(ctx)
        if (Store.current.active == null) return
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, WorkoutService::class.java)) }
        RestEngine.restoreAlarms(ctx)
    }
}

/** Servicio en primer plano: mantiene viva la app mientras hay un entreno en curso. */
class WorkoutService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this)
        Notifs.createChannels(this)
        if (Store.current.active == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val n: Notification = Notifs.buildOngoing(this)
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifs.ONGOING_ID, n, type)
        return START_STICKY
    }
}
