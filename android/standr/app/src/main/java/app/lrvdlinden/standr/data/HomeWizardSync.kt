package app.lrvdlinden.standr.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.net.HomeWizard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit

/**
 * Live gegevens en meterstanden van HomeWizard. De meters bewaren zelf geen historie: Standr slaat de meterstand op
 * (hoogstens één keer per uur per voorziening, en bij een gelijke stand pas na een dag opnieuw) en rekent daar het
 * verbruik uit, net als bij standen die je zelf invult.
 */
object HomeWizardSync {
    private const val WORK = "standr-homewizard"
    const val NOTE = "HomeWizard"
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR

    private val _live = MutableStateFlow<Map<String, HomeWizard.Measurement>>(emptyMap())
    /** Laatste meting per meter (serienummer). */
    val live: StateFlow<Map<String, HomeWizard.Measurement>> = _live
    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Laatste fout per meter, of niets als het lukte. */
    val errors: StateFlow<Map<String, String>> = _errors

    /** Meet één meter en slaat zo nodig de standen op. Geeft de meting terug, of null bij een fout. */
    suspend fun poll(device: HomeWizardDevice, save: Boolean = true): HomeWizard.Measurement? {
        val store = StandrApp.store
        return try {
            val m = HomeWizard.measure(device.host, device.apiVersion, store.homeWizardToken(device.id), store.homeWizardPin(device.id))
            _live.value = _live.value + (device.id to m)
            _errors.value = _errors.value - device.id
            if (save) saveStands(device, m)
            m
        } catch (e: Exception) {
            _errors.value = _errors.value + (device.id to (e.message ?: "Niet bereikbaar. Dit werkt alleen in je eigen wifi."))
            null
        }
    }

    /** Alle meters die live tonen of standen opslaan. */
    suspend fun pollAll(onlyLive: Boolean = false) {
        for (d in StandrApp.store.data.value.homeWizard) {
            if (onlyLive && !d.live) continue
            if (!d.live && !d.store) continue
            poll(d)
        }
    }

    /** Meterstanden opslaan voor de voorzieningen die deze meter bijhoudt. */
    fun saveStands(device: HomeWizardDevice, m: HomeWizard.Measurement, now: Long = System.currentTimeMillis()) {
        val store = StandrApp.store
        val data = store.data.value
        val add = mutableListOf<Reading>()
        for (u in listOf(Utility.STROOM, Utility.GAS, Utility.WATER)) {
            if (!device.stores(u)) continue
            val setup = data.setup(u)
            // Gaat deze voorziening automatisch (Tibber), dan geen standen erbij: anders telt het verbruik dubbel.
            if (!setup.isActive || setup.mode == InputMode.AUTOMATISCH) continue
            val value = when (u) {
                Utility.STROOM -> m.importKwh
                Utility.GAS -> m.gasM3
                Utility.WATER -> m.waterM3
                Utility.WARMTE -> null
            } ?: continue
            if (value <= 0) continue
            val last = data.readings.filter { it.utility == u && it.kind == ReadingKind.STAND && it.note == NOTE }.maxByOrNull { it.date }
            if (last != null) {
                val age = now - last.date
                if (age < HOUR) continue
                if (kotlin.math.abs(last.value - value) < 1e-6 && age < DAY) continue
            }
            add += Reading(utility = u, kind = ReadingKind.STAND, date = now, value = value, note = NOTE)
        }
        if (add.isNotEmpty()) store.update { it.copy(readings = it.readings + add) }
    }

    /** Achtergrondtaak (elke 15 minuten, alleen op wifi) zolang er een meter standen opslaat. */
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        if (StandrApp.store.data.value.homeWizard.none { it.store }) {
            wm.cancelUniqueWork(WORK); return
        }
        val request = PeriodicWorkRequestBuilder<HomeWizardWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class HomeWizardWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        for (d in StandrApp.store.data.value.homeWizard) if (d.store) HomeWizardSync.poll(d)
        return Result.success()
    }
}
