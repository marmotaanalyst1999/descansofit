package com.descanso.fit.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class RoutineExercise(val name: String, val restSec: Int)

data class Routine(val id: Long, val name: String, val exercises: List<RoutineExercise>)

data class SetEntry(
    val exercise: String,
    val weight: Double,
    val reps: Int,
    val at: Long,
)

data class RestEntry(
    val exercise: String,
    val startedAt: Long,
    val endedAt: Long,
    val targetSec: Int,
    /** Terminado al borrar el aviso (en el reloj o en el móvil) en vez de con el botón. */
    val byDismiss: Boolean = false,
) {
    val durationSec: Int get() = ((endedAt - startedAt) / 1000).toInt()
}

/** Descanso en curso. */
data class ActiveRest(val exercise: String, val startedAt: Long, val targetSec: Int)

data class Session(
    val id: Long,
    val start: Long,
    val end: Long? = null,
    val routineName: String? = null,
    val sets: List<SetEntry> = emptyList(),
    val rests: List<RestEntry> = emptyList(),
    /** Ejercicios de la sesión con su descanso objetivo (en orden). */
    val plan: List<RoutineExercise> = emptyList(),
    val currentExercise: String? = null,
    val activeRest: ActiveRest? = null,
) {
    val volumeKg: Double get() = sets.sumOf { it.weight * it.reps }
    fun avgRestSec(): Int = if (rests.isEmpty()) 0 else rests.sumOf { it.durationSec } / rests.size
    fun restsOver(limitSec: Int): Int = rests.count { it.durationSec > limitSec }
    fun restTargetFor(exercise: String, default: Int): Int =
        plan.firstOrNull { it.name.equals(exercise, true) }?.restSec ?: default
}

data class Settings(
    /** Descanso objetivo por defecto (segundos). */
    val defaultRestSec: Int = 90,
    /** Límite duro: a partir de aquí el aviso es "te has pasado". */
    val maxRestSec: Int = 180,
    /** Cada cuántos segundos se repite el aviso mientras sigues descansando. */
    val repeatSec: Int = 30,
    /** Aviso previo antes de que acabe el descanso (0 = desactivado). */
    val preWarnSec: Int = 10,
    /** Borrar el aviso "¡A la serie!" (en el reloj o el móvil) cuenta como empezar la serie. */
    val dismissStartsSet: Boolean = true,
    /** Ya se ha visto el tutorial de inicio. */
    val onboardingDone: Boolean = false,
)

data class AppData(
    val settings: Settings = Settings(),
    val routines: List<Routine> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val active: Session? = null,
) {
    /** Ejercicios conocidos (rutinas + historial), para sugerirlos al añadir uno. */
    fun knownExercises(): List<String> =
        (routines.flatMap { r -> r.exercises.map { it.name } } + sessions.flatMap { s -> s.sets.map { it.exercise } })
            .distinctBy { it.lowercase() }
}

/** Almacenamiento en un JSON local. Sencillo y suficiente para el volumen de datos de un usuario. */
object Store {
    private lateinit var file: File
    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> get() = _data
    val current: AppData get() = _data.value

    @Synchronized
    fun init(ctx: Context) {
        if (::file.isInitialized) return
        file = File(ctx.applicationContext.filesDir, "descansofit.json")
        _data.value = runCatching { parse(JSONObject(file.readText())) }.getOrElse { seed() }
    }

    @Synchronized
    fun update(fn: (AppData) -> AppData) {
        val next = fn(_data.value)
        _data.value = next
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(toJson(next).toString())
        tmp.renameTo(file)
    }

    private fun seed() = AppData(
        routines = listOf(
            Routine(1, "Pecho y tríceps", listOf(
                RoutineExercise("Press banca", 120),
                RoutineExercise("Press inclinado mancuernas", 90),
                RoutineExercise("Fondos", 90),
                RoutineExercise("Extensión tríceps polea", 60),
            )),
            Routine(2, "Pierna", listOf(
                RoutineExercise("Sentadilla", 150),
                RoutineExercise("Prensa", 120),
                RoutineExercise("Curl femoral", 75),
                RoutineExercise("Gemelos", 60),
            )),
        )
    )

    // ---------- JSON ----------
    private fun toJson(d: AppData) = JSONObject().apply {
        put("settings", JSONObject().apply {
            put("defaultRestSec", d.settings.defaultRestSec)
            put("maxRestSec", d.settings.maxRestSec)
            put("repeatSec", d.settings.repeatSec)
            put("preWarnSec", d.settings.preWarnSec)
            put("dismissStartsSet", d.settings.dismissStartsSet)
            put("onboardingDone", d.settings.onboardingDone)
        })
        put("routines", JSONArray(d.routines.map { r ->
            JSONObject().put("id", r.id).put("name", r.name).put("exercises", exList(r.exercises))
        }))
        put("sessions", JSONArray(d.sessions.map(::sessionJson)))
        d.active?.let { put("active", sessionJson(it)) }
    }

    private fun exList(l: List<RoutineExercise>) =
        JSONArray(l.map { JSONObject().put("name", it.name).put("restSec", it.restSec) })

    private fun sessionJson(s: Session) = JSONObject().apply {
        put("id", s.id); put("start", s.start)
        s.end?.let { put("end", it) }
        s.routineName?.let { put("routineName", it) }
        s.currentExercise?.let { put("currentExercise", it) }
        put("plan", exList(s.plan))
        put("sets", JSONArray(s.sets.map {
            JSONObject().put("exercise", it.exercise).put("weight", it.weight).put("reps", it.reps).put("at", it.at)
        }))
        put("rests", JSONArray(s.rests.map {
            JSONObject().put("exercise", it.exercise).put("startedAt", it.startedAt)
                .put("endedAt", it.endedAt).put("targetSec", it.targetSec).put("byDismiss", it.byDismiss)
        }))
        s.activeRest?.let {
            put("activeRest", JSONObject().put("exercise", it.exercise)
                .put("startedAt", it.startedAt).put("targetSec", it.targetSec))
        }
    }

    private fun parse(o: JSONObject): AppData {
        val st = o.optJSONObject("settings") ?: JSONObject()
        val def = Settings()
        return AppData(
            settings = Settings(
                st.optInt("defaultRestSec", def.defaultRestSec),
                st.optInt("maxRestSec", def.maxRestSec),
                st.optInt("repeatSec", def.repeatSec),
                st.optInt("preWarnSec", def.preWarnSec),
                st.optBoolean("dismissStartsSet", true),
                st.optBoolean("onboardingDone", false),
            ),
            routines = o.optJSONArray("routines").objs().map {
                Routine(it.getLong("id"), it.getString("name"), parseEx(it.optJSONArray("exercises")))
            },
            sessions = o.optJSONArray("sessions").objs().map(::parseSession),
            active = o.optJSONObject("active")?.let(::parseSession),
        )
    }

    private fun parseEx(a: JSONArray?) = a.objs().map { RoutineExercise(it.getString("name"), it.getInt("restSec")) }

    private fun parseSession(o: JSONObject) = Session(
        id = o.getLong("id"),
        start = o.getLong("start"),
        end = if (o.has("end")) o.getLong("end") else null,
        routineName = o.optString("routineName").ifEmpty { null },
        currentExercise = o.optString("currentExercise").ifEmpty { null },
        plan = parseEx(o.optJSONArray("plan")),
        sets = o.optJSONArray("sets").objs().map {
            SetEntry(it.getString("exercise"), it.getDouble("weight"), it.getInt("reps"), it.getLong("at"))
        },
        rests = o.optJSONArray("rests").objs().map {
            RestEntry(it.getString("exercise"), it.getLong("startedAt"), it.getLong("endedAt"), it.getInt("targetSec"),
                it.optBoolean("byDismiss", false))
        },
        activeRest = o.optJSONObject("activeRest")?.let {
            ActiveRest(it.getString("exercise"), it.getLong("startedAt"), it.getInt("targetSec"))
        },
    )

    private fun JSONArray?.objs(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
}
