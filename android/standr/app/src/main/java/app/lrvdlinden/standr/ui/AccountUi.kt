package app.lrvdlinden.standr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.data.Account
import app.lrvdlinden.standr.data.AccountConfig
import app.lrvdlinden.standr.data.AccountException
import app.lrvdlinden.standr.data.FirstSyncChoice
import app.lrvdlinden.standr.data.ZONE
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class AccountMode { INLOGGEN, AANMELDEN, VERGETEN }

/** Instellingen › Account: optioneel account om je gegevens te synchroniseren met andere toestellen en de website. */
@Composable
fun AccountCard() {
    val session by Account.session.collectAsStateWithLifecycle()
    val lastSync by Account.lastSync.collectAsStateWithLifecycle()
    val syncStatus by Account.status.collectAsStateWithLifecycle()
    val syncing by Account.syncing.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Card {
        Text("Account", fontWeight = FontWeight.SemiBold, color = S.c.text)
        if (!AccountConfig.available) {
            Text("Accounts zijn nog niet beschikbaar.", fontSize = 13.sp, color = S.c.muted)
            return@Card
        }
        val s = session
        if (s != null) {
            Text("Ingelogd als ${s.email}", color = S.c.text)
            Text(when {
                syncing -> "Bezig met synchroniseren…"
                lastSync != null -> "Laatst gesynchroniseerd: ${format(lastSync!!)}"
                else -> "Nog niet gesynchroniseerd"
            }, fontSize = 13.sp, color = S.c.muted)
            syncStatus?.let { Text(it, fontSize = 13.sp, color = S.c.warning) }
            Text("Je meterstanden, voorzieningen, tarieven en eenmalige kosten staan in je account. Zo zie je ze ook op je andere toestellen en op standr.lrvdlinden.app/account.",
                fontSize = 12.sp, color = S.c.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { Account.syncNow() }, enabled = !syncing) { Text("Nu synchroniseren") }
                TextButton(onClick = { scope.launch { Account.signOut() } }) { Text("Uitloggen") }
            }
            var confirmDelete by remember { mutableStateOf(false) }
            var deleteError by remember { mutableStateOf<String?>(null) }
            TextButton(onClick = { confirmDelete = true }) { Text("Account verwijderen", color = S.c.warning) }
            deleteError?.let { Text(it, fontSize = 13.sp, color = S.c.warning) }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("Account verwijderen?") },
                    text = { Text("Je account en alles wat erin staat worden van de server gewist. Dit kan niet ongedaan worden gemaakt. De gegevens op dit toestel blijven staan.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmDelete = false
                            scope.launch { deleteError = try { Account.deleteAccount(); null } catch (e: Exception) { e.message } }
                        }) { Text("Verwijderen", color = S.c.warning) }
                    },
                    dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuleren") } },
                )
            }
            // De keuzedialoog bij de eerste keer inloggen staat centraal in MainActivity.
            return@Card
        }
        SignedOutForm()
    }
}

/** Keuze bij de eerste keer inloggen als account én toestel gegevens hebben. Getoond vanuit MainActivity. */
@Composable
fun FirstSyncDialog() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun choose(c: FirstSyncChoice) {
        busy = true
        scope.launch {
            error = try { Account.resolveFirstSync(c); null } catch (e: Exception) { e.message }
            busy = false
        }
    }
    AlertDialog(
        onDismissRequest = { },
        title = { Text("Gegevens samenvoegen?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Je account en dit toestel hebben allebei gegevens. Wat wil je doen?")
                Text("Samenvoegen: alles van beide bewaren (dubbele metingen worden samengevoegd).", fontSize = 13.sp)
                Text("Account gebruiken: de meterstanden, eenmalige kosten en eigen leveranciers op dit toestel vervangen door die van je account.", fontSize = 13.sp)
                Text("Dit toestel gebruiken: je account vervangen door wat op dit toestel staat.", fontSize = 13.sp)
                error?.let { Text(it, color = S.c.warning, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Button(onClick = { choose(FirstSyncChoice.MERGE) }, enabled = !busy) { Text("Samenvoegen") }
                TextButton(onClick = { choose(FirstSyncChoice.ACCOUNT) }, enabled = !busy) { Text("Account gebruiken") }
                TextButton(onClick = { choose(FirstSyncChoice.DEVICE) }, enabled = !busy) { Text("Dit toestel gebruiken") }
            }
        },
    )
}

@Composable
private fun SignedOutForm() = AccountForm()

/**
 * Inloggen / account maken / wachtwoord vergeten. Ook gebruikt in het welkomstscherm.
 * [startWithSignUp]: begin bij "Account maken". [onSignedIn]: na een geslaagde login. [onSignedUp]: na aanmelden.
 */
@Composable
fun AccountForm(
    showIntro: Boolean = true,
    startWithSignUp: Boolean = false,
    onSignedIn: () -> Unit = {},
    onSignedUp: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(if (startWithSignUp) AccountMode.AANMELDEN else AccountMode.INLOGGEN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var firstName by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") } // honeypot: onzichtbaar voor mensen
    var shownAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var needsConfirm by remember { mutableStateOf(false) }
    var lastResend by remember { mutableLongStateOf(0L) }
    var keepMessage by remember { mutableStateOf(false) }
    LaunchedEffect(mode) {
        shownAt = System.currentTimeMillis()
        if (keepMessage) { keepMessage = false } else { message = null; needsConfirm = false }
    }

    if (showIntro) {
        Text("Optioneel: met een gratis account staan je gegevens ook op je andere toestellen en kun je ze online invullen op standr.lrvdlinden.app.",
            fontSize = 12.sp, color = S.c.muted)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { mode = AccountMode.INLOGGEN }) { Text("Inloggen", fontWeight = if (mode == AccountMode.INLOGGEN) FontWeight.Bold else FontWeight.Normal) }
        TextButton(onClick = { mode = AccountMode.AANMELDEN }) { Text("Account maken", fontWeight = if (mode == AccountMode.AANMELDEN) FontWeight.Bold else FontWeight.Normal) }
    }
    if (mode == AccountMode.AANMELDEN) {
        OutlinedTextField(firstName, { firstName = it }, label = { Text("Voornaam (optioneel)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    OutlinedTextField(email, { email = it }, label = { Text("E-mailadres") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
    if (mode != AccountMode.VERGETEN) {
        OutlinedTextField(password, { password = it }, label = { Text(if (mode == AccountMode.AANMELDEN) "Wachtwoord (minstens 8 tekens)" else "Wachtwoord") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
    }
    if (mode == AccountMode.AANMELDEN) {
        // Honeypot "website": 0×0, niet focusbaar en onzichtbaar voor schermlezers. Mensen laten het leeg.
        Box(Modifier.size(0.dp).clearAndSetSemantics { }) {
            BasicTextField(website, { website = it }, modifier = Modifier.size(0.dp), enabled = false)
        }
    }
    message?.let { Text(it, fontSize = 13.sp, color = if (needsConfirm) S.c.warning else S.c.muted) }

    val valid = email.contains("@") && (mode == AccountMode.VERGETEN || password.isNotBlank())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = valid && !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    when (mode) {
                        AccountMode.INLOGGEN -> { Account.signIn(email, password); password = ""; onSignedIn() }
                        AccountMode.AANMELDEN -> {
                            Account.signUp(email, password, firstName, website, System.currentTimeMillis() - shownAt)
                            password = ""
                            keepMessage = true
                            mode = AccountMode.INLOGGEN
                            message = "Bevestig je e-mail: tik op de link in de mail die we je stuurden. Daarna kun je inloggen."
                            needsConfirm = true
                            onSignedUp()
                        }
                        AccountMode.VERGETEN -> {
                            Account.recoverPassword(email)
                            message = "Als er een account is, staat er nu een mail in je inbox. Kies daar een nieuw wachtwoord."
                        }
                    }
                } catch (e: AccountException) {
                    needsConfirm = e.code == "email_not_confirmed"
                    message = e.message
                } catch (e: Exception) {
                    message = "Er ging iets mis. Probeer het opnieuw."
                }
                busy = false
            }
        }) { Text(when (mode) { AccountMode.INLOGGEN -> "Inloggen"; AccountMode.AANMELDEN -> "Account maken"; AccountMode.VERGETEN -> "Mail sturen" }) }
        if (mode == AccountMode.INLOGGEN) TextButton(onClick = { mode = AccountMode.VERGETEN }) { Text("Wachtwoord vergeten?") }
        if (mode == AccountMode.VERGETEN) TextButton(onClick = { mode = AccountMode.INLOGGEN }) { Text("Terug") }
    }
    if (needsConfirm) {
        val canResend = System.currentTimeMillis() - lastResend > 60_000
        TextButton(enabled = canResend && !busy, onClick = {
            lastResend = System.currentTimeMillis()
            scope.launch {
                message = try { Account.resendConfirmation(email); "De bevestigingsmail is opnieuw verstuurd." } catch (e: Exception) { e.message }
            }
        }) { Text("Bevestigingsmail opnieuw sturen") }
    }
    Text("Met een account bewaart Standr je e-mailadres en de gegevens die je synchroniseert op de Standr-server. Je kunt je account altijd verwijderen. Zie de privacyverklaring.",
        fontSize = 11.sp, color = S.c.muted)
}

private fun format(ms: Long): String =
    DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("nl")).format(Instant.ofEpochMilli(ms).atZone(ZONE))
