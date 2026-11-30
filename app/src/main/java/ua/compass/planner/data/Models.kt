package ua.compass.planner.data

import kotlinx.serialization.Serializable
import ua.compass.planner.util.Dates
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

object Palette {
    const val DEFAULT = 0xFF3390EC
    val colors = listOf(
        0xFF3390EC, 0xFF4FC3F7, 0xFF26A69A, 0xFF66BB6A,
        0xFFC0CA33, 0xFFFFB300, 0xFFFF7043, 0xFFEF5350,
        0xFFEC407A, 0xFFAB47BC, 0xFF5C6BC0, 0xFF78909C,
    )
}

@Serializable
data class Role(
    val id: Long = 0,
    val name: String = "",
    val description: String = "",
    val color: Long = Palette.DEFAULT,
    val order: Int = 0,
)

@Serializable
data class Goal(
    val id: Long = 0,
    val title: String = "",
    val notes: String = "",
    val roleId: Long? = null,
    val color: Long = Palette.DEFAULT,
    /** Epoch day inside the goal's week (normally its first day). Set for weekly goals. */
    val weekStart: Long? = null,
    /** Month index (year * 12 + month - 1). Set for monthly goals. */
    val month: Int? = null,
    val done: Boolean = false,
    val reminderAt: Long? = null,
    /** Manual position among goals; ties fall back to long-term, then monthly, then weekly. */
    val order: Int = 0,
)

@Serializable
data class Task(
    val id: Long = 0,
    val title: String = "",
    val notes: String = "",
    /** Epoch day; null means the task sits in the inbox. */
    val date: Long? = null,
    /** Minutes since midnight. */
    val time: Int? = null,
    val roleId: Long? = null,
    val goalId: Long? = null,
    /** Explicit color; null inherits from the goal or role. */
    val color: Long? = null,
    val important: Boolean = true,
    val urgent: Boolean = false,
    val done: Boolean = false,
    val order: Int = 0,
    val reminderAt: Long? = null,
    val subtasks: List<Subtask> = emptyList(),
)

@Serializable
data class Subtask(
    val id: Long = 0,
    val title: String = "",
    val done: Boolean = false,
)

@Serializable
data class Habit(
    val id: Long = 0,
    val name: String = "",
    val color: Long = Palette.DEFAULT,
    /** Daily reminder, minutes since midnight. */
    val reminderTime: Int? = null,
    val doneDays: List<Long> = emptyList(),
    val order: Int = 0,
)

@Serializable
data class JournalEntry(
    val id: Long = 0,
    val date: Long = 0,
    val text: String = "",
)

@Serializable
data class AppData(
    val mission: String = "",
    val roles: List<Role> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val journal: List<JournalEntry> = emptyList(),
    val seeded: Boolean = false,
)

enum class Horizon { WEEK, MONTH, LONG }

val Goal.horizon: Horizon
    get() = when {
        weekStart != null -> Horizon.WEEK
        month != null -> Horizon.MONTH
        else -> Horizon.LONG
    }

/** Whether this weekly goal belongs to the week starting on [start]. */
fun Goal.inWeek(start: LocalDate, firstDay: DayOfWeek): Boolean =
    weekStart?.let { Dates.weekStart(LocalDate.ofEpochDay(it), firstDay) == start } ?: false

private val Horizon.rank: Int
    get() = when (this) {
        Horizon.LONG -> 0
        Horizon.MONTH -> 1
        Horizon.WEEK -> 2
    }

/** Open goals first, then the user's manual order. */
val goalOrder: Comparator<Goal> = compareBy({ it.done }, { it.order }, { it.horizon.rank })

/** Goals shown for a week: that week's, those of the months it touches, and long-term ones. */
fun Goal.visibleInWeek(start: LocalDate, firstDay: DayOfWeek): Boolean {
    val m = month
    return horizon == Horizon.LONG || inWeek(start, firstDay) || (m != null &&
        (m == Dates.monthIndex(YearMonth.from(start)) || m == Dates.monthIndex(YearMonth.from(start.plusDays(6)))))
}

/** Goals shown for a month: that month's and long-term ones. */
fun Goal.visibleInMonth(index: Int): Boolean = horizon == Horizon.LONG || month == index

enum class Quadrant(val important: Boolean, val urgent: Boolean) {
    I(true, true), II(true, false), III(false, true), IV(false, false)
}

val Task.quadrant: Quadrant
    get() = Quadrant.entries.first { it.important == important && it.urgent == urgent }

/** Moves the task to another day, shifting its reminder by the same number of days. */
fun Task.movedTo(newDate: Long?): Task {
    if (newDate == date) return this
    val reminder = reminderAt
    val shifted = if (reminder != null && date != null && newDate != null) {
        Instant.ofEpochMilli(reminder).atZone(ZoneId.systemDefault())
            .plusDays(newDate - date).toInstant().toEpochMilli()
    } else reminder
    return copy(date = newDate, reminderAt = shifted)
}

fun Habit.isDone(day: Long) = day in doneDays

fun Habit.streak(today: Long): Int {
    val days = doneDays.toHashSet()
    var day = if (today in days) today else today - 1
    var count = 0
    while (day in days) {
        count++
        day--
    }
    return count
}
