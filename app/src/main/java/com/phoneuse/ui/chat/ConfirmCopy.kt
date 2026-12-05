package com.phoneuse.ui.chat

import com.phoneuse.agent.FileModule
import com.phoneuse.i18n.tr
import com.phoneuse.phone.AlarmTool
import com.phoneuse.phone.CallTool
import com.phoneuse.phone.ContactAdder
import com.phoneuse.phone.SmsTool
import com.phoneuse.risk.RiskCategory

/** Wording of a confirmation card, shared by the chat screen and the overlay. */
data class ConfirmCopy(
    /** The small coloured label, e.g. "삭제 확인". */
    val kicker: String,
    val question: String,
    /** Detail lines for the grey box under the question. */
    val details: List<String>,
    /** Details are paths and are drawn in the mono font. */
    val monoDetails: Boolean,
    val note: String?,
    val allowLabel: String,
)

fun confirmCopy(category: RiskCategory, summary: String): ConfirmCopy {
    val trash = if (category == RiskCategory.DELETE) FileModule.parseTrash(summary) else null
    if (trash != null) {
        val (paths, extra) = trash
        val total = paths.size + extra
        return ConfirmCopy(
            kicker = tr("Confirm delete", "Confirm delete"),
            question = tr("Move $total file${if (total == 1) "" else "s"} to the trash?", "파일 ${total}개를 휴지통으로 옮길까요?"),
            details = paths + listOfNotNull(if (extra > 0) tr("$extra more", "$extra more") else null),
            monoDetails = true,
            note = tr("Moves them to the app's trash folder (.PhoneUseTrash). You can restore them later.", "Moves them to the app's trash folder (.PhoneUseTrash). You can restore them later."),
            allowLabel = tr("Move to trash", "Move to trash"),
        )
    }
    if (category == RiskCategory.SEND && summary.startsWith(SmsTool.CONFIRM_PREFIX)) {
        // Who it goes to (the number, or "name (number)"), then the whole text as it will go out (the details box scrolls).
        val rest = summary.removePrefix(SmsTool.CONFIRM_PREFIX)
        val to = rest.substringBefore('\n').trim()
        val named = to.any(Char::isLetter)
        val body = rest.substringAfter('\n', "")
        return ConfirmCopy(
            kicker = tr("Confirm text message", "Confirm text message"),
            question = tr("Send this text to $to?", if (named) "${to}에게 이 문자를 보낼까요?" else "${to}에 이 문자를 보낼까요?"),
            details = listOf(body),
            monoDetails = false,
            note = tr("To $to · ${body.length} characters", "${if (named) "받는 사람" else "받는 번호"} $to · ${body.length}자"),
            allowLabel = tr("Send", "Send"),
        )
    }
    if (category == RiskCategory.SEND && summary.startsWith(CallTool.CONFIRM_PREFIX)) {
        val rest = summary.removePrefix(CallTool.CONFIRM_PREFIX)
        val number = rest.substringBefore('\n').trim()
        val name = rest.substringAfter('\n', "").trim()
        return ConfirmCopy(
            kicker = tr("Confirm call", "Confirm call"),
            question = if (name.isEmpty()) tr("Call $number?", "Call $number?") else tr("Call $name?", "Call $name?"),
            details = if (name.isEmpty()) emptyList() else listOf(number),
            monoDetails = false,
            note = tr("The call starts right away.", "The call starts right away."),
            allowLabel = tr("Call", "Call"),
        )
    }
    if (category == RiskCategory.CHANGE && summary.startsWith(AlarmTool.ALARM_PREFIX)) {
        // The time, then the repeat days and the name when there are any.
        val lines = summary.removePrefix(AlarmTool.ALARM_PREFIX).split('\n').map { it.trim() }
        val time = lines.first()
        return ConfirmCopy(
            kicker = tr("Confirm alarm", "Confirm alarm"),
            question = tr("Set an alarm for $time?", "Set an alarm for $time?"),
            details = lines.drop(1).filter { it.isNotEmpty() },
            monoDetails = false,
            note = null,
            allowLabel = tr("Set", "Set"),
        )
    }
    if (category == RiskCategory.CHANGE && summary.startsWith(AlarmTool.TIMER_PREFIX)) {
        val lines = summary.removePrefix(AlarmTool.TIMER_PREFIX).split('\n').map { it.trim() }
        val length = lines.first()
        return ConfirmCopy(
            kicker = tr("Confirm timer", "Confirm timer"),
            question = tr("Start a $length timer?", "Start a $length timer?"),
            details = lines.drop(1).filter { it.isNotEmpty() },
            monoDetails = false,
            note = null,
            allowLabel = tr("Start", "Start"),
        )
    }
    if (category == RiskCategory.CHANGE && summary.startsWith(ContactAdder.CONFIRM_PREFIX)) {
        return ConfirmCopy(
            kicker = tr("Confirm new contact", "Confirm new contact"),
            question = tr("Save this contact?", "Save this contact?"),
            details = summary.removePrefix(ContactAdder.CONFIRM_PREFIX).split('\n').map { it.trim() }.filter { it.isNotEmpty() },
            monoDetails = false,
            note = null,
            allowLabel = tr("Save", "Save"),
        )
    }
    val details = listOf(summary.trim()).filter { it.isNotEmpty() }
    return when (category) {
        RiskCategory.MONEY -> ConfirmCopy(tr("Confirm payment", "Confirm payment"), tr("This leads to a payment. Continue?", "This leads to a payment. Continue?"), details, false, null, tr("Allow payment", "Allow payment"))
        RiskCategory.SECURITY -> ConfirmCopy(tr("Confirm security action", "Confirm security action"), tr("This affects your account or permissions. Continue?", "This affects your account or permissions. Continue?"), details, false, null, tr("Allow", "Allow"))
        RiskCategory.DELETE -> ConfirmCopy(tr("Confirm delete", "Confirm delete"), tr("This deletes something. Continue?", "This deletes something. Continue?"), details, false, null, tr("Allow delete", "Allow delete"))
        RiskCategory.SEND -> ConfirmCopy(tr("Confirm send", "Confirm send"), tr("Send it as is?", "Send it as is?"), details, false, null, tr("Send", "Send"))
        RiskCategory.CHANGE -> ConfirmCopy(tr("Confirm change", "Confirm change"), tr("This changes a phone setting. Go ahead?", "This changes a phone setting. Go ahead?"), details, false, null, tr("Continue", "Continue"))
    }
}
