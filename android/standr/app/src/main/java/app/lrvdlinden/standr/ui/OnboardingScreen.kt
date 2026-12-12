package app.lrvdlinden.standr.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.R
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.InputMode
import app.lrvdlinden.standr.data.Region
import app.lrvdlinden.standr.data.Tariffs
import app.lrvdlinden.standr.data.Utility
import app.lrvdlinden.standr.net.Pdok
import app.lrvdlinden.standr.net.Tibber
import app.lrvdlinden.standr.notify.Reminder
import kotlinx.coroutines.launch

/** Welkomstschermen: bij de eerste keer stel je alles in. */
@Composable
fun OnboardingScreen() {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val last = 6
    Column(Modifier.fillMaxSize().background(if (step == 0) Night else S.c.background).statusBarsPadding().navigationBarsPadding()) {
        if (step > 0) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { step-- }) { Text("Terug") }
                Spacer(Modifier.weight(1f))
                Text("Stap $step van $last", fontSize = 13.sp, color = S.c.muted)
            }
        }
        AnimatedContent(step, modifier = Modifier.weight(1f), label = "welkom") { s ->
            when (s) {
                0 -> WelcomeStep { step = 1 }
                1 -> AccountWelcomeStep(onboarding = true) { step = 2 }
                2 -> AddressStep { step = 3 }
                3 -> UtilitiesStep { step = 4 }
                4 -> ModesStep { step = 5 }
                5 -> BillingStep { step = 6 }
                else -> NotifyStep()
            }
        }
    }
}

@Composable
private fun StepColumn(title: String, text: String, button: String, enabled: Boolean = true, onNext: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = S.c.text, lineHeight = 32.sp)
            Text(text, fontSize = 15.sp, color = S.c.muted)
            content()
            Spacer(Modifier.size(8.dp))
        }
        Button(
            onClick = onNext, enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = S.c.accent),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(bottom = 8.dp),
        ) { Text(button, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
    }
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(128.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xFF1B2133)), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(190.dp))
        }
        Spacer(Modifier.size(28.dp))
        Text("Standr", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.size(8.dp))
        Text("Stroom, gas, water en stadsverwarming: zie per maand en per jaar wat je verbruikt en wat het kost.",
            fontSize = 17.sp, color = Color(0xFFB9C1D6), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.size(40.dp))
        Button(onClick = onNext, colors = ButtonDefaults.buttonColors(containerColor = Roller), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text("Aan de slag", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Spacer(Modifier.size(12.dp))
        Text("Gratis · Met een account overal je gegevens", fontSize = 12.sp, color = Color(0xFF8D96AD))
    }
}

@Composable
private fun AddressStep(onNext: () -> Unit) {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    var pc by rememberSaveable { mutableStateOf(data.home.postcode) }
    var nr by rememberSaveable { mutableStateOf(data.home.houseNumber) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val home = data.home
    StepColumn(
        "Waar woon je?", "Met je postcode zoeken we je adres op. Daarna stellen we je netbeheerder, waterbedrijf en warmtenet voor.",
        if (home.city.isNotBlank()) "Volgende" else "Overslaan", onNext = onNext,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(pc, { pc = it.uppercase() }, label = { Text("Postcode") }, singleLine = true, modifier = Modifier.weight(1.6f))
            OutlinedTextField(nr, { nr = it }, label = { Text("Huisnr.") }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Button(
            onClick = {
                scope.launch {
                    busy = true; status = "Zoeken…"
                    status = try {
                        val a = Pdok.lookup(pc, nr)
                        if (a == null) "Geen adres gevonden. Controleer postcode en huisnummer."
                        else {
                            StandrApp.store.update { d ->
                                d.copy(home = d.home.copy(
                                    postcode = a.postcode, houseNumber = a.houseNumber, street = a.street, city = a.city, province = a.province,
                                    gridOperator = Region.gridOperator(a.province), waterCompany = Region.waterCompany(a.province, a.city),
                                ))
                            }
                            null
                        }
                    } catch (e: Exception) { "Adres opzoeken lukte niet. Controleer je internetverbinding." }
                    busy = false
                }
            },
            enabled = !busy && pc.replace(" ", "").length == 6 && nr.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = S.c.text),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("Zoek mijn adres") }
        status?.let { Text(it, color = S.c.muted, fontSize = 13.sp) }
        if (home.city.isNotBlank()) {
            Card {
                Text(home.addressLine, fontWeight = FontWeight.SemiBold, color = S.c.text)
                KeyValue("Netbeheerder", home.gridOperator)
                KeyValue("Waterbedrijf", home.waterCompany)
                Text("Klopt iets niet? Je kiest het straks zelf.", fontSize = 12.sp, color = S.c.muted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UtilitiesStep(onNext: () -> Unit) {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    var editor by remember { mutableStateOf<app.lrvdlinden.standr.data.Supplier?>(null) }
    StepColumn(
        "Wat heb je thuis?", "Vink aan wat je hebt en kies je leverancier. Staat die er niet bij? Maak er zelf een aan met alle kosten.",
        "Volgende", enabled = data.activeUtilities.isNotEmpty() && data.activeUtilities.all { data.supplier(it) != null }, onNext = onNext,
    ) {
        Utility.entries.forEach { u ->
            val setup = data.setup(u)
            Card {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable {
                    StandrApp.store.setSetup(u) { it.copy(isActive = !it.isActive) }
                    // waterbedrijf en (eventueel) warmteleverancier op basis van het adres alvast kiezen
                    if (!setup.isActive && data.supplier(u) == null) {
                        val suggestion = when (u) {
                            Utility.WATER -> Tariffs.template(data.home.waterCompany, u)
                            Utility.WARMTE -> Tariffs.templates(u).first()
                            else -> null
                        }
                        suggestion?.let { StandrApp.store.chooseSupplier(u, it) }
                    }
                }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (setup.isActive) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, contentDescription = null,
                        tint = if (setup.isActive) u.color else S.c.muted)
                    Spacer(Modifier.width(10.dp))
                    UtilityBadge(u, 32)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.title, fontWeight = FontWeight.SemiBold, color = S.c.text)
                        Text(data.supplier(u)?.name?.let { "Leverancier: $it" } ?: "Kies je leverancier", fontSize = 12.sp, color = S.c.muted)
                    }
                    Text(u.unit, fontSize = 12.sp, color = u.color, fontWeight = FontWeight.SemiBold)
                }
                if (setup.isActive) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tariffs.templates(u).forEach { t ->
                            Chip(t.name, data.supplier(u)?.name == t.name) { StandrApp.store.chooseSupplier(u, t) }
                        }
                        Chip("+ Eigen leverancier", data.supplier(u)?.isCustom == true) {
                            editor = app.lrvdlinden.standr.data.Supplier(name = "", utility = u, isCustom = true)
                        }
                    }
                }
            }
        }
    }
    editor?.let { SupplierEditor(it) { editor = null } }
}

@Composable
private fun ModesStep(onNext: () -> Unit) {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    var token by remember { mutableStateOf(StandrApp.store.tibberToken ?: "") }
    var status by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val needsToken = data.activeUtilities.any { data.setup(it).mode == InputMode.AUTOMATISCH } && StandrApp.store.tibberToken == null
    StepColumn(
        "Hoe vul je in?", "Kies per voorziening. Bij meterstand rekent Standr het verbruik zelf uit. Automatisch werkt met een Tibber-token.",
        "Volgende", enabled = !needsToken, onNext = onNext,
    ) {
        data.activeUtilities.forEach { u ->
            val setup = data.setup(u)
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UtilityBadge(u, 28); Spacer(Modifier.width(10.dp))
                    Text(u.title, fontWeight = FontWeight.SemiBold, color = S.c.text)
                }
                PillRow(Modifier.fillMaxWidth()) {
                    InputMode.entries.filter { it != InputMode.AUTOMATISCH || u.supportsAutomatic }.forEach { m ->
                        Pill(m.label, setup.mode == m, { StandrApp.store.setSetup(u) { it.copy(mode = m) } }, Modifier.weight(1f))
                    }
                }
                Text(setup.mode.explanation, fontSize = 12.sp, color = S.c.muted)
            }
        }
        if (data.activeUtilities.any { data.setup(it).mode == InputMode.AUTOMATISCH }) {
            Card {
                Text("Tibber koppelen", fontWeight = FontWeight.SemiBold, color = S.c.text)
                Text("Maak een persoonlijke token op developer.tibber.com en plak hem hier. Hij blijft versleuteld op dit toestel.",
                    fontSize = 12.sp, color = S.c.muted)
                OutlinedTextField(token, { token = it }, label = { Text("Persoonlijke token") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    scope.launch {
                        status = "Controleren…"
                        status = try {
                            val r = Tibber.fetch(token.trim()); StandrApp.store.tibberToken = token.trim()
                            "Gekoppeld met ${r.homeName}"
                        } catch (e: Exception) { e.message ?: "Koppelen lukte niet" }
                    }
                }, enabled = token.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = S.c.text)) { Text("Koppelen") }
                status?.let { Text(it, fontSize = 13.sp, color = S.c.muted) }
            }
        }
    }
}

@Composable
private fun BillingStep(onNext: () -> Unit) {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    StepColumn(
        "Voorschot en jaarafrekening", "Vul je voorschot per maand in (de afrekenmaand is optioneel). Dan zie je per maand je verbruik tegenover je voorschot en " +
            "of je tot nu toe moet bijbetalen of geld terugkrijgt. Dit is altijd een indicatie. Je kunt dit ook later doen in Instellingen.",
        "Volgende", onNext = onNext,
    ) {
        data.activeUtilities.forEach { u ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UtilityBadge(u, 28); Spacer(Modifier.width(10.dp))
                    Text(u.title, fontWeight = FontWeight.SemiBold, color = S.c.text)
                }
                BillingEditor(u)
            }
        }
        TextButton(onClick = onNext) { Text("Later invullen") }
    }
}

@Composable
private fun NotifyStep() {
    val context = LocalContext.current
    fun finish() {
        StandrApp.store.update { it.copy(onboarded = true) }
        Reminder.schedule(context)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }
    StepColumn(
        "Herinnering op de 1e", "Elke 1e van de maand om 09:00 vragen we je de standen van de vorige maand in te vullen. " +
            "Gaat alles automatisch, dan krijg je je maandoverzicht. Tijdstip en aan/uit kies je later in Instellingen.",
        "Meldingen aanzetten", onNext = {
            if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else finish()
        },
    ) {
        TextButton(onClick = {
            StandrApp.store.update { it.copy(reminderEnabled = false) }
            finish()
        }) { Text("Liever niet") }
    }
}
