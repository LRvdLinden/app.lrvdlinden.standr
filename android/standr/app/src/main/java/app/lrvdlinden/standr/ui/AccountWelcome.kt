package app.lrvdlinden.standr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.Account
import app.lrvdlinden.standr.data.AccountConfig
import kotlinx.coroutines.launch

/**
 * Accountstap: in de welkomstschermen (stap 1) en één keer voor bestaande gebruikers die nog niet ingelogd zijn.
 * Een account is sterk aanbevolen, maar niet verplicht: "Later" gaat altijd door. Gegevens op het toestel blijven staan.
 *
 * [onboarding]: true in de welkomstschermen. Logt iemand in met een account dat al gegevens heeft, dan haalt Standr die op
 * en slaat de rest van de welkomstschermen over.
 * [onDone]: verder (volgende stap, of terug naar de app).
 */
@Composable
fun AccountWelcomeStep(onboarding: Boolean, onDone: () -> Unit) {
    val session by Account.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var signedUp by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    // Al ingelogd (bijvoorbeeld bij opnieuw doorlopen van de welkomstschermen) of accounts niet beschikbaar: overslaan.
    LaunchedEffect(Unit) {
        if (session != null || !AccountConfig.available) onDone()
    }

    fun afterSignIn() {
        busy = true
        scope.launch {
            Account.sync()
            busy = false
            val d = StandrApp.store.data.value
            val hasData = d.home.postcode.isNotBlank() || d.readings.isNotEmpty()
            if (onboarding && hasData) {
                // Account met gegevens: de rest van de welkomstschermen is niet nodig.
                StandrApp.store.update { it.copy(onboarded = true) }
            } else {
                onDone()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(S.c.background).let { if (onboarding) it else it.statusBarsPadding().navigationBarsPadding() }
            .padding(horizontal = 20.dp),
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!onboarding) Spacer(Modifier.size(12.dp))
            Text("Maak een gratis account", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = S.c.text, lineHeight = 32.sp)
            Text(
                if (onboarding) "Met een account staan je gegevens veilig op de server en zie je ze op al je toestellen en op de website. Aanbevolen."
                else "Nieuw in Standr: met een gratis account staan je meterstanden, tarieven en kosten veilig op de server, " +
                    "op al je toestellen en op standr.lrvdlinden.app. Je gegevens op dit toestel blijven gewoon staan.",
                fontSize = 15.sp, color = S.c.muted,
            )
            Bullet("Je gegevens zijn veilig als je toestel kwijt of kapot is")
            Bullet("Op je telefoon, tablet en de website hetzelfde")
            Bullet("Online meterstanden invullen op standr.lrvdlinden.app")
            Spacer(Modifier.size(4.dp))
            AccountForm(
                showIntro = false,
                startWithSignUp = true,
                onSignedIn = { afterSignIn() },
                onSignedUp = { signedUp = true },
            )
            if (busy) Text("Je gegevens worden opgehaald…", fontSize = 13.sp, color = S.c.muted)
            Spacer(Modifier.size(8.dp))
        }
        if (signedUp) {
            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(containerColor = S.c.accent),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("Doorgaan", fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
            Text(
                "Je kunt verder met instellen. Na het bevestigen log je in via Instellingen › Account; je gegevens gaan dan mee.",
                fontSize = 12.sp, color = S.c.muted, modifier = Modifier.padding(top = 6.dp),
            )
        }
        TextButton(onClick = onDone, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) {
            Text("Later", fontSize = 14.sp, color = S.c.muted)
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Text("•  $text", fontSize = 14.sp, color = S.c.text)
}
