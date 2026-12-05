package com.phoneuse.ui.settings

import com.phoneuse.i18n.tr
import com.phoneuse.app.AssistAction
import com.phoneuse.app.ControlSpeed
import com.phoneuse.app.FontSize
import com.phoneuse.app.QuietHours
import com.phoneuse.app.ScreenContent
import com.phoneuse.app.SettingsStore
import com.phoneuse.app.UnfoldedLayout
import com.phoneuse.app.VoiceLanguage

/** The settings that open a choice dialog. */
enum class Choice { RETENTION, ASSIST, SPEED, SUMMARY, QUIET, FONT, UNFOLDED, VOICE, DICTATION_WAIT, SCREEN }

val RETENTION_LABELS get() = listOf(30 to tr("30 days", "30 days"), 90 to tr("90 days", "90 days"), 365 to tr("1 year", "1 year"), 0 to tr("Forever", "Forever"))
val ASSIST_LABELS get() = listOf(AssistAction.SUGGEST to tr("Ideas for this screen", "Ideas for this screen"), AssistAction.TYPE to tr("Talk right away", "Talk right away"))
val SPEED_LABELS get() = listOf(ControlSpeed.FAST to tr("Fast", "Fast"), ControlSpeed.NORMAL to tr("Normal", "Normal"), ControlSpeed.SLOW to tr("Slow", "Slow"))
val FONT_LABELS get() = listOf(FontSize.DEFAULT to tr("Default", "Default"), FontSize.LARGE to tr("Large", "Large"), FontSize.LARGEST to tr("Largest", "Largest"))
val UNFOLDED_LABELS get() = listOf(UnfoldedLayout.SIDE_BY_SIDE to tr("Chat + result side by side", "Chat + result side by side"), UnfoldedLayout.CHAT_ONLY to tr("Chat only", "Chat only"))
val VOICE_LABELS get() = listOf(VoiceLanguage.KOREAN to "한국어", VoiceLanguage.ENGLISH to "English", VoiceLanguage.SYSTEM to tr("Device language", "Device language"))
val DICTATION_WAIT_LABELS get() = SettingsStore.DICTATION_WAIT_OPTIONS.map { it to tr("$it seconds", "$it seconds") }
val SCREEN_LABELS get() = listOf(ScreenContent.ALL to tr("Everything", "Everything"), ScreenContent.TEXT_ONLY to tr("Text only", "Text only"))

/** "오늘 요약 받기" times (minutes of the day); -1 = off. */
val SUMMARY_OPTIONS = listOf(-1, 7 * 60, 8 * 60, 12 * 60, 18 * 60, 20 * 60, 21 * 60, 22 * 60)

/** "방해하지 않는 시간" spans; the first is off. */
val QUIET_OPTIONS = listOf(
    QuietHours(on = false),
    QuietHours(true, 22 * 60, 7 * 60),
    QuietHours(true, 23 * 60, 7 * 60),
    QuietHours(true, 23 * 60, 6 * 60),
    QuietHours(true, 0, 8 * 60),
)

fun <T> label(options: List<Pair<T, String>>, value: T): String = options.firstOrNull { it.first == value }?.second.orEmpty()

private fun hhmm(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)

fun summaryLabel(minute: Int): String = if (minute < 0) tr("Off", "Off") else hhmm(minute)

/** "23:00–07:00", or "끄기". */
fun quietLabel(q: QuietHours): String = if (!q.on) tr("Off", "Off") else "${hhmm(q.startMin)}–${hhmm(q.endMin)}"
