package com.descanso.fit.rest

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.descanso.fit.data.ActiveRest
import com.descanso.fit.data.RestEntry
import com.descanso.fit.data.RoutineExercise
import com.descanso.fit.data.Session
import com.descanso.fit.data.SetEntry
import com.descanso.fit.data.Store
import com.descanso.fit.ui.MainActivity

/**
 * Lógica del entreno. Los avisos se programan con AlarmManager.setAlarmClock, que el sistema
 * respeta aunque el móvil esté en reposo (Doze) o estés usando otra app.
 */
object RestEngine {
    const val KIND_PRE = "pre"
    const val KIND_DUE = "due"
    const val KIND_REPEAT = "repeat"
    /** Tope de seguridad: deja de insistir tras 20 minutos de descanso. */
    private const val GIVE_UP_SEC = 20 * 60

    fun startSession(ctx: Context, routineName: String?, plan: List<RoutineExercise>) {
        val now = System.currentTimeMillis()
        Store.update {
            it.copy(active = Session(id = now, start = now, routineName = routineName, plan = plan,
                currentExercise = plan.firstOrNull()?.name))
        }
        ContextCompat.startForegroundService(ctx, Intent(ctx, WorkoutService::class.java))
    }

    fun finishSession(ctx: Context) {
        endRest(ctx)
        Store.update { d ->
            val s = d.active ?: return@update d
            val done = s.copy(end = System.currentTimeMillis(), activeRest = null)
            d.copy(active = null, sessions = if (done.sets.isEmpty()) d.sessions else listOf(done) + d.sessions)
        }
        ctx.stopService(Intent(ctx, WorkoutService::class.java))
        Notifs.cancelAlerts(ctx)
    }

    fun discardSession(ctx: Context) {
        cancelAlarms(ctx)
        Store.update { it.copy(active = null) }
        ctx.stopService(Intent(ctx, WorkoutService::class.java))
        Notifs.cancelAlerts(ctx)
    }

    fun selectExercise(ctx: Context, name: String, restSec: Int? = null) {
        Store.update { d ->
            val s = d.active ?: return@update d
            val plan = if (s.plan.any { it.name.equals(name, true) }) {
                if (restSec == null) s.plan
                else s.plan.map { if (it.name.equals(name, true)) it.copy(restSec = restSec) else it }
            } else s.plan + RoutineExercise(name, restSec ?: d.settings.defaultRestSec)
            d.copy(active = s.copy(currentExercise = name, plan = plan))
        }
        Notifs.refreshOngoing(ctx)
    }

    /** Registra la serie y arranca el descanso. */
    fun setDone(ctx: Context, weight: Double?, reps: Int?) {
        val now = System.currentTimeMillis()
        var started: ActiveRest? = null
        Store.update { d ->
            val s = d.active ?: return@update d
            if (s.activeRest != null) return@update d
            val ex = s.currentExercise ?: "Ejercicio"
            val last = s.sets.lastOrNull { it.exercise == ex }
            val set = SetEntry(ex, weight ?: last?.weight ?: 0.0, reps ?: last?.reps ?: 0, now)
            val rest = ActiveRest(ex, now, s.restTargetFor(ex, d.settings.defaultRestSec))
            started = rest
            d.copy(active = s.copy(sets = s.sets + set, activeRest = rest))
        }
        started?.let { scheduleFor(ctx, it) }
        Notifs.refreshOngoing(ctx)
    }

    /** Termina el descanso: empiezas la siguiente serie. */
    fun endRest(ctx: Context, byDismiss: Boolean = false) {
        val now = System.currentTimeMillis()
        Store.update { d ->
            val s = d.active ?: return@update d
            val r = s.activeRest ?: return@update d
            d.copy(active = s.copy(activeRest = null,
                rests = s.rests + RestEntry(r.exercise, r.startedAt, now, r.targetSec, byDismiss)))
        }
        cancelAlarms(ctx)
        Notifs.cancelAlerts(ctx)
        Notifs.refreshOngoing(ctx)
    }

    /** Alarga o acorta el descanso en curso (solo antes de que se cumpla). */
    fun adjustRest(ctx: Context, deltaSec: Int) {
        var updated: ActiveRest? = null
        Store.update { d ->
            val s = d.active ?: return@update d
            val r = s.activeRest ?: return@update d
            val elapsed = ((System.currentTimeMillis() - r.startedAt) / 1000).toInt()
            val target = (r.targetSec + deltaSec).coerceAtLeast(elapsed + 5).coerceAtLeast(10)
            updated = r.copy(targetSec = target)
            d.copy(active = s.copy(activeRest = updated))
        }
        updated?.let { cancelAlarms(ctx); scheduleFor(ctx, it) }
        Notifs.refreshOngoing(ctx)
    }

    fun deleteSet(ctx: Context, set: SetEntry) {
        Store.update { d ->
            val s = d.active ?: return@update d
            d.copy(active = s.copy(sets = s.sets - set))
        }
        Notifs.refreshOngoing(ctx)
    }

    // ---------- Alarmas ----------
    private fun scheduleFor(ctx: Context, r: ActiveRest) {
        val st = Store.current.settings
        val dueAt = r.startedAt + r.targetSec * 1000L
        if (st.preWarnSec in 1 until r.targetSec && dueAt - st.preWarnSec * 1000L > System.currentTimeMillis()) {
            schedule(ctx, 1, dueAt - st.preWarnSec * 1000L, KIND_PRE, r.startedAt)
        }
        schedule(ctx, 2, dueAt, KIND_DUE, r.startedAt)
    }

    /** Vuelve a programar los avisos del descanso en curso (tras reinicio o actualización). */
    fun restoreAlarms(ctx: Context) {
        val r = Store.current.active?.activeRest ?: return
        if (System.currentTimeMillis() < r.startedAt + r.targetSec * 1000L) scheduleFor(ctx, r)
        else schedule(ctx, 3, System.currentTimeMillis() + 5_000, KIND_REPEAT, r.startedAt)
    }

    fun scheduleRepeat(ctx: Context, restStartedAt: Long) {
        schedule(ctx, 3, System.currentTimeMillis() + Store.current.settings.repeatSec * 1000L, KIND_REPEAT, restStartedAt)
    }

    fun shouldGiveUp(r: ActiveRest) = (System.currentTimeMillis() - r.startedAt) / 1000 > GIVE_UP_SEC

    private fun pi(ctx: Context, req: Int, kind: String, token: Long) = PendingIntent.getBroadcast(
        ctx, req,
        Intent(ctx, AlertReceiver::class.java).setAction("com.descanso.fit.ALERT.$req")
            .putExtra("kind", kind).putExtra("token", token),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun schedule(ctx: Context, req: Int, at: Long, kind: String, token: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val op = pi(ctx, req, kind, token)
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (canExact) {
                val show = PendingIntent.getActivity(ctx, 9, Intent(ctx, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE)
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), op)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        }
    }

    fun cancelAlarms(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        for ((req, kind) in listOf(1 to KIND_PRE, 2 to KIND_DUE, 3 to KIND_REPEAT)) {
            am.cancel(pi(ctx, req, kind, 0))
        }
    }
}
