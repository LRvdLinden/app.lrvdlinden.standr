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
        store = Store(this)
        Reminder.createChannel(this)
        Reminder.schedule(this)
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

    suspend fun refresh() {
        val store = StandrApp.store
        val token = store.tibberToken
        val data = store.data.value
        val tibberActive = token != null && data.activeUtilities.any { data.setup(it).mode == InputMode.AUTOMATISCH }
        if (token != null) {
            try {
                val r = Tibber.fetch(token)
                if (r.prices.isNotEmpty()) _prices.value = r.prices
                _hourly.value = r.hourly
                if (tibberActive && data.setup(Utility.STROOM).mode == InputMode.AUTOMATISCH) {
                    store.replaceAutomatic(Utility.STROOM, r.daily.map {
                        Reading(utility = Utility.STROOM, kind = ReadingKind.AUTOMATISCH, date = it.to.toEpochMilli(),
                            periodStart = it.from.toEpochMilli(), value = it.kwh)
                    })
                }
                _status.value = "Bijgewerkt via Tibber (${r.homeName})"
            } catch (e: Exception) {
                _status.value = e.message ?: "Tibber is niet bereikbaar"
            }
        }
        if (_prices.value.isEmpty()) _prices.value = EnergyZero.electricity()
        if (data.setup(Utility.GAS).isActive) _gasPrice.value = EnergyZero.gas()
    }
}
