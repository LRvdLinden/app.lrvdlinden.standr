package app.lrvdlinden.standr

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import app.lrvdlinden.standr.data.Account
import app.lrvdlinden.standr.data.AccountConfig
import app.lrvdlinden.standr.ui.AccountWelcomeStep
import app.lrvdlinden.standr.ui.FirstSyncDialog
import app.lrvdlinden.standr.ui.MainScreen
import app.lrvdlinden.standr.ui.OnboardingScreen
import app.lrvdlinden.standr.ui.StandrTheme
import app.lrvdlinden.standr.ui.Tab

class MainActivity : ComponentActivity() {
    /** Scherm uit een link of melding (standr://invullen, standr://overzicht). */
    private var deepLink by mutableStateOf<Tab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handle(intent)
        setContent {
            val data by StandrApp.store.data.collectAsStateWithLifecycle()
            val session by Account.session.collectAsStateWithLifecycle()
            val needsChoice by Account.needsChoice.collectAsStateWithLifecycle()
            // Bestaande gebruikers (welkom al gedaan, niet ingelogd) zien de accountvraag één keer.
            var showAccountPrompt by remember {
                mutableStateOf(data.onboarded && session == null && AccountConfig.available && !Account.promptShown)
            }
            StandrTheme(data.appearance) {
                when {
                    !data.onboarded -> OnboardingScreen()
                    showAccountPrompt -> {
                        androidx.compose.runtime.LaunchedEffect(Unit) { Account.markPromptShown() }
                        AccountWelcomeStep(onboarding = false) { showAccountPrompt = false }
                    }
                    else -> MainScreen(deepLink = deepLink, onDeepLinkHandled = { deepLink = null })
                }
                // Eerste keer inloggen terwijl account én toestel gegevens hebben: keuze samenvoegen / account / toestel.
                if (needsChoice && session != null) FirstSyncDialog()
            }
        }
    }

    private var foregroundSync: kotlinx.coroutines.Job? = null

    override fun onResume() {
        super.onResume()
        // Account: bij openen synchroniseren en daarna elke 15 minuten zolang de app op de voorgrond is.
        // Tarieven van de server: hoogstens één keer per 24 uur.
        app.lrvdlinden.standr.data.RemoteCatalog.refreshInBackground()
        foregroundSync?.cancel()
        foregroundSync = lifecycleScope.launch {
            while (true) {
                app.lrvdlinden.standr.data.Account.sync()
                kotlinx.coroutines.delay(15 * 60 * 1000L)
            }
        }
    }

    override fun onPause() {
        foregroundSync?.cancel()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "standr") return
        deepLink = when (uri.host) {
            "invullen" -> Tab.INVULLEN
            "insights" -> Tab.INSIGHTS
            "tarieven" -> Tab.TARIEVEN
            "auth-callback", "account" -> Tab.INSTELLINGEN
            else -> Tab.OVERZICHT
        }
    }
}
