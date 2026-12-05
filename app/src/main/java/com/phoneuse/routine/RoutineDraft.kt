package com.phoneuse.routine

import com.phoneuse.i18n.Region
import com.phoneuse.i18n.tr
import java.time.DayOfWeek

/** The builder's "언제" chips (board RoutineBuilder). */
enum class TriggerKind(private val en: String, private val ko: String) {
    TIME("Time", "시간"),
    PLACE("Place", "장소"),
    NOTIFICATION("On notification", "알림이 오면"),
    DEVICE("Charger, earphones, car", "충전·이어폰·차"),
    BEFORE_EVENT("Before event", "일정 전");

    val label: String get() = tr(en, ko)
}

/** The builder's "할 일" kinds. */
enum class ActionKind(private val en: String, private val ko: String) {
    ASK("Ask", "부탁하기"),
    NOTIFY("Notify only", "알림만"),
    OPEN_APP("Open app", "앱 열기");

    val label: String get() = tr(en, ko)
}

/**
 * What the routine builder edits: every trigger's fields at once, so switching chips keeps what was typed, and
 * a place may still be unpicked. [toRoutine] checks it with the same rules as routine JSON. Editing a stored
 * routine keeps its id, state and the conditions the builder has no control for.
 */
data class RoutineDraft(
    val title: String = "",
    val trigger: TriggerKind = TriggerKind.TIME,
    val hour: Int = 8,
    val minute: Int = 0,
    val timeDays: Set<DayOfWeek> = emptySet(),
    val placeName: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val radiusM: Int = Routine.DEFAULT_RADIUS_M,
    val edge: PlaceEdge = PlaceEdge.ENTER,
    val notifPackage: String = "",
    val notifKeyword: String = "",
    val deviceKind: DeviceKind = DeviceKind.CHARGER_CONNECTED,
    val deviceDetail: String = "",
    val eventMinutes: Int = 60,
    val weekdaysOnly: Boolean = false,
    /** Minutes before a trigger may run it again: 0 = every time, [Conditions.ONCE_A_DAY] = once a day. */
    val cooldownMin: Int = Conditions.DEFAULT_COOLDOWN_MIN,
    val onlyUnlocked: Boolean = false,
    val action: ActionKind = ActionKind.ASK,
    val prompt: String = "",
    val needsDevice: Boolean = false,
    val steps: List<RoutineStep> = emptyList(),
    val notifyText: String = "",
    val appPackage: String = "",
    val appLabel: String = "",
    val sendWithoutConfirm: Boolean = false,
    val sendTo: String = "",
    val sendBody: String = "",
    val sentence: String? = null,
    val base: Routine? = null,
) {
    val hasPlace: Boolean get() = lat != null && lng != null

    fun toRoutine(): RoutineParse {
        if (trigger == TriggerKind.PLACE && !hasPlace) return RoutineParse.Error(tr("Pick a place", "Pick a place"))
        val skipConfirm = sendWithoutConfirm && action == ActionKind.ASK
        if (skipConfirm && (sendTo.isBlank() || sendBody.isBlank())) {
            return RoutineParse.Error(tr("To send without confirming, enter a recipient and a message", "To send without confirming, enter a recipient and a message"))
        }
        val t: Trigger = when (trigger) {
            TriggerKind.TIME -> Trigger.Time(hour, minute, timeDays)
            TriggerKind.PLACE -> Trigger.Place(placeName.trim().ifEmpty { tr("Place", "Place") }, lat!!, lng!!, radiusM, edge)
            TriggerKind.NOTIFICATION -> Trigger.Notification(notifPackage.trim().ifEmpty { null }, notifKeyword.trim().ifEmpty { null })
            TriggerKind.DEVICE -> Trigger.Device(deviceKind, deviceDetail.trim().ifEmpty { null })
            TriggerKind.BEFORE_EVENT -> Trigger.BeforeEvent(eventMinutes)
        }
        val a: RoutineAction = when (action) {
            ActionKind.ASK -> RoutineAction.Ask(prompt.trim(), needsDevice, steps)
            ActionKind.NOTIFY -> RoutineAction.Notify(notifyText.trim())
            ActionKind.OPEN_APP -> RoutineAction.OpenApp(appPackage.trim(), appLabel.trim().ifEmpty { null })
        }
        val old = base?.conditions ?: Conditions()
        val conditions = old.copy(
            days = if (weekdaysOnly) WEEKDAYS else old.days?.takeIf { it != WEEKDAYS },
            onlyWhenUnlocked = onlyUnlocked,
            cooldownMin = cooldownMin,
        )
        val draft = (base ?: Routine(title = "", trigger = t, action = a)).copy(
            title = title.trim().ifEmpty { defaultTitle(t, a) },
            trigger = t,
            conditions = conditions,
            action = a,
            sendWithoutConfirm = skipConfirm,
            sendTo = sendTo.trim().takeIf { skipConfirm },
            sendBody = sendBody.trim().takeIf { skipConfirm },
            sentence = sentence ?: base?.sentence,
        )
        // The same checks as routine JSON (radius, package names, lengths…), then the stored fields back.
        return when (val checked = RoutineJson.parse(RoutineJson.encode(draft), fromModel = false)) {
            is RoutineParse.Ok -> RoutineParse.Ok(checked.routine)
            is RoutineParse.Error -> checked
        }
    }

    companion object {
        val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

        fun from(r: Routine): RoutineDraft {
            var d = RoutineDraft(
                title = r.title,
                weekdaysOnly = r.conditions.days == WEEKDAYS,
                cooldownMin = r.conditions.cooldownMin,
                onlyUnlocked = r.conditions.onlyWhenUnlocked,
                sendWithoutConfirm = r.sendWithoutConfirm,
                sendTo = r.sendTo.orEmpty(),
                sendBody = r.sendBody.orEmpty(),
                sentence = r.sentence,
                base = r,
            )
            d = when (val t = r.trigger) {
                is Trigger.Time -> d.copy(trigger = TriggerKind.TIME, hour = t.hour, minute = t.minute, timeDays = t.days)
                is Trigger.Place -> d.copy(trigger = TriggerKind.PLACE, placeName = t.name, lat = t.lat, lng = t.lng, radiusM = t.radiusM, edge = t.on)
                is Trigger.Notification -> d.copy(trigger = TriggerKind.NOTIFICATION, notifPackage = t.packageName.orEmpty(), notifKeyword = t.keyword.orEmpty())
                is Trigger.Device -> d.copy(trigger = TriggerKind.DEVICE, deviceKind = t.kind, deviceDetail = t.detail.orEmpty())
                is Trigger.BeforeEvent -> d.copy(trigger = TriggerKind.BEFORE_EVENT, eventMinutes = t.minutes)
            }
            return when (val a = r.action) {
                is RoutineAction.Ask -> d.copy(action = ActionKind.ASK, prompt = a.prompt, needsDevice = a.needsDevice, steps = a.steps)
                is RoutineAction.Notify -> d.copy(action = ActionKind.NOTIFY, notifyText = a.text)
                is RoutineAction.OpenApp -> d.copy(action = ActionKind.OPEN_APP, appPackage = a.packageName, appLabel = a.label.orEmpty())
            }
        }

        private fun defaultTitle(t: Trigger, a: RoutineAction): String = when (a) {
            is RoutineAction.Notify -> a.text
            is RoutineAction.OpenApp -> tr("Open ${a.label ?: "app"}", "${a.label ?: "앱"} 열기")
            is RoutineAction.Ask -> a.steps.firstOrNull()?.text ?: a.prompt
        }.ifBlank { RoutineText.whenText(t) }.take(Routine.MAX_TITLE)
    }
}

/** A starting point on the routine screen; place templates still need the place picked. */
data class RoutineTemplate(val title: String, val description: String, val draft: RoutineDraft)

/** The eight templates of the routine screen. */
object RoutineTemplates {
    /** Parcel notifications are written by local couriers, so the word follows the device region, not the app language. */
    fun parcelKeyword(): String = if (Region.country == "KR") "택배" else "deliver"

    val all: List<RoutineTemplate> get() = listOf(
        RoutineTemplate(
            tr("Morning briefing", "Morning briefing"), tr("Daily 07:30 · weather, today's schedule, important overnight notifications", "Daily 07:30 · weather, today's schedule, important overnight notifications"),
            RoutineDraft(
                title = tr("Morning briefing", "Morning briefing"), trigger = TriggerKind.TIME, hour = 7, minute = 30,
                prompt = tr("Give me a short briefing: today's weather, today's schedule and the important notifications that came overnight.", "Give me a short briefing: today's weather, today's schedule and the important notifications that came overnight."),
                steps = listOf(RoutineStep(tr("Weather", "Weather")), RoutineStep(tr("Today's schedule", "Today's schedule")), RoutineStep(tr("Important notifications", "Important notifications"))),
            ),
        ),
        RoutineTemplate(
            tr("Commute music", "Commute music"), tr("When I leave work · my usual playlist in the music app", "When I leave work · my usual playlist in the music app"),
            RoutineDraft(
                title = tr("Commute music", "Commute music"), trigger = TriggerKind.PLACE, placeName = tr("Work", "Work"), edge = PlaceEdge.EXIT, weekdaysOnly = true, cooldownMin = Conditions.ONCE_A_DAY,
                prompt = tr("Open the music app and play the playlist I listen to most.", "Open the music app and play the playlist I listen to most."), needsDevice = true,
                steps = listOf(RoutineStep(tr("Open the music app", "Open the music app"), true), RoutineStep(tr("Play the playlist", "Play the playlist"), true)),
            ),
        ),
        RoutineTemplate(
            tr("Silent mode at work", "Silent mode at work"), tr("When I arrive at work · silent mode, today's meetings", "When I arrive at work · silent mode, today's meetings"),
            RoutineDraft(
                title = tr("Work mode", "Work mode"), trigger = TriggerKind.PLACE, placeName = tr("Work", "Work"), edge = PlaceEdge.ENTER, weekdaysOnly = true, cooldownMin = Conditions.ONCE_A_DAY,
                prompt = tr("Switch the phone to silent (Do Not Disturb) and tell me when today's meetings are.", "Switch the phone to silent (Do Not Disturb) and tell me when today's meetings are."), needsDevice = true,
                steps = listOf(RoutineStep(tr("Turn on silent mode", "Turn on silent mode"), true), RoutineStep(tr("Tell me today's meeting times", "Tell me today's meeting times"))),
            ),
        ),
        RoutineTemplate(
            tr("Plan tomorrow when charging", "Plan tomorrow when charging"), tr("When charging starts (once a day) · summary of tomorrow's schedule", "When charging starts (once a day) · summary of tomorrow's schedule"),
            RoutineDraft(
                title = tr("Prep for tomorrow", "Prep for tomorrow"), trigger = TriggerKind.DEVICE, deviceKind = DeviceKind.CHARGER_CONNECTED, cooldownMin = Conditions.ONCE_A_DAY,
                prompt = tr("Lay out tomorrow's schedule in time order and tell me if there is anything to prepare.", "Lay out tomorrow's schedule in time order and tell me if there is anything to prepare."),
                steps = listOf(RoutineStep(tr("Organize tomorrow's schedule", "Organize tomorrow's schedule"))),
            ),
        ),
        RoutineTemplate(
            tr("Playlist when earphones connect", "Playlist when earphones connect"), tr("When earphones are plugged in or connected · play my playlist", "When earphones are plugged in or connected · play my playlist"),
            RoutineDraft(
                title = tr("Earphone music", "Earphone music"), trigger = TriggerKind.DEVICE, deviceKind = DeviceKind.HEADSET_PLUGGED,
                prompt = tr("Open the music app and play my playlist.", "Open the music app and play my playlist."), needsDevice = true,
                steps = listOf(RoutineStep(tr("Play the playlist", "Play the playlist"), true)),
            ),
        ),
        RoutineTemplate(
            tr("Sort parcel messages", "Sort parcel messages"), tr("When a '${parcelKeyword()}' notification arrives · courier, expected arrival, what to do", "When a '${parcelKeyword()}' notification arrives · courier, expected arrival, what to do"),
            RoutineDraft(
                title = tr("Parcel summary", "Parcel summary"), trigger = TriggerKind.NOTIFICATION, notifKeyword = parcelKeyword(),
                prompt = tr("Sort out this parcel notification: courier, expected arrival, and what I need to do.", "Sort out this parcel notification: courier, expected arrival, and what I need to do."),
                steps = listOf(RoutineStep(tr("Summarize parcel info", "Summarize parcel info"))),
            ),
        ),
        RoutineTemplate(
            tr("Leave-now alert 1 hour before", "Leave-now alert 1 hour before"), tr("1 hour before an event with a location · route and departure time", "1 hour before an event with a location · route and departure time"),
            RoutineDraft(
                title = tr("Leave-now alert", "Leave-now alert"), trigger = TriggerKind.BEFORE_EVENT, eventMinutes = 60,
                prompt = tr("Tell me how to get to this event's location and when I should leave.", "Tell me how to get to this event's location and when I should leave."),
                steps = listOf(RoutineStep(tr("Find the route", "Find the route")), RoutineStep(tr("Tell me when to leave", "Tell me when to leave"))),
            ),
        ),
        RoutineTemplate(
            tr("11 PM notification summary", "11 PM notification summary"), tr("Daily 23:00 · summary of today's notifications", "Daily 23:00 · summary of today's notifications"),
            RoutineDraft(
                title = tr("Notification summary", "Notification summary"), trigger = TriggerKind.TIME, hour = 23, minute = 0,
                prompt = tr("Summarize the notifications I got today. Put the ones that need a reply first.", "Summarize the notifications I got today. Put the ones that need a reply first."),
                steps = listOf(RoutineStep(tr("Only the ones needing a reply, on top", "Only the ones needing a reply, on top")), RoutineStep(tr("Summarize the rest", "Summarize the rest"))),
            ),
        ),
    )
}
