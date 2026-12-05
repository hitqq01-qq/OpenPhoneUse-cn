package com.phoneuse.widget

import com.phoneuse.i18n.tr
import com.phoneuse.proactive.AskKinds
import com.phoneuse.proactive.AskRecord
import com.phoneuse.proactive.BriefingText
import com.phoneuse.routine.Routine
import com.phoneuse.routine.RoutineAction
import com.phoneuse.routine.Trigger
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.min

/** One chip of the ask-bar widget: [label] is shown, [prompt] is what a tap sends. */
data class AskChip(val label: String, val prompt: String)

/**
 * The ask bar's "what you'd likely ask now" chips. Pure and local: no model call per widget update.
 *
 * In order: the user's own typed asks that come back around this hour (AskLog, already without tainted
 * conversations and our own prompts), then an Ask routine due within the next [ROUTINE_WINDOW_MIN] minutes, then
 * time-of-day defaults. Duplicates (same first sentence, numbers ignored) are dropped.
 */
object AskChips {
    const val COUNT = 3
    const val LABEL_CHARS = 18
    const val ROUTINE_WINDOW_MIN = 90

    /** Asks from at most this many hours away from now's hour of day count as "around this time". */
    private const val HOUR_SPREAD = 2

    fun pick(now: ZonedDateTime, asks: List<AskRecord>, routines: List<Routine>, count: Int = COUNT): List<AskChip> {
        val out = ArrayList<AskChip>()
        val seen = HashSet<String>()
        fun add(chip: AskChip) {
            val key = AskKinds.normalize(chip.prompt)
            if (out.size < count && key.isNotEmpty() && seen.add(key)) out.add(chip)
        }
        habitual(now, asks).take(2).forEach(::add)
        dueRoutine(now, routines)?.let(::add)
        timeOfDay(now.hour).forEach(::add)
        return out
    }

    /**
     * Asks typed around this hour of day, most often first, then most recent. One typed at a similar hour counts;
     * one from any hour counts only when asked at least twice.
     */
    fun habitual(now: ZonedDateTime, asks: List<AskRecord>): List<AskChip> {
        val groups = asks.filter { it.text.isNotBlank() }.groupBy { AskKinds.normalize(it.text) }.filterKeys { it.isNotEmpty() }
        return groups.values.mapNotNull { group ->
            val near = group.count { hourDistance(Instant.ofEpochMilli(it.at).atZone(now.zone).hour, now.hour) <= HOUR_SPREAD }
            if (near == 0 && group.size < 2) return@mapNotNull null
            val latest = group.maxBy { it.at }
            Triple(near * 2 + group.size, latest.at, latest.text.trim())
        }.sortedWith(compareByDescending<Triple<Int, Long, String>> { it.first }.thenByDescending { it.second })
            .map { AskChip(label(it.third), it.third) }
    }

    /** An enabled Ask routine whose time trigger comes within the window: run its prompt early. */
    fun dueRoutine(now: ZonedDateTime, routines: List<Routine>): AskChip? = routines.asSequence()
        .filter { it.enabled && it.action is RoutineAction.Ask }
        .mapNotNull { r ->
            val t = r.trigger as? Trigger.Time ?: return@mapNotNull null
            if (t.days.isNotEmpty() && now.dayOfWeek !in t.days) return@mapNotNull null
            val minutes = (t.hour * 60 + t.minute) - (now.hour * 60 + now.minute)
            if (minutes !in 0..ROUTINE_WINDOW_MIN) return@mapNotNull null
            minutes to r
        }
        .minByOrNull { it.first }
        ?.second?.let { AskChip(label(it.title), (it.action as RoutineAction.Ask).prompt) }

    /** Three defaults for the hour; the user's own asks and routines come before them. */
    fun timeOfDay(hour: Int): List<AskChip> = when (hour) {
        in 5..10 -> listOf(
            AskChip(tr("Today at a glance", "Today at a glance"), BriefingText.TODAY_PROMPT),
            AskChip(tr("Weather", "Weather"), tr("What's the weather today? Do I need an umbrella?", "What's the weather today? Do I need an umbrella?")),
            AskChip(tr("Overnight messages", "Overnight messages"), BriefingText.REPLY_PROMPT),
        )
        in 11..13 -> listOf(
            AskChip(tr("Lunch nearby", "Lunch nearby"), tr("Recommend a good lunch place near me", "Recommend a good lunch place near me")),
            AskChip(tr("Rest of today", "Rest of today"), tr("What's left on my schedule today?", "What's left on my schedule today?")),
            AskChip(tr("Needs a reply", "Needs a reply"), BriefingText.REPLY_PROMPT),
        )
        in 14..17 -> listOf(
            AskChip(tr("Rest of today", "Rest of today"), tr("What's left on my schedule today?", "What's left on my schedule today?")),
            AskChip(tr("Needs a reply", "Needs a reply"), BriefingText.REPLY_PROMPT),
            AskChip(tr("Parcels", "Parcels"), tr("Where are my parcels?", "Where are my parcels?")),
        )
        in 18..21 -> listOf(
            AskChip(tr("Tomorrow", "Tomorrow"), tr("What's on my schedule tomorrow?", "What's on my schedule tomorrow?")),
            AskChip(tr("Dinner nearby", "Dinner nearby"), tr("Recommend a dinner place near me", "Recommend a dinner place near me")),
            AskChip(tr("Today's notifications", "Today's notifications"), tr("Summarize today's notifications", "Summarize today's notifications")),
        )
        else -> listOf(
            AskChip(tr("Alarm for 7", "Alarm for 7"), tr("Set an alarm for 7 AM tomorrow", "Set an alarm for 7 AM tomorrow")),
            AskChip(tr("Tomorrow", "Tomorrow"), tr("What's on my schedule tomorrow?", "What's on my schedule tomorrow?")),
            AskChip(tr("Do not disturb", "Do not disturb"), tr("Turn on Do Not Disturb until 7 AM", "Turn on Do Not Disturb until 7 AM")),
        )
    }

    /** The prompt's first sentence, cut to [LABEL_CHARS] with an ellipsis. */
    fun label(text: String): String {
        val first = AskKinds.firstSentence(text).ifEmpty { text.trim() }
        return if (first.length <= LABEL_CHARS) first else first.take(LABEL_CHARS - 1).trimEnd() + "…"
    }

    /** Distance between two hours of the day on the 24-hour circle. */
    fun hourDistance(a: Int, b: Int): Int = abs(a - b).let { min(it, 24 - it) }
}
