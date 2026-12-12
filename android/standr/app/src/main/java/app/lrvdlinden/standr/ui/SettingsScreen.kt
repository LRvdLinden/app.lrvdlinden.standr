package app.lrvdlinden.standr.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.BuildConfig
import app.lrvdlinden.standr.R
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.ZONE
import app.lrvdlinden.standr.net.Tibber
import app.lrvdlinden.standr.notify.Reminder
import kotlinx.coroutines.launch
import java.time.LocalDate

const val PRIVACY_URL = "https://standr.lrvdlinden.app/privacy/"
const val SUPPORT_URL = "https://standr.lrvdlinden.app/support/"
const val DONATE_URL = "https://lrvdlinden.app/donate"
const val MORE_APPS_URL = "https://lrvdlinden.app"

@Composable
fun SettingsScreen() {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun open(url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    ScreenList("Instellingen") {
        item {
            Card {
                Text("Weergave", fontWeight = FontWeight.SemiBold, color = S.c.text)
                PillRow(Modifier.fillMaxWidth()) {
                    listOf("system" to "Automatisch", "light" to "Licht", "dark" to "Donker").forEach { (k, l) ->
                        Pill(l, data.appearance == k, { StandrApp.store.update { it.copy(appearance = k) } }, Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Card {
                Text("Adres en voorzieningen", fontWeight = FontWeight.SemiBold, color = S.c.text)
                Text(data.home.addressLine.ifBlank { "Geen adres" }, fontSize = 13.sp, color = S.c.muted)
                if (data.home.gridOperator.isNotBlank()) Text("Netbeheerder: ${data.home.gridOperator}", fontSize = 13.sp, color = S.c.muted)
                TextButton(onClick = { StandrApp.store.update { it.copy(onboarded = false) } }) { Text("Welkomstschermen opnieuw doorlopen") }
            }
        }
        item { AccountCard() }
        item { TibberCard() }
        item { HomeWizardCard() }
        data.activeUtilities.forEach { u ->
            item {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UtilityBadge(u, 28); Spacer(Modifier.width(10.dp))
                        Text(u.title, fontWeight = FontWeight.SemiBold, color = S.c.text)
                    }
                    BillingEditor(u)
                }
            }
        }
        item {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Herinnering op de 1e van de maand", color = S.c.text)
                        Text("Meterstanden invullen of maandoverzicht", fontSize = 12.sp, color = S.c.muted)
                    }
                    Switch(checked = data.reminderEnabled, onCheckedChange = { on ->
                        StandrApp.store.update { it.copy(reminderEnabled = on) }; Reminder.schedule(context)
                    })
                }
                if (data.reminderEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tijdstip", modifier = Modifier.weight(1f), color = S.c.text)
                        PillRow {
                            listOf(8, 9, 12, 19).forEach { h ->
                                Pill("%02d:00".format(h), data.reminderHour == h, {
                                    StandrApp.store.update { it.copy(reminderHour = h) }; Reminder.schedule(context)
                                })
                            }
                        }
                    }
                }
            }
        }
        item {
            var updates by remember { mutableStateOf(app.lrvdlinden.standr.notify.UpdateCheck.enabled(context)) }
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Melding bij een nieuwe versie", color = S.c.text)
                        Text("Standr kijkt elke paar uur of er een nieuwe versie is, met een willekeurig apparaatnummer. Tik op de melding om de nieuwe APK te downloaden.",
                            fontSize = 12.sp, color = S.c.muted)
                    }
                    Switch(checked = updates, onCheckedChange = { on ->
                        updates = on; app.lrvdlinden.standr.notify.UpdateCheck.setEnabled(context, on)
                    })
                }
            }
        }
        item {
            Card {
                LinkRow("Privacyverklaring") { open(PRIVACY_URL) }
                LinkRow("Support en contact") { open(SUPPORT_URL) }
                LinkRow("Wat is nieuw") { open("$SUPPORT_URL#wat-is-nieuw") }
                LinkRow("Steun met een donatie") { open(DONATE_URL) }
            }
        }
        item { Text("Ontdekken", fontSize = 13.sp, color = S.c.muted, modifier = Modifier.padding(top = 4.dp)) }
        item { MoreAppsCard { open(MORE_APPS_URL) } }
        item { AppInfoFooter() }
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier = Modifier.weight(1f), color = S.c.text)
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = S.c.muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun TibberCard() {
    val store = StandrApp.store
    var token by remember { mutableStateOf(store.tibberToken ?: "") }
    var status by remember { mutableStateOf(if (store.tibberToken != null) "Gekoppeld" else null) }
    val scope = rememberCoroutineScope()
    Card {
        Text("Tibber-koppeling", fontWeight = FontWeight.SemiBold, color = S.c.text)
        Text("Maak een persoonlijke token op developer.tibber.com. De token blijft versleuteld op dit toestel. Standr haalt al je verbruik en de echte kosten per dag op sinds het begin van je Tibber-contract.", fontSize = 12.sp, color = S.c.muted)
        OutlinedTextField(
            token, { token = it }, label = { Text("Persoonlijke token") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch {
                    status = "Bezig met ophalen van je verbruik en kosten…"
                    status = try {
                        val r = StandrApp.live.syncTibber(token.trim())
                        store.tibberToken = token.trim()
                        Tibber.summary(r)
                    } catch (e: Exception) { e.message ?: "Koppelen lukte niet" }
                }
            }, enabled = token.isNotBlank()) { Text("Koppelen") }
            if (store.tibberToken != null) {
                TextButton(onClick = { store.tibberToken = null; token = ""; status = "Ontkoppeld" }) { Text("Ontkoppelen") }
            }
        }
        if (store.tibberToken != null) {
            TextButton(onClick = {
                scope.launch {
                    status = "Bezig met ophalen van al je verbruik en kosten…"
                    status = try {
                        Tibber.summary(StandrApp.live.syncTibber(token.trim().ifBlank { store.tibberToken ?: "" }, fullHistory = true))
                    } catch (e: Exception) { e.message ?: "Ophalen lukte niet" }
                }
            }) { Text("Alle historie en kosten opnieuw ophalen") }
        }
        status?.let { Text(it, fontSize = 13.sp, color = S.c.muted) }
    }
}

/** "Meer apps van de ontwikkelaar", in de huisstijl van lrvdlinden.app (zelfde als MoreAppsCard op iOS). */
@Composable
fun MoreAppsCard(onClick: () -> Unit) {
    val accent = if (S.c.dark) Color(0xFF8A9DFF) else Color(0xFF2747E8)
    val onAccent = if (S.c.dark) Color(0xFF0D1018) else Color.White
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(S.c.card).border(1.dp, S.c.line, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LRLogo(60)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Meer apps van de ontwikkelaar", fontWeight = FontWeight.SemiBold, color = accent, fontSize = 16.sp)
            Text("Apps voor iPhone, iPad, Apple TV en Homey", fontSize = 14.sp, color = S.c.muted)
        }
        Spacer(Modifier.width(8.dp))
        Text("Bekijk", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = onAccent,
            modifier = Modifier.clip(CircleShape).background(accent).padding(horizontal = 14.dp, vertical = 6.dp))
    }
}

/** Het LR-logo van lrvdlinden.app (ontwerpraster 512 × 512). */
@Composable
fun LRLogo(sizeDp: Int) {
    Canvas(Modifier.size(sizeDp.dp)) {
        val s = size.width / 512f
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        drawRoundRect(Night, size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(116 * s))
        val stroke = Stroke(width = 46 * s, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(132 * s, 146 * s); lineTo(132 * s, 370 * s); lineTo(232 * s, 370 * s)
            moveTo(292 * s, 370 * s); lineTo(292 * s, 146 * s); lineTo(340 * s, 146 * s)
            arcTo(androidx.compose.ui.geometry.Rect(p(278f, 146f), Size(124 * s, 124 * s)), -90f, 180f, false)
            lineTo(292 * s, 270 * s)
            moveTo(338 * s, 270 * s); lineTo(390 * s, 370 * s)
        }
        drawPath(path, Color.White, style = stroke)
        drawCircle(Roller, 34 * s, p(404f, 126f))
        drawCircle(Night, 34 * s, p(404f, 126f), style = Stroke(14 * s))
    }
}

/** Icoon, versie en copyright onderaan de instellingen. */
@Composable
fun AppInfoFooter() {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Night), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(96.dp))
        }
        Text("Versie: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 14.sp, color = S.c.muted, textAlign = TextAlign.Center)
        Text("© ${LocalDate.now(ZONE).year} Standr", fontSize = 14.sp, color = S.c.muted, textAlign = TextAlign.Center)
    }
}
