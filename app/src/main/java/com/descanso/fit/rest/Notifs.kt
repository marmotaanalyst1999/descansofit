package com.descanso.fit.rest

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.descanso.fit.R
import com.descanso.fit.data.Store
import com.descanso.fit.ui.MainActivity

object Notifs {
    const val CH_ONGOING = "entreno_en_curso"
    const val CH_ALERT = "aviso_descanso"
    const val CH_PREWARN = "aviso_previo"
    const val ONGOING_ID = 1
    private const val ALERT_BASE_ID = 1000

    private val VIBRATION = longArrayOf(0, 600, 250, 600, 250, 900)

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "Entreno en curso", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Cronómetro de descanso permanente mientras entrenas"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, "¡Vuelve a la serie!", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Aviso cuando se acaba el descanso. Actívalo en Mi Fitness para que vibre el reloj."
                enableVibration(true)
                vibrationPattern = VIBRATION
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                )
                setBypassDnd(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_PREWARN, "Aviso previo", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Aviso unos segundos antes de que se acabe el descanso"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 200)
            }
        )
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun action(ctx: Context, act: String, req: Int) = PendingIntent.getBroadcast(
        ctx, req, Intent(ctx, ActionReceiver::class.java).setAction(act),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun buildOngoing(ctx: Context): android.app.Notification {
        val s = Store.current.active
        val rest = s?.activeRest
        val b = NotificationCompat.Builder(ctx, CH_ONGOING)
            .setSmallIcon(R.drawable.ic_notif)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openApp(ctx))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (rest != null) {
            b.setContentTitle("Descansando · objetivo ${fmt(rest.targetSec)}")
                .setContentText("Después de: ${rest.exercise}")
                .setUsesChronometer(true)
                .setWhen(rest.startedAt)
                .setShowWhen(true)
                .addAction(0, "▶ Empezar serie", action(ctx, ActionReceiver.END_REST, 1))
        } else if (s?.currentExercise == null) {
            b.setContentTitle("Entreno en curso")
                .setContentText("Abre la app y elige el ejercicio")
                .setUsesChronometer(true)
                .setWhen(s?.start ?: System.currentTimeMillis())
        } else {
            b.setContentTitle("En serie: ${s.currentExercise}")
                .setContentText("${s.sets.size} series hechas · pulsa al terminar la serie")
                .setUsesChronometer(true)
                .setWhen(s.start)
                .addAction(0, "✓ Serie hecha → descansar", action(ctx, ActionReceiver.SET_DONE, 2))
        }
        return b.build()
    }

    fun refreshOngoing(ctx: Context) {
        if (Store.current.active == null) return
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return
        try {
            NotificationManagerCompat.from(ctx).notify(ONGOING_ID, buildOngoing(ctx))
        } catch (_: SecurityException) {}
    }

    /**
     * Aviso fuerte. Cada aviso usa un id nuevo (y se borra el anterior) para que Mi Fitness
     * lo trate como notificación nueva y la reenvíe al reloj cada vez.
     */
    /**
     * @param restToken inicio del descanso al que pertenece el aviso. Si no es null, borrar el aviso
     * (en el móvil o en el reloj, que Mi Fitness sincroniza) termina ese descanso.
     */
    fun postAlert(ctx: Context, n: Int, title: String, text: String, restToken: Long? = null) {
        val nm = NotificationManagerCompat.from(ctx)
        cancelAlerts(ctx)
        val notif = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(VIBRATION)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(0, "▶ Empezar serie", action(ctx, ActionReceiver.END_REST, 3))
            .apply {
                if (restToken != null) setDeleteIntent(PendingIntent.getBroadcast(
                    ctx, 4,
                    Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.DISMISSED)
                        .putExtra("token", restToken),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                ))
            }
            .build()
        try { nm.notify(ALERT_BASE_ID + (n % 50), notif) } catch (_: SecurityException) {}
        vibrate(ctx)
    }

    fun postPreWarn(ctx: Context, secLeft: Int) {
        val notif = NotificationCompat.Builder(ctx, CH_PREWARN)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Prepárate: quedan $secLeft s")
            .setContentText("Coge posición para la siguiente serie")
            .setAutoCancel(true)
            .setTimeoutAfter((secLeft + 5) * 1000L)
            .setContentIntent(openApp(ctx))
            .build()
        try { NotificationManagerCompat.from(ctx).notify(ALERT_BASE_ID - 1, notif) } catch (_: SecurityException) {}
    }

    fun cancelAlerts(ctx: Context) {
        val nm = NotificationManagerCompat.from(ctx)
        for (i in -1 until 50) nm.cancel(ALERT_BASE_ID + i)
    }

    private fun vibrate(ctx: Context) {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31)
            ctx.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
        v.vibrate(VibrationEffect.createWaveform(VIBRATION, -1))
    }

    fun fmt(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)
}
