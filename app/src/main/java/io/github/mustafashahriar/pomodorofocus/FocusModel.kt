package io.github.mustafashahriar.pomodorofocus

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.DateTimeException
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.max

enum class TimerPhase(val label: String, val durationSetting: (FocusSettings) -> Int) {
    IDLE("Ready to focus", { it.workMinutes }),
    FOCUS("Focus time", { it.workMinutes }),
    SHORT_BREAK("Short break", { it.shortBreakMinutes }),
    LONG_BREAK("Long break", { it.longBreakMinutes })
}

enum class FocusTab(val title: String, val icon: String) {
    FOCUS("Focus", "◷"),
    TASKS("Tasks", "✓"),
    INSIGHTS("Insights", "▥"),
    SETTINGS("Settings", "⚙")
}

enum class TaskFilter { ALL, ACTIVE, COMPLETED }

enum class CompletionKind { FOCUS, BREAK, TASK }

data class FocusSettings(
    val workMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val sessionsUntilLongBreak: Int = 4,
    val autoStartBreaks: Boolean = true,
    val autoStartFocus: Boolean = false,
    val soundEnabled: Boolean = true,
    val focusSoundEnabled: Boolean = true,
    val breakSoundEnabled: Boolean = true,
    val taskSoundEnabled: Boolean = true,
    val soundStyle: String = "gentle",
    val soundVolume: Int = 70,
    val countdownStyle: String = "ring",
    val notificationsEnabled: Boolean = false,
    val focusNotificationsEnabled: Boolean = true,
    val breakNotificationsEnabled: Boolean = true,
    val taskNotificationsEnabled: Boolean = true,
    val themeMode: String = "system"
)

data class FocusTask(
    val id: Long,
    val title: String,
    val completed: Boolean = false,
    val sessions: Int = 0,
    val estimate: Int = 1,
    val priority: Int = 1,
    val createdAt: Long = System.currentTimeMillis()
)

data class DailyFocus(val date: String, val sessions: Int, val minutes: Int)

data class FocusStats(
    val totalSessions: Int = 0,
    val totalMinutes: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val daily: List<DailyFocus> = emptyList()
) {
    val today: DailyFocus
        get() = daily.firstOrNull { it.date == LocalDate.now().toString() }
            ?: DailyFocus(LocalDate.now().toString(), 0, 0)
}

class FocusModel(context: Context) {
    private val preferences = context.getSharedPreferences("focus_native_state", Context.MODE_PRIVATE)
    val tasks = mutableStateListOf<FocusTask>()

    var settings by mutableStateOf(FocusSettings())
        private set
    var stats by mutableStateOf(FocusStats())
        private set
    var phase by mutableStateOf(TimerPhase.IDLE)
        private set
    var remainingMillis by mutableLongStateOf(25 * 60_000L)
        private set
    var totalMillis by mutableLongStateOf(25 * 60_000L)
        private set
    var running by mutableStateOf(false)
        private set
    var cycleCompleted by mutableIntStateOf(0)
        private set
    var totalCompletedThisRun by mutableIntStateOf(0)
        private set
    var activeTaskId by mutableStateOf<Long?>(null)
        private set
    var filter by mutableStateOf(TaskFilter.ALL)
        private set
    var selectedTab by mutableStateOf(FocusTab.FOCUS)
    var fullscreenMode by mutableStateOf(false)
    var completionMessage by mutableStateOf<String?>(null)
        private set

    private var deadlineMillis = 0L
    var onCompletion: ((CompletionKind, String) -> Unit)? = null
    var onSoundPreview: ((String, Int) -> Unit)? = null
    var onNotificationPermissionRequested: (() -> Unit)? = null
    var onFullscreenChanged: ((Boolean) -> Unit)? = null

    init {
        val saved = preferences.getString(STATE_KEY, null)
        if (saved != null) {
            readState(saved, "saved preferences")
        } else {
            importLegacyState(context)
        }
        val today = LocalDate.now()
        if (stats.currentStreak > 0 &&
            (stats.daily.firstOrNull { it.date == today.toString() }?.sessions ?: 0) == 0 &&
            (stats.daily.firstOrNull { it.date == today.minusDays(1).toString() }?.sessions ?: 0) == 0
        ) {
            stats = stats.copy(currentStreak = 0)
        }
        if (phase == TimerPhase.IDLE) {
            remainingMillis = settings.workMinutes * 60_000L
            totalMillis = remainingMillis
        } else if (remainingMillis <= 0L || remainingMillis > totalMillis) {
            remainingMillis = totalMillis
        }
    }

    val remainingSeconds: Long
        get() = (remainingMillis + 999L) / 1_000L

    val progress: Float
        get() = if (totalMillis <= 0L) 0f else (remainingMillis.toFloat() / totalMillis).coerceIn(0f, 1f)

    val activeTasks: Int
        get() = tasks.count { !it.completed }

    val completedTasks: Int
        get() = tasks.count { it.completed }

    val weeklySessions: Int
        get() = stats.daily.sumOf { it.sessions }

    fun tick() {
        if (!running) return
        val left = (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        if (left <= 0L) {
            completePhase()
        } else if (left / 1_000L != remainingMillis / 1_000L) {
            remainingMillis = left
            persist()
        }
    }

    fun start() {
        if (phase == TimerPhase.IDLE) setPhase(TimerPhase.FOCUS, settings.workMinutes)
        running = true
        deadlineMillis = System.currentTimeMillis() + remainingMillis
        persist()
    }

    fun pause() {
        if (running) remainingMillis = (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        running = false
        persist()
    }

    fun reset() {
        running = false
        phase = TimerPhase.IDLE
        remainingMillis = settings.workMinutes * 60_000L
        totalMillis = remainingMillis
        deadlineMillis = 0L
        persist()
    }

    fun skip() {
        running = false
        completionMessage = null
        advancePhase()
        persist()
    }

    fun setFullscreen(enabled: Boolean) {
        if (fullscreenMode == enabled) return
        fullscreenMode = enabled
        onFullscreenChanged?.invoke(enabled)
    }

    fun updateSettings(update: (FocusSettings) -> FocusSettings) {
        settings = update(settings).validated()
        if (phase == TimerPhase.IDLE) {
            remainingMillis = settings.workMinutes * 60_000L
            totalMillis = remainingMillis
        }
        persist()
    }

    fun addTask(rawTitle: String): Boolean {
        val title = rawTitle.trim().take(256)
        if (title.isEmpty() || tasks.size >= 128) return false
        val nextId = (tasks.maxOfOrNull { it.id } ?: 0L) + 1L
        tasks.add(FocusTask(nextId, title))
        persist()
        return true
    }

    fun toggleTask(id: Long) {
        val index = tasks.indexOfFirst { it.id == id }
        if (index < 0) return
        val updated = tasks[index].copy(completed = !tasks[index].completed)
        tasks[index] = updated
        if (updated.completed) {
            if (activeTaskId == id) activeTaskId = null
            completionMessage = "Task complete: ${updated.title}"
            onCompletion?.invoke(CompletionKind.TASK, updated.title)
        }
        persist()
    }

    fun deleteTask(id: Long) {
        tasks.removeAll { it.id == id }
        if (activeTaskId == id) activeTaskId = null
        persist()
    }

    fun cyclePriority(id: Long) {
        val index = tasks.indexOfFirst { it.id == id }
        if (index < 0) return
        tasks[index] = tasks[index].copy(priority = (tasks[index].priority + 1) % 4)
        persist()
    }

    fun setActiveTask(id: Long?) {
        activeTaskId = id?.takeIf { taskId -> tasks.any { it.id == taskId && !it.completed } }
        persist()
    }

    fun changeFilter(value: TaskFilter) {
        filter = value
    }

    fun clearCompletionMessage() {
        completionMessage = null
    }

    fun persist() {
        val root = JSONObject()
        val settingsJson = JSONObject()
            .put("work_min", settings.workMinutes)
            .put("short_break_min", settings.shortBreakMinutes)
            .put("long_break_min", settings.longBreakMinutes)
            .put("pomodoros_until_long_break", settings.sessionsUntilLongBreak)
            .put("auto_start_breaks", settings.autoStartBreaks)
            .put("auto_start_pomodoros", settings.autoStartFocus)
            .put("sound_enabled", settings.soundEnabled)
            .put("focus_sound_enabled", settings.focusSoundEnabled)
            .put("break_sound_enabled", settings.breakSoundEnabled)
            .put("task_sound_enabled", settings.taskSoundEnabled)
            .put("sound_style", settings.soundStyle)
            .put("sound_volume", settings.soundVolume)
            .put("countdown_style", settings.countdownStyle)
            .put("notifications_enabled", settings.notificationsEnabled)
            .put("focus_notifications_enabled", settings.focusNotificationsEnabled)
            .put("break_notifications_enabled", settings.breakNotificationsEnabled)
            .put("task_notifications_enabled", settings.taskNotificationsEnabled)
            .put("theme_mode", settings.themeMode)
            .put("follow_system_theme", settings.themeMode == "system")
            .put("dark_mode", settings.themeMode == "dark")
        val taskItems = JSONArray()
        tasks.forEach { task ->
            taskItems.put(
                JSONObject()
                    .put("id", task.id)
                    .put("text", task.title)
                    .put("completed", task.completed)
                    .put("pomodoros_spent", task.sessions)
                    .put("pomodoros_estimated", task.estimate)
                    .put("priority", task.priority)
                    .put("created_at_ms", task.createdAt)
            )
        }
        val dailyPomodoros = JSONArray()
        val dailyMinutes = JSONArray()
        val lastSevenDays = lastSevenDaily()
        val dailyDates = JSONArray()
        lastSevenDays.forEach {
            dailyPomodoros.put(it.sessions)
            dailyMinutes.put(it.minutes)
            dailyDates.put(it.date)
        }
        val statsJson = JSONObject()
            .put("total_pomodoros", stats.totalSessions)
            .put("total_focus_min", stats.totalMinutes)
            .put("current_streak", stats.currentStreak)
            .put("best_streak", stats.bestStreak)
            .put("todays_pomodoros", stats.today.sessions)
            .put("todays_focus_min", stats.today.minutes)
            .put("daily_pomodoros", dailyPomodoros)
            .put("daily_focus_min", dailyMinutes)
            .put("daily_dates", dailyDates)
            .put("history", JSONArray())
        root.put("settings", settingsJson)
            .put("todos", JSONObject().put("items", taskItems))
            .put("stats", statsJson)
            .put(
                "timer",
                JSONObject()
                    .put("phase", phase.toLegacyName())
                    .put("remaining_ms", remainingMillis)
                    .put("total_ms", totalMillis)
                    .put("completed_in_cycle", cycleCompleted)
                    .put("total_completed", totalCompletedThisRun)
                    .put("active_todo_id", activeTaskId ?: 0L)
            )
        preferences.edit().putString(STATE_KEY, root.toString()).apply()
    }

    private fun completePhase() {
        val completed = phase
        running = false
        remainingMillis = 0L
        if (completed == TimerPhase.FOCUS) {
            val focusMinutes = max(1, (totalMillis / 60_000L).toInt())
            recordFocus(focusMinutes)
            cycleCompleted++
            totalCompletedThisRun++
            activeTaskId?.let { id ->
                val index = tasks.indexOfFirst { it.id == id }
                if (index >= 0) tasks[index] = tasks[index].copy(sessions = tasks[index].sessions + 1)
            }
            completionMessage = "Focus session complete. Take a moment to reset."
            onCompletion?.invoke(CompletionKind.FOCUS, "Focus session complete")
        } else {
            completionMessage = "Break complete. Ready for another focus session?"
            onCompletion?.invoke(CompletionKind.BREAK, "Break complete")
        }
        advancePhase()
        running = if (completed == TimerPhase.FOCUS) settings.autoStartBreaks else settings.autoStartFocus
        if (running) deadlineMillis = System.currentTimeMillis() + remainingMillis
        persist()
    }

    private fun advancePhase() {
        when (phase) {
            TimerPhase.IDLE -> setPhase(TimerPhase.FOCUS, settings.workMinutes)
            TimerPhase.FOCUS -> {
                if (cycleCompleted >= settings.sessionsUntilLongBreak) {
                    cycleCompleted = 0
                    setPhase(TimerPhase.LONG_BREAK, settings.longBreakMinutes)
                } else {
                    setPhase(TimerPhase.SHORT_BREAK, settings.shortBreakMinutes)
                }
            }
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK ->
                setPhase(TimerPhase.FOCUS, settings.workMinutes)
        }
    }

    private fun setPhase(next: TimerPhase, minutes: Int) {
        phase = next
        remainingMillis = minutes * 60_000L
        totalMillis = remainingMillis
        deadlineMillis = 0L
    }

    private fun recordFocus(minutes: Int) {
        val today = LocalDate.now()
        val byDate = stats.daily.associateBy { it.date }.toMutableMap()
        val key = today.toString()
        val current = byDate[key] ?: DailyFocus(key, 0, 0)
        byDate[key] = current.copy(sessions = current.sessions + 1, minutes = current.minutes + minutes)
        val streak = if (current.sessions == 0) {
            if ((byDate[today.minusDays(1).toString()]?.sessions ?: 0) > 0) stats.currentStreak + 1 else 1
        } else {
            stats.currentStreak
        }
        val updatedDaily = byDate.values
            .filter { entry ->
                parseDate(entry.date)?.let { date ->
                    !date.isBefore(today.minusDays(6)) && !date.isAfter(today)
                } == true
            }
            .sortedBy { it.date }
        val updated = stats.copy(
            totalSessions = stats.totalSessions + 1,
            totalMinutes = stats.totalMinutes + minutes,
            currentStreak = streak,
            daily = updatedDaily
        )
        stats = updated.copy(bestStreak = max(stats.bestStreak, updated.currentStreak))
    }

    private fun lastSevenDaily(): List<DailyFocus> {
        val byDate = stats.daily.associateBy { it.date }
        return (6 downTo 0).map { offset ->
            val date = LocalDate.now().minusDays(offset.toLong()).toString()
            byDate[date] ?: DailyFocus(date, 0, 0)
        }
    }

    private fun readState(json: String, source: String) {
        try {
            applyJson(JSONObject(json))
        } catch (error: JSONException) {
            Log.w(TAG, "Could not read $source; starting with defaults", error)
        }
    }

    private fun importLegacyState(context: Context) {
        val legacy = File(context.filesDir, "Pomodoro Focus/focus-state.json")
        if (!legacy.isFile) return
        try {
            applyJson(JSONObject(legacy.readText()))
            persist()
            Log.i(TAG, "Imported existing Pomodoro Focus data")
        } catch (error: JSONException) {
            Log.w(TAG, "Could not import existing Pomodoro Focus data", error)
        } catch (error: IOException) {
            Log.w(TAG, "Could not read existing Pomodoro Focus data", error)
        }
    }

    private fun applyJson(root: JSONObject) {
        root.optJSONObject("settings")?.let { data ->
            settings = FocusSettings(
                workMinutes = data.optInt("work_min", 25),
                shortBreakMinutes = data.optInt("short_break_min", 5),
                longBreakMinutes = data.optInt("long_break_min", 15),
                sessionsUntilLongBreak = data.optInt("pomodoros_until_long_break", 4),
                autoStartBreaks = data.optBoolean("auto_start_breaks", true),
                autoStartFocus = data.optBoolean("auto_start_pomodoros", false),
                soundEnabled = data.optBoolean("sound_enabled", true),
                focusSoundEnabled = data.optBoolean("focus_sound_enabled", true),
                breakSoundEnabled = data.optBoolean("break_sound_enabled", true),
                taskSoundEnabled = data.optBoolean("task_sound_enabled", true),
                soundStyle = data.optString("sound_style", "gentle"),
                soundVolume = data.optInt("sound_volume", 70),
                countdownStyle = data.optString("countdown_style", "ring"),
                notificationsEnabled = data.optBoolean("notifications_enabled", false),
                focusNotificationsEnabled = data.optBoolean("focus_notifications_enabled", true),
                breakNotificationsEnabled = data.optBoolean("break_notifications_enabled", true),
                taskNotificationsEnabled = data.optBoolean("task_notifications_enabled", true),
                themeMode = data.optString(
                    "theme_mode",
                    if (!data.optBoolean("follow_system_theme", true)) {
                        if (data.optBoolean("dark_mode", false)) "dark" else "light"
                    } else "system"
                )
            ).validated()
        }

        tasks.clear()
        root.optJSONObject("todos")?.optJSONArray("items")?.let { list ->
            for (index in 0 until list.length().coerceAtMost(128)) {
                val item = list.optJSONObject(index) ?: continue
                val title = item.optString("text").trim().take(256)
                if (title.isEmpty()) continue
                tasks.add(
                    FocusTask(
                        id = item.optLong("id", index + 1L).coerceAtLeast(1L),
                        title = title,
                        completed = item.optBoolean("completed", false),
                        sessions = item.optInt("pomodoros_spent", 0).coerceAtLeast(0),
                        estimate = item.optInt("pomodoros_estimated", 1).coerceAtLeast(1),
                        priority = item.optInt("priority", 1).coerceIn(0, 3),
                        createdAt = item.optLong("created_at_ms", System.currentTimeMillis())
                    )
                )
            }
        }

        root.optJSONObject("stats")?.let { data ->
            val savedDates = data.optJSONArray("daily_dates")
            val pomodoros = data.optJSONArray("daily_pomodoros")
            val minutes = data.optJSONArray("daily_focus_min")
            val daily = if (savedDates != null) {
                (0 until savedDates.length()).mapNotNull { index ->
                    val date = parseDate(savedDates.optString(index)) ?: return@mapNotNull null
                    DailyFocus(
                        date.toString(),
                        pomodoros?.optInt(index, 0)?.coerceAtLeast(0) ?: 0,
                        minutes?.optInt(index, 0)?.coerceAtLeast(0) ?: 0
                    )
                }
            } else {
                val todayIndex = data.optLong("today_day_index", 0L)
                val lastDate = if (todayIndex > 0L) {
                    try {
                        LocalDate.ofEpochDay(todayIndex)
                    } catch (_: DateTimeException) {
                        LocalDate.now()
                    }
                } else LocalDate.now()
                (0 until 7).mapNotNull { index ->
                    val date = lastDate.minusDays((6 - index).toLong())
                    val sessions = pomodoros?.optInt(index, 0)?.coerceAtLeast(0) ?: 0
                    val duration = minutes?.optInt(index, 0)?.coerceAtLeast(0) ?: 0
                    if (sessions == 0 && duration == 0) null else DailyFocus(date.toString(), sessions, duration)
                }
            }
            stats = FocusStats(
                totalSessions = data.optInt("total_pomodoros", 0).coerceAtLeast(0),
                totalMinutes = data.optInt("total_focus_min", 0).coerceAtLeast(0),
                currentStreak = data.optInt("current_streak", 0).coerceAtLeast(0),
                bestStreak = data.optInt("best_streak", 0).coerceAtLeast(0),
                daily = daily
            )
            stats = stats.copy(bestStreak = max(stats.bestStreak, stats.currentStreak))
        }

        root.optJSONObject("timer")?.let { data ->
            phase = when (data.optString("phase")) {
                "working" -> TimerPhase.FOCUS
                "short_break" -> TimerPhase.SHORT_BREAK
                "long_break" -> TimerPhase.LONG_BREAK
                else -> TimerPhase.IDLE
            }
            totalMillis = data.optLong("total_ms", phase.durationSetting(settings) * 60_000L)
                .coerceAtLeast(1_000L)
            remainingMillis = data.optLong("remaining_ms", totalMillis)
                .takeIf { it in 1..totalMillis } ?: totalMillis
            cycleCompleted = data.optInt("completed_in_cycle", 0).coerceIn(0, settings.sessionsUntilLongBreak)
            totalCompletedThisRun = data.optInt("total_completed", 0).coerceAtLeast(0)
            val activeId = data.optLong("active_todo_id", 0L)
            activeTaskId = activeId.takeIf { id -> id > 0L && tasks.any { it.id == id && !it.completed } }
        }
        running = false
        deadlineMillis = 0L
    }

    private fun FocusSettings.validated() = copy(
        workMinutes = workMinutes.coerceIn(1, 90),
        shortBreakMinutes = shortBreakMinutes.coerceIn(1, 30),
        longBreakMinutes = longBreakMinutes.coerceIn(1, 60),
        sessionsUntilLongBreak = sessionsUntilLongBreak.coerceIn(1, 10),
        soundStyle = soundStyle.takeIf { it in setOf("gentle", "bright", "double") } ?: "gentle",
        soundVolume = soundVolume.coerceIn(0, 100),
        countdownStyle = countdownStyle.takeIf { it in setOf("ring", "bar", "digital", "minimal") } ?: "ring",
        themeMode = themeMode.takeIf { it in setOf("system", "light", "dark") } ?: "system"
    )

    private fun parseDate(value: String): LocalDate? = try {
        LocalDate.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }

    private fun TimerPhase.toLegacyName(): String = when (this) {
        TimerPhase.IDLE -> "idle"
        TimerPhase.FOCUS -> "working"
        TimerPhase.SHORT_BREAK -> "short_break"
        TimerPhase.LONG_BREAK -> "long_break"
    }

    companion object {
        private const val TAG = "FocusNative"
        private const val STATE_KEY = "app_state"
    }
}
