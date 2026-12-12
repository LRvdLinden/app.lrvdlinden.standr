package app.lrvdlinden.standr

import android.app.Application
import app.lrvdlinden.standr.data.InputMode
import app.lrvdlinden.standr.data.Reading
import app.lrvdlinden.standr.data.ReadingKind
import app.lrvdlinden.standr.data.Store
import app.lrvdlinden.standr.data.Utility
import app.lrvdlinden.standr.net.EnergyZero
import app.lrvdlinden.standr.net.PricePoint
import app.lrvdlinden.standr.net.Tibber
import app.lrvdlinden.standr.notify.Reminder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class StandrApp : Application() {
    override fun onCreate() {
        super.onCreate()
        app.lrvdlinden.standr.data.Account.init(this)
        // Tarievencatalogus: eerst de cache (zonder netwerk), zodat de Store er meteen mee rekent.
        app.lrvdlinden.standr.data.RemoteCatalog.init(this)
        store = Store(this)
        store.applyTemplateUpdates()
        app.lrvdlinden.standr.data.RemoteCatalog.refreshInBackground()
        Reminder.createChannel(this)
        Reminder.schedule(this)
        app.lrvdlinden.standr.data.HomeWizardSync.schedule(this)
        app.lrvdlinden.standr.notify.UpdateCheck.createChannel(this)
        app.lrvdlinden.standr.notify.UpdateCheck.schedule(this)
        app.lrvdlinden.standr.data.Account.syncNow()
    }

    companion object {
        lateinit var store: Store
            private set
        val live = LiveData()
    }
}

/** Live gegevens die niet bewaard hoeven te worden: prijzen van vandaag en het uurverbruik van Tibber. */
class LiveData {
    private val _prices = MutableStateFlow<List<PricePoint>>(emptyList())
    val prices: StateFlow<List<PricePoint>> = _prices
    private val _gasPrice = MutableStateFlow<Double?>(null)
    val gasPrice: StateFlow<Double?> = _gasPrice
    private val _hourly = MutableStateFlow<List<Tibber.Usage>>(emptyList())
    val hourly: StateFlow<List<Tibber.Usage>> = _hourly
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    /** Marktprijs van het huidige uur (incl. btw, zonder opslag en energiebelasting). */
    fun currentMarket(): Double? {
        val now = java.time.Instant.now()
        return _prices.value.lastOrNull { !it.start.isAfter(now) }?.price
    }

    fun averageMarket(): Double? = _prices.value.takeIf { it.isNotEmpty() }?.map { it.price }?.average()

    /**
     * Haalt Tibber op en zet het dagverbruik met de echte kosten in de gegevens. De eerste keer (of met
     * [fullHistory]) ook alle oudere dagen. Gooit een fout als Tibber niet lukt.
     */
    suspend fun syncTibber(token: String, fullHistory: Boolean? = null): Tibber.Result {
        val store = StandrApp.store
        val want = fullHistory ?: !store.tibberHistoryComplete
        val r = Tibber.fetch(token, want)
        if (want) store.tibberHistoryComplete = true
        if (r.prices.isNotEmpty()) _prices.value = r.prices
        _hourly.value = r.hourly
        if (store.data.value.setup(Utility.STROOM).mode == InputMode.AUTOMATISCH) {
            val items = r.daily.map {
                Reading(utility = Utility.STROOM, kind = ReadingKind.AUTOMATISCH, date = it.to.toEpochMilli(),
                    periodStart = it.from.toEpochMilli(), value = it.kwh, note = "Tibber", cost = it.cost)
            }.toMutableList()
            // Vandaag tot nu toe uit het uurverbruik (Tibber levert de dag pas morgen).
            val todayStart = java.time.LocalDate.now(app.lrvdlinden.standr.data.ZONE).atStartOfDay(app.lrvdlinden.standr.data.ZONE).toInstant()
            val today = r.hourly.filter { !it.from.isBefore(todayStart) }
            if (today.isNotEmpty() && r.daily.none { !it.from.isBefore(todayStart) }) {
                val cost = if (today.all { it.cost != null }) today.sumOf { it.cost ?: 0.0 } else null
                items += Reading(utility = Utility.STROOM, kind = ReadingKind.AUTOMATISCH, date = today.maxOf { it.to }.toEpochMilli(),
                    periodStart = todayStart.toEpochMilli(), value = today.sumOf { it.kwh }, note = "Tibber", cost = cost)
            }
            store.replaceAutomatic(Utility.STROOM, items)
        }
        _status.value = "Bijgewerkt via Tibber (${r.homeName})"
        return r
    }

    suspend fun refresh() {
        val store = StandrApp.store
        val token = store.tibberToken
        val data = store.data.value
        if (token != null) {
            try {
                syncTibber(token)
            } catch (e: Exception) {
                _status.value = e.message ?: "Tibber is niet bereikbaar"
            }
        }
        if (_prices.value.isEmpty()) _prices.value = EnergyZero.electricity()
        if (data.setup(Utility.GAS).isActive) _gasPrice.value = EnergyZero.gas()
    }
}
