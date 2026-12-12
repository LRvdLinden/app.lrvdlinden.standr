package app.lrvdlinden.standr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.Format
import app.lrvdlinden.standr.data.NL
import app.lrvdlinden.standr.data.OneOffCost
import app.lrvdlinden.standr.data.Supplier
import app.lrvdlinden.standr.data.Tariffs
import app.lrvdlinden.standr.data.Utility
import app.lrvdlinden.standr.data.toLocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun TariffsScreen() {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Supplier?>(null) }
    var addOneOff by remember { mutableStateOf(false) }

    ScreenList("Tarieven ${Tariffs.YEAR}", "Jouw tarieven, incl. btw") {
        data.activeUtilities.forEach { u ->
            item {
                val s = data.supplier(u)
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UtilityBadge(u, 32)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(u.title, fontWeight = FontWeight.Bold, color = S.c.text)
                            Text(s?.name ?: "Geen leverancier gekozen", fontSize = 12.sp, color = S.c.muted)
                        }
                        TextButton(onClick = {
                            editing = s ?: Supplier(name = "", utility = u, isCustom = true)
                        }) { Text("Wijzig") }
                    }
                    if (s != null) {
                        tariffRows(s).forEach { (label, value) -> KeyValue(label, value) }
                        if (s.note.isNotBlank()) Text(s.note, fontSize = 12.sp, color = S.c.muted)
                    }
                }
            }
        }
        item {
            Card(onClick = { editing = Supplier(name = "", utility = data.activeUtilities.firstOrNull() ?: Utility.STROOM, isCustom = true) }) {
                Text("Eigen leverancier aanmaken", fontWeight = FontWeight.SemiBold, color = S.c.accent)
                Text("Staat je leverancier er niet bij? Vul zelf alle kosten in.", fontSize = 12.sp, color = S.c.muted)
            }
        }
        // Tarieven van andere jaren van dezelfde leverancier (bv. warmte 2027, automatisch aangemaakt)
        val otherYears = data.activeUtilities.flatMap { u ->
            val sel = data.supplier(u) ?: return@flatMap emptyList()
            data.suppliers.filter { it.utility == u && it.id != sel.id && it.year != sel.year && it.isCustom == sel.isCustom && it.name.equals(sel.name, ignoreCase = true) }
        }.sortedWith(compareBy({ it.utility.ordinal }, { it.year }))
        if (otherYears.isNotEmpty()) {
            item { SectionTitle("Andere jaren") }
            otherYears.forEach { s ->
                item(key = "year-" + s.id) {
                    Card {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UtilityBadge(s.utility, 32)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text("${s.utility.title} ${s.year}", fontWeight = FontWeight.Bold, color = S.c.text)
                                Text(s.name, fontSize = 12.sp, color = S.c.muted)
                            }
                            TextButton(onClick = { editing = s }) { Text("Wijzig") }
                        }
                        tariffRows(s).forEach { (label, value) -> KeyValue(label, value) }
                        if (s.note.isNotBlank()) Text(s.note, fontSize = 12.sp, color = S.c.muted)
                    }
                }
            }
        }
        val custom = data.suppliers.filter { it.isCustom }
        if (custom.isNotEmpty()) {
            item { SectionTitle("Eigen leveranciers") }
            custom.forEach { s ->
                item(key = s.id) {
                    Card(onClick = { editing = s }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${s.name} · ${s.utility.shortTitle}", modifier = Modifier.weight(1f), color = S.c.text)
                            IconButton(onClick = { StandrApp.store.deleteSupplier(s.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Verwijderen", tint = S.c.muted)
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Eenmalige kosten") }
        data.oneOffs.sortedByDescending { it.date }.forEach { o ->
            item(key = o.id) {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(o.name, color = S.c.text)
                            Text("${o.utility.shortTitle} · ${o.date.toLocalDate().format(DateTimeFormatter.ofPattern("d MMMM yyyy", NL))}", fontSize = 12.sp, color = S.c.muted)
                        }
                        Text(Format.euro(o.amount), fontWeight = FontWeight.SemiBold, color = S.c.text)
                        IconButton(onClick = { StandrApp.store.deleteOneOff(o.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Verwijderen", tint = S.c.muted)
                        }
                    }
                }
            }
        }
        item {
            Card(onClick = { addOneOff = true }) { Text("+ Eenmalige kost toevoegen", fontWeight = FontWeight.SemiBold, color = S.c.accent) }
        }
        item {
            val updatedAt by app.lrvdlinden.standr.data.RemoteCatalog.updatedAt.collectAsStateWithLifecycle()
            val refreshing by app.lrvdlinden.standr.data.RemoteCatalog.refreshing.collectAsStateWithLifecycle()
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var message by remember { mutableStateOf<String?>(null) }
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            updatedAt?.let {
                                "Tarieven bijgewerkt op " + java.time.Instant.ofEpochMilli(it).atZone(app.lrvdlinden.standr.data.ZONE)
                                    .format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", java.util.Locale("nl", "NL")))
                            } ?: "Ingebouwde tarieven van deze versie",
                            fontWeight = FontWeight.SemiBold, color = S.c.text, fontSize = 14.sp,
                        )
                        Text(
                            message ?: "Standr haalt nieuwe tarieven van de server. Wat je zelf hebt aangepast, blijft altijd staan.",
                            fontSize = 12.sp, color = S.c.muted,
                        )
                    }
                    TextButton(enabled = !refreshing, onClick = {
                        scope.launch {
                            val ok = app.lrvdlinden.standr.data.RemoteCatalog.refreshAndApply(force = true)
                            message = if (ok) "De tarieven zijn bijgewerkt." else "Geen nieuwe tarieven opgehaald (offline of de server is niet bereikbaar)."
                        }
                    }) { Text(if (refreshing) "Bezig…" else "Vernieuwen") }
                }
            }
        }
        item {
            Text(
                "Energiebelasting ${Tariffs.YEAR}: € 0,1108 per kWh en € 0,7268 per m³ gas. Vermindering energiebelasting € 628,96 per jaar. " +
                    "Belasting op leidingwater € 0,477 per m³. Warmte: ACM-maximum € 40,97 per GJ (2027: € 59,31 per GJ).",
                fontSize = 12.sp, color = S.c.muted,
            )
        }
    }

    editing?.let { s -> SupplierEditor(s, onDismiss = { editing = null }) }
    if (addOneOff) OneOffDialog(data.activeUtilities.ifEmpty { Utility.entries.toList() }) { addOneOff = false }
}

fun tariffRows(s: Supplier): List<Pair<String, String>> = buildList {
    val u = s.utility.unit
    if (s.isDynamic) {
        add("Dynamisch: marktprijs + opslag" to "${Format.price(s.dynamicMarkup)} /$u")
        add("Energiebelasting" to "${Format.price(s.energyTaxPerUnit)} /$u")
        add("Gemiddelde (zonder live prijs)" to "${Format.price(s.unitPrice)} /$u")
    } else add("Prijs per $u" to "${Format.price(s.unitPrice)} /$u")
    if (s.extraTaxPerUnit > 0) add("Belasting op leidingwater" to "${Format.price(s.extraTaxPerUnit)} /$u")
    if (s.fixedPerYear > 0) add((if (s.utility == Utility.STROOM || s.utility == Utility.GAS) "Vaste leveringskosten" else "Vastrecht / vaste kosten") to "${Format.euro(s.fixedPerYear)} /jaar")
    if (s.gridPerYear > 0) add("Netbeheerkosten" to "${Format.euro(s.gridPerYear)} /jaar")
    if (s.meterPerYear > 0) add("Meetkosten" to "${Format.euro(s.meterPerYear)} /jaar")
    if (s.rentPerYear > 0) add("Huur afleverset" to "${Format.euro(s.rentPerYear)} /jaar")
    if (s.reductionPerYear > 0) add("Vermindering energiebelasting" to "− ${Format.euro(s.reductionPerYear)} /jaar")
}

/** Leverancier aanpassen of een eigen leverancier aanmaken, met alle kosten. */
@Composable
fun SupplierEditor(initial: Supplier, onDismiss: () -> Unit) {
    var s by remember { mutableStateOf(initial) }
    val fields = remember {
        mutableStateOf(
            mapOf(
                "unit" to num(initial.unitPrice), "markup" to num(initial.dynamicMarkup), "etax" to num(initial.energyTaxPerUnit),
                "extra" to num(initial.extraTaxPerUnit), "fixed" to num(initial.fixedPerYear), "grid" to num(initial.gridPerYear),
                "meter" to num(initial.meterPerYear), "rent" to num(initial.rentPerYear), "red" to num(initial.reductionPerYear),
            )
        )
    }
    fun f(key: String) = fields.value[key] ?: ""
    fun set(key: String, v: String) { fields.value = fields.value + (key to v) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(S.c.background).statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Annuleer") }
                Text(if (initial.isCustom && initial.name.isBlank()) "Eigen leverancier" else "Tarieven", modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold, fontSize = 18.sp, color = S.c.text)
                TextButton(enabled = s.name.isNotBlank(), onClick = {
                    val p = { k: String -> parseNumber(f(k)) ?: 0.0 }
                    StandrApp.store.saveSupplier(
                        s.copy(
                            unitPrice = p("unit"), dynamicMarkup = p("markup"), energyTaxPerUnit = p("etax"), extraTaxPerUnit = p("extra"),
                            fixedPerYear = p("fixed"), gridPerYear = p("grid"), meterPerYear = p("meter"), rentPerYear = p("rent"),
                            reductionPerYear = p("red"),
                        ),
                        // Een record van een ander jaar (bv. 2027) aanpassen kiest het niet als huidige leverancier.
                        select = s.year == Tariffs.YEAR,
                    )
                    onDismiss()
                }) { Text("Bewaar", fontWeight = FontWeight.Bold) }
            }
            OutlinedTextField(s.name, { s = s.copy(name = it) }, label = { Text("Naam leverancier") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (initial.isCustom) {
                Text("Voorziening", color = S.c.muted, fontSize = 13.sp)
                PillRow(Modifier.fillMaxWidth()) {
                    Utility.entries.forEach { u -> Pill(u.shortTitle, s.utility == u, { s = s.copy(utility = u) }, Modifier.weight(1f)) }
                }
            }
            if (s.utility == Utility.STROOM || s.utility == Utility.GAS) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Dynamisch contract", color = S.c.text)
                        Text("Prijs volgt de markt per uur of dag", fontSize = 12.sp, color = S.c.muted)
                    }
                    Switch(checked = s.isDynamic, onCheckedChange = { s = s.copy(isDynamic = it) })
                }
            }
            val u = s.utility.unit
            Text("Alle bedragen inclusief btw", fontSize = 12.sp, color = S.c.muted)
            money("Prijs per $u" + if (s.isDynamic) " (gemiddeld)" else "", f("unit")) { set("unit", it) }
            if (s.isDynamic) {
                money("Opslag / inkoopvergoeding per $u", f("markup")) { set("markup", it) }
                money("Energiebelasting per $u", f("etax")) { set("etax", it) }
            }
            if (s.utility == Utility.WATER) money("Belasting op leidingwater per m³", f("extra")) { set("extra", it) }
            money(if (s.utility == Utility.WATER) "Vastrecht per jaar" else "Vaste (leverings)kosten per jaar", f("fixed")) { set("fixed", it) }
            if (s.utility == Utility.STROOM || s.utility == Utility.GAS) money("Netbeheerkosten per jaar", f("grid")) { set("grid", it) }
            if (s.utility == Utility.WARMTE) {
                money("Meetkosten per jaar", f("meter")) { set("meter", it) }
                money("Huur afleverset per jaar", f("rent")) { set("rent", it) }
            }
            if (s.utility == Utility.STROOM) money("Vermindering energiebelasting per jaar", f("red")) { set("red", it) }
            Text("Eenmalige kosten (bijv. aansluiting of nieuwe meter) voeg je toe onder Tarieven › Eenmalige kosten.", fontSize = 12.sp, color = S.c.muted)
        }
    }
}

private fun num(v: Double): String = if (v == 0.0) "" else Format.number(v, if (v < 10) 4 else 2).trimEnd('0').trimEnd(',')

@Composable
private fun money(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, prefix = { Text("€ ") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun OneOffDialog(utilities: List<Utility>, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var utility by remember { mutableStateOf(utilities.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Eenmalige kost") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Omschrijving") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, label = { Text("Bedrag incl. btw") }, prefix = { Text("€ ") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                PillRow(Modifier.fillMaxWidth()) {
                    utilities.forEach { u -> Pill(u.shortTitle, utility == u, { utility = u }, Modifier.weight(1f)) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && parseNumber(amount) != null, onClick = {
                StandrApp.store.addOneOff(OneOffCost(name = name.trim(), utility = utility, amount = parseNumber(amount) ?: 0.0, date = System.currentTimeMillis()))
                onDismiss()
            }) { Text("Toevoegen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuleer") } },
    )
}
