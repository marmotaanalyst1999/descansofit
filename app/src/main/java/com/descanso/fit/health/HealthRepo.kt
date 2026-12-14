package com.descanso.fit.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class HeartStats(val avg: Int, val min: Int, val max: Int, val samples: Int)

/**
 * Lee pulso y pasos de Health Connect. El Redmi Watch 3 Active no tiene API pública:
 * los datos llegan a Health Connect solo si Mi Fitness los sincroniza (o vía Google Fit),
 * y normalmente con retraso (cuando el reloj se sincroniza con el móvil).
 */
object HealthRepo {
    val PERMISSIONS = setOf(
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
    )

    fun status(ctx: Context): Int = HealthConnectClient.getSdkStatus(ctx)
    fun available(ctx: Context) = status(ctx) == HealthConnectClient.SDK_AVAILABLE

    private fun client(ctx: Context) = HealthConnectClient.getOrCreate(ctx)

    suspend fun hasPermissions(ctx: Context): Boolean =
        available(ctx) && client(ctx).permissionController.getGrantedPermissions().containsAll(PERMISSIONS)

    suspend fun heartRate(ctx: Context, start: Long, end: Long): HeartStats? {
        val res = client(ctx).readRecords(
            ReadRecordsRequest(
                HeartRateRecord::class,
                TimeRangeFilter.between(Instant.ofEpochMilli(start), Instant.ofEpochMilli(end))
            )
        )
        val bpm = res.records.flatMap { r -> r.samples.map { it.beatsPerMinute.toInt() } }
        if (bpm.isEmpty()) return null
        return HeartStats(bpm.average().toInt(), bpm.min(), bpm.max(), bpm.size)
    }

    suspend fun stepsToday(ctx: Context): Long {
        val zone = ZoneId.systemDefault()
        val start = LocalDate.now().atStartOfDay(zone).toInstant()
        val res = client(ctx).aggregate(
            AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(start, Instant.now()))
        )
        return res[StepsRecord.COUNT_TOTAL] ?: 0L
    }
}
