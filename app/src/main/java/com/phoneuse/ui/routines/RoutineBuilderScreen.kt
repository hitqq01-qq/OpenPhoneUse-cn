package com.phoneuse.ui.routines

import com.phoneuse.i18n.tr
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.app.AppGraph
import com.phoneuse.phone.AndroidLocationSource
import com.phoneuse.phone.AndroidPhone
import com.phoneuse.phone.GeoPlace
import com.phoneuse.phone.LocationReply
import com.phoneuse.phone.LocationTool
import com.phoneuse.routine.ActionKind
import com.phoneuse.routine.Conditions
import com.phoneuse.routine.DeviceKind
import com.phoneuse.routine.PlaceEdge
import com.phoneuse.routine.PlaceResolver
import com.phoneuse.routine.Routine
import com.phoneuse.routine.RoutineDraft
import com.phoneuse.routine.RoutineEngine
import com.phoneuse.routine.RoutineParse
import com.phoneuse.routine.RoutineSystem
import com.phoneuse.routine.RoutineText
import com.phoneuse.routine.TriggerKind
import com.phoneuse.ui.cards.CardButton
import com.phoneuse.ui.theme.IconBtn
import com.phoneuse.ui.theme.PuButton
import com.phoneuse.ui.theme.ButtonKind
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.PuSwitch
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek

private val CLOCK = Regex("""([01]?\d|2[0-3]):([0-5]\d)""")
private val RADII = listOf(150, 200, 300, 500, 1000)
private val EVENT_MINUTES = listOf(15, 30, 60, 90, 120)
private val COOLDOWNS = listOf(0, 5, 15, Conditions.DEFAULT_COOLDOWN_MIN, Conditions.ONCE_A_DAY)

private fun cooldownLabel(m: Int): String = when {
    m <= 0 -> tr("Every time", "Every time")
    m >= Conditions.ONCE_A_DAY -> tr("Once a day", "Once a day")
    else -> RoutineText.minutes(m)
}

/**
 * Board RoutineBuilder: 언제 (five trigger chips and each one's fields; a place on the map with its radius),
 * 조건 (평일만, 하루 한 번, 잠금 풀려 있을 때), 할 일, and [한 번 해보기] / [루틴 저장]. Editing a saved routine adds 삭제.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutineBuilderScreen(
    initial: RoutineDraft,
    placesSupported: Boolean,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = pu
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val system = remember(context) { RoutineSystem.get(context) }
    var d by remember(initial) { mutableStateOf(initial) }
    var clock by remember(initial) { mutableStateOf(RoutineText.clock(initial.hour, initial.minute)) }
    var placeResults by remember { mutableStateOf<List<GeoPlace>>(emptyList()) }
    var picking by remember { mutableStateOf<((String, String) -> Unit)?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val editingSaved = d.base?.id?.takeIf { it != 0L }
    var placeNote by remember(initial) { mutableStateOf<String?>(null) }
    // A template's "회사": look it up in the user's place memories (or the map) right away.
    LaunchedEffect(initial) {
        if (initial.trigger == TriggerKind.PLACE && !initial.hasPlace && initial.placeName.isNotBlank() && placesSupported) {
            val found = try {
                PlaceResolver(AndroidPhone.geocoder(AppGraph.http), AppGraph.memories).resolve(initial.placeName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (found != null && !d.hasPlace) {
                d = d.copy(lat = found.lat, lng = found.lng)
                placeNote = listOfNotNull(PlaceResolver.label(found.from), found.address).joinToString(" · ")
            }
        }
    }

    fun built(): Routine? = when (val p = d.toRoutine()) {
        is RoutineParse.Ok -> p.routine
        is RoutineParse.Error -> {
            Toast.makeText(context, p.reason, Toast.LENGTH_SHORT).show()
            null
        }
    }

    fun searchPlace() {
        val q = d.placeName.trim()
        if (q.isEmpty()) return
        scope.launch {
            placeResults = try {
                AndroidPhone.geocoder(AppGraph.http).search(q, null, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (placeResults.isEmpty()) Toast.makeText(context, tr("Couldn't find '$q' on the map. Try an address", "Couldn't find '$q' on the map. Try an address"), Toast.LENGTH_SHORT).show()
        }
    }

    fun here() {
        scope.launch {
            when (val r = withContext(Dispatchers.IO) { LocationTool(AndroidLocationSource(context)).get() }) {
                is LocationReply.Ok -> d = d.copy(lat = r.lat, lng = r.lng, placeName = d.placeName.ifBlank { tr("Here", "Here") })
                LocationReply.PermissionNeeded -> Toast.makeText(context, tr("Location permission is needed", "Location permission is needed"), Toast.LENGTH_SHORT).show()
                is LocationReply.Failed -> Toast.makeText(context, tr("Couldn't get your location", "Couldn't get your location"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(c.bg)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)),
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 6.dp, end = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(PuIcons.Close, tr("Close", "Close"), onClose)
            Text(if (editingSaved != null) tr("Edit routine", "Edit routine") else tr("New routine", "New routine"), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text, textAlign = TextAlign.Center)
            if (editingSaved != null) IconBtn(PuIcons.Trash, tr("Delete routine", "Delete routine"), { confirmDelete = true }) else Spacer(Modifier.width(44.dp))
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            d.sentence?.let { Text("“$it”", fontSize = 13.sp, color = c.textSub) }
            Field(d.title, { d = d.copy(title = it) }, tr("Name (e.g. Work mode)", "Name (e.g. Work mode)"), Modifier.fillMaxWidth())

            Cap(tr("When", "When"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in TriggerKind.entries) Chip(k.label, d.trigger == k, { d = d.copy(trigger = k) })
            }
            when (d.trigger) {
                TriggerKind.TIME -> Section {
                    Field(
                        clock,
                        { v ->
                            clock = v
                            CLOCK.matchEntire(v.trim())?.let { m -> d = d.copy(hour = m.groupValues[1].toInt(), minute = m.groupValues[2].toInt()) }
                        },
                        "07:30",
                        Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (day in DayOfWeek.entries) {
                            Chip(RoutineText.dayLabel(day), day in d.timeDays, {
                                d = d.copy(timeDays = if (day in d.timeDays) d.timeDays - day else d.timeDays + day)
                            })
                        }
                    }
                    Text(if (d.timeDays.isEmpty()) tr("Every day if no days are picked", "Every day if no days are picked") else RoutineText.days(d.timeDays), fontSize = 12.5.sp, color = c.textSub)
                }
                TriggerKind.PLACE -> if (!placesSupported) {
                    Text(tr("Not available on this device · place routines need Google Play services", "Not available on this device · place routines need Google Play services"), fontSize = 13.sp, color = c.danger)
                } else {
                    val lat = d.lat
                    val lng = d.lng
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).border(1.dp, c.line, RoundedCornerShape(18.dp)),
                    ) {
                        if (lat != null && lng != null) RadiusMap(lat, lng, d.radiusM, Modifier.fillMaxWidth().height(128.dp))
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Field(d.placeName, { d = d.copy(placeName = it) }, tr("Place name or address", "Place name or address"), Modifier.weight(1f))
                                Spacer(Modifier.width(6.dp))
                                CardButton(tr("Search", "Search"), { searchPlace() }, height = 44.dp)
                            }
                            CardButton(tr("Use where I am now", "Use where I am now"), { here() }, Modifier.fillMaxWidth(), height = 40.dp)
                            for (p in placeResults.take(5)) {
                                Text(
                                    "${p.name} · ${p.address}",
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) {
                                        d = d.copy(lat = p.lat, lng = p.lng, placeName = d.placeName.ifBlank { p.name })
                                        placeNote = tr("Map search · ${p.address}", "Map search · ${p.address}")
                                        placeResults = emptyList()
                                    }.padding(vertical = 8.dp, horizontal = 4.dp),
                                    fontSize = 13.5.sp,
                                    color = c.text,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (lat == null) Text(tr("Search for a place or use your current location", "Search for a place or use your current location"), fontSize = 12.5.sp, color = c.textSub)
                            placeNote?.let { Text(it, fontSize = 12.5.sp, color = c.textSub) }
                            Text(tr("Arrive / leave", "Arrive / leave"), fontSize = 13.sp, color = c.textSub)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Chip(tr("On arrival", "On arrival"), d.edge == PlaceEdge.ENTER, { d = d.copy(edge = PlaceEdge.ENTER) })
                                Chip(tr("On leaving", "On leaving"), d.edge == PlaceEdge.EXIT, { d = d.copy(edge = PlaceEdge.EXIT) })
                            }
                            Text(tr("Range", "Range"), fontSize = 13.sp, color = c.textSub)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (r in RADII) Chip(radiusText(r), d.radiusM == r, { d = d.copy(radiusM = r) })
                            }
                        }
                    }
                }
                TriggerKind.NOTIFICATION -> Section {
                    AppPickRow(
                        label = d.notifPackage.takeIf { it.isNotEmpty() }?.let { appLabel(context, it) ?: it } ?: tr("All apps", "All apps"),
                        onPick = { picking = { _, pkg -> d = d.copy(notifPackage = pkg) } },
                        onClear = if (d.notifPackage.isNotEmpty()) ({ d = d.copy(notifPackage = "") }) else null,
                    )
                    Field(d.notifKeyword, { d = d.copy(notifKeyword = it) }, tr("Contains (e.g. parcel)", "Contains (e.g. parcel)"), Modifier.fillMaxWidth())
                    Text(tr("Notification text is written by someone else, so this routine always confirms before sending a message.", "Notification text is written by someone else, so this routine always confirms before sending a message."), fontSize = 12.5.sp, color = c.textSub)
                }
                TriggerKind.DEVICE -> Section {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((k, label) in listOf(
                            DeviceKind.CHARGER_CONNECTED to tr("Charging starts", "Charging starts"), DeviceKind.HEADSET_PLUGGED to tr("Headphones", "Headphones"),
                            DeviceKind.BLUETOOTH_CONNECTED to tr("Bluetooth (car, earbuds)", "Bluetooth (car, earbuds)"), DeviceKind.WIFI_CONNECTED to "Wi-Fi",
                        )) {
                            Chip(label, d.deviceKind == k, { d = d.copy(deviceKind = k) })
                        }
                    }
                    if (d.deviceKind == DeviceKind.BLUETOOTH_CONNECTED || d.deviceKind == DeviceKind.WIFI_CONNECTED) {
                        Field(
                            d.deviceDetail,
                            { d = d.copy(deviceDetail = it) },
                            if (d.deviceKind == DeviceKind.WIFI_CONNECTED) tr("Wi-Fi name (leave blank for any Wi-Fi)", "Wi-Fi name (leave blank for any Wi-Fi)") else tr("Device name (leave blank for any device)", "Device name (leave blank for any device)"),
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
                TriggerKind.BEFORE_EVENT -> Section {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (m in EVENT_MINUTES) Chip(tr("${RoutineText.minutes(m)} before", "${RoutineText.minutes(m)} before"), d.eventMinutes == m, { d = d.copy(eventMinutes = m) })
                    }
                    Text(tr("Only events with a location count. The calendar is re-read once a day and when events change.", "Only events with a location count. The calendar is re-read once a day and when events change."), fontSize = 12.5.sp, color = c.textSub)
                }
            }

            Cap(tr("Conditions", "Conditions"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(tr("Weekdays only", "Weekdays only"), d.weekdaysOnly, { d = d.copy(weekdaysOnly = !d.weekdaysOnly) })
                Chip(tr("Only when unlocked", "Only when unlocked"), d.onlyUnlocked, { d = d.copy(onlyUnlocked = !d.onlyUnlocked) })
            }
            // A time trigger fires once per set time; the others can fire again soon.
            if (d.trigger != TriggerKind.TIME) {
                Cap(tr("Run again after", "Run again after"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val choices = (COOLDOWNS + d.cooldownMin).distinct().sorted()
                    for (m in choices) Chip(cooldownLabel(m), d.cooldownMin == m, { d = d.copy(cooldownMin = m) })
                }
                val floor = (d.trigger == TriggerKind.NOTIFICATION || d.trigger == TriggerKind.DEVICE) && d.action != ActionKind.NOTIFY
                Text(
                    if (floor && d.cooldownMin < RoutineEngine.EVENT_MIN_COOLDOWN_MIN) {
                        tr("Routines started by a notification or device that use the model wait at least ${RoutineEngine.EVENT_MIN_COOLDOWN_MIN} minutes between runs.", "Routines started by a notification or device that use the model wait at least ${RoutineEngine.EVENT_MIN_COOLDOWN_MIN} minutes between runs.")
                    } else {
                        tr("How long before the same trigger can run it again. Run now doesn't count.", "How long before the same trigger can run it again. Run now doesn't count.")
                    },
                    fontSize = 12.5.sp,
                    color = c.textSub,
                )
            }

            Cap(tr("What to do", "What to do"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in ActionKind.entries) Chip(k.label, d.action == k, { d = d.copy(action = k) })
            }
            when (d.action) {
                ActionKind.ASK -> Section {
                    Field(d.prompt, { d = d.copy(prompt = it, steps = emptyList()) }, tr("What to do (e.g. silence the phone and tell me today's meetings)", "What to do (e.g. silence the phone and tell me today's meetings)"), Modifier.fillMaxWidth().heightIn(min = 72.dp), singleLine = false)
                    if (d.steps.isNotEmpty()) Steps(d.steps)
                    ToggleRow(tr("Needs phone control (opens and operates other apps)", "Needs phone control (opens and operates other apps)"), d.needsDevice) { d = d.copy(needsDevice = it) }
                    if (d.needsDevice) Text(tr("If the phone is locked, it doesn't run and sends a 'Run after unlocking' notification instead.", "If the phone is locked, it doesn't run and sends a 'Run after unlocking' notification instead."), fontSize = 12.5.sp, color = c.textSub)
                    ToggleRow(tr("Send without confirming", "Send without confirming"), d.sendWithoutConfirm) { d = d.copy(sendWithoutConfirm = it) }
                    if (d.sendWithoutConfirm) {
                        Field(d.sendTo, { d = d.copy(sendTo = it) }, tr("Recipient (exactly as shown on screen)", "Recipient (exactly as shown on screen)"), Modifier.fillMaxWidth())
                        Field(d.sendBody, { d = d.copy(sendBody = it) }, tr("Message (only when it is exactly this text)", "Message (only when it is exactly this text)"), Modifier.fillMaxWidth().heightIn(min = 56.dp), singleLine = false)
                    }
                    Text(
                        if (d.sendWithoutConfirm) {
                            tr("Sends without a confirmation card only to this recipient with exactly this text. Other people or text, runs started by a notification or event, SMS (send_sms), and payments or security still need confirmation.", "Sends without a confirmation card only to this recipient with exactly this text. Other people or text, runs started by a notification or event, SMS (send_sms), and payments or security still need confirmation.")
                        } else {
                            tr("Shows a confirmation card before sending a message.", "Shows a confirmation card before sending a message.")
                        },
                        fontSize = 12.5.sp,
                        color = c.textSub,
                    )
                }
                ActionKind.NOTIFY -> Section {
                    Field(d.notifyText, { d = d.copy(notifyText = it) }, tr("Notification text (doesn't call the model)", "Notification text (doesn't call the model)"), Modifier.fillMaxWidth())
                }
                ActionKind.OPEN_APP -> Section {
                    AppPickRow(
                        label = d.appLabel.ifEmpty { d.appPackage.ifEmpty { tr("Choose app", "Choose app") } },
                        onPick = { picking = { label, pkg -> d = d.copy(appPackage = pkg, appLabel = label) } },
                        onClear = null,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PuButton(tr("Try once", "Try once"), {
                built()?.let {
                    system.tryOnce(it)
                    Toast.makeText(context, tr("Running once", "Running once"), Toast.LENGTH_SHORT).show()
                }
            }, Modifier.weight(1f), kind = ButtonKind.OUTLINE, height = 50.dp, radius = 14.dp, fontSize = 14)
            PuButton(tr("Save routine", "Save routine"), {
                built()?.let {
                    scope.launch { if (system.edit { save(it) }) onSaved() else Toast.makeText(context, tr("Couldn't save", "Couldn't save"), Toast.LENGTH_SHORT).show() }
                }
            }, Modifier.weight(2f), kind = ButtonKind.PRIMARY, height = 50.dp, radius = 14.dp, fontSize = 15)
        }
    }

    picking?.let { onPicked ->
        AppPicker(onDismiss = { picking = null }) { label, pkg ->
            onPicked(label, pkg)
            picking = null
        }
    }
    if (confirmDelete && editingSaved != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete this routine?", "Delete this routine?")) },
            text = { Text(tr("‘${d.title}’ will be deleted. Chat history stays.", "‘${d.title}’ will be deleted. Chat history stays.")) },
            confirmButton = {
                TextButton({
                    confirmDelete = false
                    scope.launch { if (system.edit { delete(editingSaved) }) onSaved() else Toast.makeText(context, tr("Couldn't save", "Couldn't save"), Toast.LENGTH_SHORT).show() }
                }) { Text(tr("Delete", "Delete")) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(tr("Cancel", "Cancel")) } },
        )
    }
}

@Composable
private fun Section(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = pu.text)
        PuSwitch(on, onChange, label)
    }
}

@Composable
private fun AppPickRow(label: String, onPick: () -> Unit, onClear: (() -> Unit)?) {
    val c = pu
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.inputBorder, shape)
            .clickable(role = Role.Button, onClickLabel = tr("Choose app", "Choose app"), onClick = onPick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr("App", "App"), fontSize = 14.sp, color = c.textSub)
        Text(label, Modifier.weight(1f).padding(start = 10.dp), fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (onClear != null) Text(tr("All apps", "All apps"), Modifier.clickable(role = Role.Button, onClick = onClear).padding(4.dp), fontSize = 13.sp, color = c.textSub)
    }
}

/** Installed apps to choose from, filtered by name. */
@Composable
private fun AppPicker(onDismiss: () -> Unit, onPick: (String, String) -> Unit) {
    val context = LocalContext.current
    val apps = remember(context) { launchableApps(context) }
    var query by remember { mutableStateOf("") }
    val shown = apps.filter { query.isBlank() || it.first.contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Choose app", "Choose app")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(query, { query = it }, tr("App name", "App name"), Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                    items(shown, key = { it.second }) { (label, pkg) ->
                        Text(
                            label,
                            Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(label, pkg) }.padding(vertical = 10.dp),
                            fontSize = 15.sp,
                            color = pu.text,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(tr("Close", "Close")) } },
    )
}
