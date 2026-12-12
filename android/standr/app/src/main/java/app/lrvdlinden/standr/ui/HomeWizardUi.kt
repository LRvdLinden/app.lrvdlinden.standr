package app.lrvdlinden.standr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.Format
import app.lrvdlinden.standr.data.HomeWizardDevice
import app.lrvdlinden.standr.data.HomeWizardSync
import app.lrvdlinden.standr.data.InputMode
import app.lrvdlinden.standr.data.Utility
import app.lrvdlinden.standr.net.HomeWizard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Live verbruik van de HomeWizard-meters op Overzicht. Ververst elke 2 seconden zolang het scherm open is. */
@Composable
fun HomeWizardNowCard() {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    val live by HomeWizardSync.live.collectAsStateWithLifecycle()
    val errors by HomeWizardSync.errors.collectAsStateWithLifecycle()
    val devices = data.homeWizard.filter { it.live }
    LaunchedEffect(devices.map { it.id + it.host + it.apiVersion }) {
        while (true) {
            for (d in devices) HomeWizardSync.poll(d)
            delay(2_000)
        }
    }
    Card {
        Text("Nu", fontWeight = FontWeight.SemiBold, color = S.c.text)
        devices.forEach { d ->
            val m = live[d.id]
            val err = errors[d.id]
            if (m == null) {
                if (err != null) KeyValue(d.typeName, "–", err) else KeyValue(d.typeName, "…", "Verbinden met de meter")
            } else if (d.isWater) {
                KeyValue("Water nu", (m.waterLpm?.let { Format.number(it, 1) } ?: "–") + " l/min",
                    m.waterM3?.let { "Meterstand " + Format.usage(it, Utility.WATER) } ?: d.name, Utility.WATER.color)
            } else {
                val w = m.powerW
                KeyValue(if (w != null && w < 0) "Teruglevering nu" else "Stroom nu",
                    (w?.let { Format.number(kotlin.math.abs(it), 0) } ?: "–") + " W",
                    m.importKwh?.let { "Meterstand " + Format.usage(it, Utility.STROOM) } ?: d.name, Utility.STROOM.color)
                val gas = m.gasM3
                if (gas != null) KeyValue("Gasmeter", Format.usage(gas, Utility.GAS), "Laatste stand van de gasmeter", Utility.GAS.color)
            }
            if (m != null && err != null) Text(err, fontSize = 12.sp, color = S.c.warning)
        }
        Text("Via HomeWizard, alleen in je eigen wifi.", fontSize = 12.sp, color = S.c.muted)
    }
}

/** HomeWizard-koppeling in Instellingen: zoeken, koppelen en per meter kiezen wat er gebeurt. */
@Composable
fun HomeWizardCard() {
    val store = StandrApp.store
    val data by store.data.collectAsStateWithLifecycle()
    val errors by HomeWizardSync.errors.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<HomeWizard.Found>>(emptyList()) }
    var host by remember { mutableStateOf("") }

    fun add(f: HomeWizard.Found) {
        scope.launch {
            busy = true
            try {
                var api = f.apiVersion
                if (f.productType.equals("HWE-P1", ignoreCase = true) && f.apiVersion >= 2) {
                    try {
                        val p = HomeWizard.pair(f.host) { left -> status = "Druk nu op de knop van je P1-meter (nog $left seconden)…" }
                        store.setHomeWizardSecret(f.id, p.token, p.certSha256)
                        api = 2
                    } catch (e: Exception) {
                        if (!f.v1Enabled) throw e
                        // Valt terug op v1 als die aan staat.
                        api = 1
                    }
                } else {
                    api = 1
                }
                val tibber = store.tibberToken != null || data.setup(Utility.STROOM).mode == InputMode.AUTOMATISCH
                val device = HomeWizardDevice(
                    id = f.id, name = f.name, productType = f.productType, host = f.host, apiVersion = api,
                    live = true, store = true,
                    storeStroom = !tibber,
                    storeGas = data.setup(Utility.GAS).isActive && data.setup(Utility.GAS).mode != InputMode.AUTOMATISCH,
                )
                // Eerst meten: dan weet je meteen of het werkt (bij v1: staat Lokale API aan?).
                val m = HomeWizardSync.poll(device, save = false)
                store.saveHomeWizard(device)
                if (m != null) HomeWizardSync.saveStands(device, m)
                HomeWizardSync.schedule(context)
                found = found.filter { it.id != f.id }
                status = if (m != null) "${device.typeName} gekoppeld." else
                    "${device.typeName} toegevoegd, maar nog niet bereikbaar: ${HomeWizardSync.errors.value[device.id] ?: "controleer je wifi"}"
            } catch (e: Exception) {
                status = e.message ?: "Koppelen lukte niet."
            } finally {
                busy = false
            }
        }
    }

    Card {
        Text("HomeWizard", fontWeight = FontWeight.SemiBold, color = S.c.text)
        Text(
            "Koppel je HomeWizard P1-meter en watermeter voor je verbruik van dit moment en om meterstanden op te slaan. " +
                "Dit werkt alleen als je telefoon in je eigen wifi zit. De meters bewaren zelf geen historie: Standr bouwt die op vanaf het koppelen. " +
                "De watermeter werkt alleen via USB-stroom en met ‘Lokale API’ aan in de HomeWizard-app. " +
                "Bij een P1-meter met nieuwe firmware druk je bij het koppelen één keer op de knop van de meter.",
            fontSize = 12.sp, color = S.c.muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                scope.launch {
                    busy = true; status = "Zoeken in je wifi…"
                    val all = try { HomeWizard.discover(context) } catch (_: Exception) { emptyList() }
                    found = all.filter { f -> data.homeWizard.none { it.id == f.id } }
                    status = if (found.isEmpty()) "Geen nieuwe meters gevonden. Vul anders het IP-adres in (te zien in de HomeWizard-app of je router)." else null
                    busy = false
                }
            }, enabled = !busy) { Text("Zoeken in je wifi") }
        }
        found.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, color = S.c.text)
                    Text("${HomeWizard.productName(f.productType)} · ${f.host} · API v${f.apiVersion}", fontSize = 12.sp, color = S.c.muted)
                }
                TextButton(onClick = { add(f) }, enabled = !busy) { Text("Koppelen") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(host, { host = it }, label = { Text("IP-adres") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = {
                scope.launch {
                    busy = true; status = "Meter zoeken op ${host.trim()}…"
                    val f = try { HomeWizard.identify(host) } catch (_: Exception) { null }
                    busy = false
                    if (f == null) status = "Geen HomeWizard-meter gevonden op dit adres. Staat ‘Lokale API’ aan in de HomeWizard-app?"
                    else { status = null; add(f) }
                }
            }, enabled = host.isNotBlank() && !busy) { Text("Toevoegen") }
        }
        status?.let { Text(it, fontSize = 13.sp, color = S.c.muted) }

        data.homeWizard.forEach { d ->
            HorizontalDivider(color = S.c.line, modifier = Modifier.padding(vertical = 4.dp))
            Text(d.name, fontWeight = FontWeight.SemiBold, color = S.c.text)
            Text("${d.typeName} · ${d.host} · API v${d.apiVersion}", fontSize = 12.sp, color = S.c.muted)
            errors[d.id]?.let { Text(it, fontSize = 12.sp, color = S.c.warning) }
            ToggleRow("Live tonen", "Verbruik van dit moment op Overzicht", d.live) { on -> store.saveHomeWizard(d.copy(live = on)) }
            ToggleRow("Meterstanden opslaan", "Standr bewaart de stand en rekent je verbruik uit", d.store) { on ->
                store.saveHomeWizard(d.copy(store = on)); HomeWizardSync.schedule(context)
            }
            if (d.isP1 && d.store) {
                val tibber = data.setup(Utility.STROOM).mode == InputMode.AUTOMATISCH
                ToggleRow("Stroom", if (tibber) "Stroom gaat automatisch via Tibber; standen worden dan niet opgeslagen" else "Meterstand van stroom (levering)", d.storeStroom) { on ->
                    store.saveHomeWizard(d.copy(storeStroom = on))
                }
                ToggleRow("Gas", "Meterstand van de gasmeter", d.storeGas) { on -> store.saveHomeWizard(d.copy(storeGas = on)) }
            }
            TextButton(onClick = { store.removeHomeWizard(d.id); HomeWizardSync.schedule(context) }) { Text("Ontkoppelen") }
        }
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = S.c.text)
            Text(sub, fontSize = 12.sp, color = S.c.muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
