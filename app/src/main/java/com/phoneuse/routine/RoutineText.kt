package com.phoneuse.routine

import com.phoneuse.i18n.tr
import java.time.DayOfWeek

/** The routine screen's and preview card's wording, kept pure so it is testable. */
object RoutineText {
    private val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    private val SHORT = mapOf(
        DayOfWeek.MONDAY to "월", DayOfWeek.TUESDAY to "화", DayOfWeek.WEDNESDAY to "수", DayOfWeek.THURSDAY to "목",
        DayOfWeek.FRIDAY to "금", DayOfWeek.SATURDAY to "토", DayOfWeek.SUNDAY to "일",
    )
    private val SHORT_EN = mapOf(
        DayOfWeek.MONDAY to "Mon", DayOfWeek.TUESDAY to "Tue", DayOfWeek.WEDNESDAY to "Wed", DayOfWeek.THURSDAY to "Thu",
        DayOfWeek.FRIDAY to "Fri", DayOfWeek.SATURDAY to "Sat", DayOfWeek.SUNDAY to "Sun",
    )
    private val FULL_EN = mapOf(
        DayOfWeek.MONDAY to "Monday", DayOfWeek.TUESDAY to "Tuesday", DayOfWeek.WEDNESDAY to "Wednesday", DayOfWeek.THURSDAY to "Thursday",
        DayOfWeek.FRIDAY to "Friday", DayOfWeek.SATURDAY to "Saturday", DayOfWeek.SUNDAY to "Sunday",
    )

    fun dayLabel(d: DayOfWeek): String = tr(SHORT_EN.getValue(d), SHORT.getValue(d))

    /** "매일", "평일", "주말", "월요일", "월·수·금". */
    fun days(days: Set<DayOfWeek>): String = when {
        days.isEmpty() || days.size == 7 -> tr("Every day", "Every day")
        days == WEEKDAYS -> tr("Weekdays", "Weekdays")
        days == WEEKEND -> tr("Weekends", "Weekends")
        days.size == 1 -> tr(FULL_EN.getValue(days.first()) + "s", SHORT.getValue(days.first()) + "요일")
        else -> days.sorted().joinToString(tr(", ", ", ")) { dayLabel(it) }
    }

    fun clock(hour: Int, minute: Int) = "%02d:%02d".format(hour, minute)

    /** The "when" line: "23:00 · 매일", "회사에 도착하면", "충전 시작하면", "일정 1시간 전". [appName] names a package. */
    fun whenText(t: Trigger, appName: (String) -> String? = { null }): String = when (t) {
        is Trigger.Time -> "${clock(t.hour, t.minute)} · ${days(t.days)}"
        is Trigger.Place -> if (t.on == PlaceEdge.ENTER) tr("When I arrive at ${t.name}", "When I arrive at ${t.name}") else tr("When I leave ${t.name}", "When I leave ${t.name}")
        is Trigger.Notification -> {
            val app = t.packageName?.let { appName(it) ?: it }
            when {
                app != null && t.keyword != null -> tr("$app notification · '${t.keyword}'", "$app notification · '${t.keyword}'")
                app != null -> tr("When a $app notification arrives", "When a $app notification arrives")
                else -> tr("When a '${t.keyword}' notification arrives", "When a '${t.keyword}' notification arrives")
            }
        }
        is Trigger.Device -> when (t.kind) {
            DeviceKind.CHARGER_CONNECTED -> tr("When charging starts", "When charging starts")
            DeviceKind.BLUETOOTH_CONNECTED -> if (t.detail != null) tr("When '${t.detail}' connects", "When '${t.detail}' connects") else tr("When a Bluetooth device connects", "When a Bluetooth device connects")
            DeviceKind.HEADSET_PLUGGED -> tr("When earphones connect", "When earphones connect")
            DeviceKind.WIFI_CONNECTED -> if (t.detail != null) tr("When Wi-Fi '${t.detail}' connects", "When Wi-Fi '${t.detail}' connects") else tr("When Wi-Fi connects", "When Wi-Fi connects")
        }
        is Trigger.BeforeEvent -> tr("${minutes(t.minutes)} before an event with a location", "${minutes(t.minutes)} before an event with a location")
    }

    /** "30분", "1시간", "1시간 30분". */
    fun minutes(m: Int): String = when {
        m < 60 -> tr("$m min", "$m min")
        m % 60 == 0 -> tr(if (m / 60 == 1) "1 hour" else "${m / 60} hours", "${m / 60}시간")
        else -> tr("${m / 60} h ${m % 60} min", "${m / 60} h ${m % 60} min")
    }

    /** Chips for the conditions; the default cooldown is not shown. */
    fun conditionChips(c: Conditions): List<String> = buildList {
        c.days?.let { add(if (it == WEEKDAYS) tr("Weekdays only", "Weekdays only") else if (it == WEEKEND) tr("Weekends only", "Weekends only") else days(it)) }
        if (c.timeFrom != null && c.timeTo != null) add("${RoutineJson.clockText(c.timeFrom)}–${RoutineJson.clockText(c.timeTo)}")
        if (c.onlyWhenUnlocked) add(tr("While unlocked", "While unlocked"))
        when {
            c.cooldownMin >= Conditions.ONCE_A_DAY -> add(tr("Once a day", "Once a day"))
            c.cooldownMin == 0 -> add(tr("Every time", "Every time"))
            c.cooldownMin != Conditions.DEFAULT_COOLDOWN_MIN -> add(tr("Once every ${minutes(c.cooldownMin)}", "Once every ${minutes(c.cooldownMin)}"))
        }
    }

    /** The step list: the action's steps, or one line describing it. */
    fun steps(a: RoutineAction, appName: (String) -> String? = { null }): List<RoutineStep> = when (a) {
        is RoutineAction.Ask -> a.steps.ifEmpty { listOf(RoutineStep(short(a.prompt), a.needsDevice)) }
        is RoutineAction.Notify -> listOf(RoutineStep(tr("Notify: ${short(a.text)}", "Notify: ${short(a.text)}")))
        is RoutineAction.OpenApp -> {
            val app = a.label ?: appName(a.packageName) ?: a.packageName
            listOf(RoutineStep(tr("Open $app", "Open $app"), device = true))
        }
    }

    private fun short(s: String): String {
        val line = s.replace(Regex("\\s+"), " ").trim()
        return if (line.length <= SHORT_CHARS) line else line.take(SHORT_CHARS - 1).trimEnd() + "…"
    }

    /** 을/를 after [word] (Hangul batchim); 를 for anything else. */
    fun objectParticle(word: String): String {
        val last = word.trim().lastOrNull() ?: return "를"
        if (last !in '가'..'힣') return "를"
        return if ((last - '가') % 28 != 0) "을" else "를"
    }

    private const val SHORT_CHARS = 40
}
