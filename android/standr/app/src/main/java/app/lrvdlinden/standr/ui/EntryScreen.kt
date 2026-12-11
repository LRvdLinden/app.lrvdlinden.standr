package app.lrvdlinden.standr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.Format
import app.lrvdlinden.standr.data.InputMode
import app.lrvdlinden.standr.data.NL
import app.lrvdlinden.standr.data.Reading
import app.lrvdlinden.standr.data.ReadingKind
import app.lrvdlinden.standr.data.UsageEngine
import app.lrvdlinden.standr.data.Utility
import app.lrvdlinden.standr.data.ZONE
import app.lrvdlinden.standr.data.startMillis
import app.lrvdlinden.standr.data.toLocalDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Leest "18.234,5", "18234,5" en "18234.5". */
fun parseNumber(text: String): Double? {
    val t = text.trim().replace(" ", "")
    if (t.isEmpty()) return null
    return if (t.contains(',')) t.replace(".", "").replace(',', '.').toDoubleOrNull() else t.toDoubleOrNull()
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(preset: Utility?, onPresetUsed: () -> Unit) {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    val active = data.activeUtilities
    var utility by rememberSaveable { mutableStateOf(active.firstOrNull { data.setup(it).mode != InputMode.AUTOMATISCH } ?: active.firstOrNull() ?: Utility.STROOM) }
    LaunchedEffect(preset) { if (preset != null) { utility = preset; onPresetUsed() } }
    val setupMode = data.setup(utility).mode
    var asStand by rememberSaveable(utility) { mutableStateOf(setupMode != InputMode.VERBRUIK) }
    var text by rememberSaveable(utility) { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf(LocalDate.now(ZONE).toEpochDay()) }
    var newMeter by rememberSaveable(utility) { mutableStateOf(false) }
    var saved by remember { mutableStateOf<String?>(null) }
    var pickDate by remember { mutableStateOf(false) }

    val date = LocalDate.ofEpochDay(day)
    val readings = data.readings(utility)
    val last = UsageEngine.lastStand(readings)
    val value = parseNumber(text)
    // stand: aan het eind van de gekozen dag (of nu, als dat vandaag is)
    val moment = if (date == LocalDate.now(ZONE)) System.currentTimeMillis() else date.plusDays(1).startMillis() - 60_000
    val warning = if (asStand && value != null) UsageEngine.check(value, moment, newMeter, readings) else null
    val diff = if (asStand && value != null && last != null && !newMeter) value - last.value else null

    ScreenList("Invullen", "Meterstand of verbruik") {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                active.forEach { u -> Chip(u.shortTitle, utility == u) { utility = u; saved = null } }
            }
        }
        item {
            Card {
                if (data.setup(utility).mode == InputMode.AUTOMATISCH) {
                    Text("${utility.title} komt automatisch binnen via Tibber. Je kunt hier een correctie invullen.", fontSize = 13.sp, color = S.c.muted)
                }
                PillRow(Modifier.fillMaxWidth()) {
                    Pill("Meterstand", asStand, { asStand = true }, Modifier.weight(1f))
                    Pill("Verbruik", !asStand, { asStand = false }, Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = text, onValueChange = { text = it; saved = null },
                    label = { Text(if (asStand) "Stand in ${utility.unit}" else "Verbruik in ${utility.unit}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (asStand) "Datum van de stand" else "Verbruik over de maand van",
                        modifier = Modifier.weight(1f), color = S.c.text,
                    )
                    TextButton(onClick = { pickDate = true }) {
                        Text(if (asStand) date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", NL))
                        else date.format(DateTimeFormatter.ofPattern("MMMM yyyy", NL)))
                    }
                }
                if (asStand) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Nieuwe meter", color = S.c.text)
                            Text("Zet aan als je meter is vervangen", fontSize = 12.sp, color = S.c.muted)
                        }
                        Switch(checked = newMeter, onCheckedChange = { newMeter = it })
                    }
                    if (last != null) {
                        Text("Vorige stand: ${Format.usage(last.value, utility)} op ${last.date.toLocalDate().format(DateTimeFormatter.ofPattern("d MMMM", NL))}",
                            fontSize = 12.sp, color = S.c.muted)
                    }
                    if (diff != null && diff >= 0) {
                        Text("Verbruik sinds de vorige stand: ${Format.usage(diff, utility)}", fontWeight = FontWeight.SemiBold, color = S.c.text)
                    }
                }
                warning?.let { Text(it, color = S.c.warning, fontSize = 13.sp) }
                Button(
                    onClick = {
                        val v = value ?: return@Button
                        val r = if (asStand) Reading(utility = utility, kind = ReadingKind.STAND, date = moment, value = v, isNewMeter = newMeter)
                        else {
                            val first = date.withDayOfMonth(1)
                            val end = minOf(first.plusMonths(1).startMillis(), System.currentTimeMillis().coerceAtLeast(first.startMillis() + 1))
                            Reading(utility = utility, kind = ReadingKind.VERBRUIK, date = end, periodStart = first.startMillis(), value = v)
                        }
                        StandrApp.store.addReading(r)
                        saved = "Opgeslagen: ${Format.usage(v, utility)}"
                        text = ""; newMeter = false
                    },
                    enabled = value != null,
                    colors = ButtonDefaults.buttonColors(containerColor = S.c.accent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                ) { Text("Opslaan", fontWeight = FontWeight.SemiBold) }
                saved?.let { Text(it, color = S.c.positive, fontSize = 13.sp) }
            }
        }
        item { SectionTitle("Eerdere invoer") }
        val recent = readings.filter { it.kind != ReadingKind.AUTOMATISCH }.sortedByDescending { it.date }.take(24)
        if (recent.isEmpty()) {
            item { Text("Nog niets ingevuld voor ${utility.shortTitle.lowercase(NL)}.", color = S.c.muted, fontSize = 14.sp) }
        }
        recent.forEach { r ->
            item(key = r.id) {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                (if (r.kind == ReadingKind.STAND) "Stand " else "Verbruik ") + Format.usage(r.value, r.utility),
                                fontWeight = FontWeight.SemiBold, color = S.c.text,
                            )
                            Text(r.date.toLocalDate().format(DateTimeFormatter.ofPattern("d MMMM yyyy", NL)) + if (r.isNewMeter) " · nieuwe meter" else "",
                                fontSize = 12.sp, color = S.c.muted)
                        }
                        IconButton(onClick = { StandrApp.store.deleteReading(r.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Verwijderen", tint = S.c.muted)
                        }
                    }
                }
            }
        }
        val autoCount = readings.count { it.kind == ReadingKind.AUTOMATISCH }
        if (autoCount > 0) item { Text("$autoCount dagen automatisch opgehaald via Tibber.", fontSize = 12.sp, color = S.c.muted) }
    }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    pickDate = false
                }) { Text("Kies") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Annuleer") } },
        ) { DatePicker(state = state) }
    }
    Spacer(Modifier.width(0.dp))
}
