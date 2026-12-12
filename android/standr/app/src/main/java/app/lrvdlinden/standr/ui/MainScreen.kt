package app.lrvdlinden.standr.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Euro
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.AppData
import app.lrvdlinden.standr.data.Format
import app.lrvdlinden.standr.data.InputMode
import app.lrvdlinden.standr.data.NL
import app.lrvdlinden.standr.data.Utility
import app.lrvdlinden.standr.data.ZONE
import app.lrvdlinden.standr.data.monthlyBills
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class Tab(val label: String) { OVERZICHT("Overzicht"), INSIGHTS("Insights"), INVULLEN("Invullen"), TARIEVEN("Tarieven"), INSTELLINGEN("Instellingen") }

@Composable
fun MainScreen(deepLink: Tab?, onDeepLinkHandled: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.OVERZICHT) }
    var detail by rememberSaveable { mutableStateOf<Utility?>(null) }
    var entryFor by rememberSaveable { mutableStateOf<Utility?>(null) }
    LaunchedEffect(deepLink) {
        if (deepLink != null) { tab = deepLink; detail = null; onDeepLinkHandled() }
    }
    LaunchedEffect(Unit) { StandrApp.live.refresh() }
    BackHandler(enabled = detail != null || tab != Tab.OVERZICHT) {
        if (detail != null) detail = null else tab = Tab.OVERZICHT
    }
    Scaffold(
        containerColor = S.c.background,
        bottomBar = {
            NavigationBar(containerColor = S.c.card) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t; detail = null },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.OVERZICHT -> Icons.Filled.Home
                                    Tab.INSIGHTS -> Icons.Filled.ShowChart
                                    Tab.INVULLEN -> Icons.Filled.EditNote
                                    Tab.TARIEVEN -> Icons.Filled.Euro
                                    Tab.INSTELLINGEN -> Icons.Filled.Settings
                                }, contentDescription = null,
                            )
                        },
                        label = { Text(t.label, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = S.c.accent, selectedTextColor = S.c.text,
                            indicatorColor = S.c.accent.copy(alpha = 0.14f),
                            unselectedIconColor = S.c.muted, unselectedTextColor = S.c.muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                detail != null -> DetailScreen(detail!!, onBack = { detail = null }, onEnter = { entryFor = detail; detail = null; tab = Tab.INVULLEN })
                tab == Tab.OVERZICHT -> OverviewScreen(onOpen = { detail = it }, onEnter = { tab = Tab.INVULLEN })
                tab == Tab.INSIGHTS -> InsightsScreen()
                tab == Tab.INVULLEN -> EntryScreen(preset = entryFor, onPresetUsed = { entryFor = null })
                tab == Tab.TARIEVEN -> TariffsScreen()
                tab == Tab.INSTELLINGEN -> SettingsScreen()
            }
        }
    }
}

/** Lijst met de standaard marges van een scherm. */
@Composable
fun ScreenList(title: String, subtitle: String? = null, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = S.c.muted)
                Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = S.c.text)
            }
        }
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(onOpen: (Utility) -> Unit, onEnter: () -> Unit) {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    val prices by StandrApp.live.prices.collectAsStateWithLifecycle()
    val gas by StandrApp.live.gasPrice.collectAsStateWithLifecycle()
    val status by StandrApp.live.status.collectAsStateWithLifecycle()
    val pendingUpdate by app.lrvdlinden.standr.notify.UpdateCheck.pending.collectAsStateWithLifecycle()
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val today = LocalDate.now(ZONE)
    val market = StandrApp.live.averageMarket()
    val months = data.activeUtilities.map { Calc.month(data, it, market, today) }
    val oneOff = Calc.oneOffsThisMonth(data, today)

    PullToRefreshBox(isRefreshing = refreshing, onRefresh = {
        scope.launch { refreshing = true; StandrApp.live.refresh(); refreshing = false }
    }) {
        ScreenList(today.format(DateTimeFormatter.ofPattern("MMMM", NL)).replaceFirstChar { it.titlecase(NL) }, data.home.addressLine.ifBlank { null }) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Night).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Kosten deze maand tot nu toe", color = Color(0xFFB9C1D6), fontSize = 13.sp)
                    Text(Format.euro(months.sumOf { it.costSoFar } + oneOff), color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Prognose ${Format.euro(months.sumOf { it.costForecast } + oneOff)}" +
                            (months.sumOf { it.costPrevious }.takeIf { it > 0 }?.let { " · vorige maand ${Format.euro(it)}" } ?: ""),
                        color = Color(0xFFB9C1D6), fontSize = 13.sp,
                    )
                    if (oneOff > 0) Text("Inclusief ${Format.euro(oneOff)} eenmalige kosten", color = Color(0xFFB9C1D6), fontSize = 12.sp)
                }
            }
            item {
                Text("⚠ " + app.lrvdlinden.standr.data.SettlementResult.OVERVIEW_NOTICE, fontSize = 12.sp, color = S.c.warning,
                    modifier = Modifier.padding(horizontal = 4.dp))
            }
            pendingUpdate?.let { u ->
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(S.c.accent.copy(alpha = 0.12f))
                            .clickable { uriHandler.openUri(u.url.ifBlank { "https://standr.lrvdlinden.app/android/" }) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Versie ${u.version} (${u.build}) staat klaar", modifier = Modifier.weight(1f), color = S.c.text, fontWeight = FontWeight.SemiBold)
                        Text("Bijwerken", color = S.c.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (data.homeWizard.any { it.live }) {
                item { HomeWizardNowCard() }
            }
            if (data.setup(Utility.STROOM).isActive && prices.isNotEmpty()) {
                item { PriceCard(data, prices) }
            }
            if (data.setup(Utility.GAS).isActive && gas != null) {
                item {
                    Card {
                        val s = data.supplier(Utility.GAS)
                        KeyValue("Gasprijs vandaag", Format.price(s?.effectiveUnitPrice(gas) ?: gas!!) + " /m³",
                            if (s?.isDynamic == true) "alles in, via EnergyZero" else "marktprijs, via EnergyZero")
                    }
                }
            }
            item { SectionTitle("Per voorziening") }
            months.forEach { m ->
                item {
                    Card(onClick = { onOpen(m.utility) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UtilityBadge(m.utility)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.utility.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = S.c.text)
                                Text(
                                    (data.supplier(m.utility)?.name ?: "Geen leverancier") + " · " +
                                        if (m.hasData) Format.usage(m.usageSoFar, m.utility) else "nog geen gegevens",
                                    fontSize = 12.sp, color = S.c.muted,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Format.euro(m.costSoFar), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = S.c.text)
                                Text("prognose ${Format.euro(m.costForecast)}", fontSize = 11.sp, color = S.c.muted)
                            }
                        }
                        SettlementLine(app.lrvdlinden.standr.data.Settlement.status(m.utility, data, market),
                            lastMonth = app.lrvdlinden.standr.data.Settlement.monthlyBills(m.utility, data, market, maxMonths = 2)
                                .firstOrNull { !it.isCurrent }) { onOpen(m.utility) }
                    }
                }
            }
            if (data.activeUtilities.any { data.setup(it).mode != InputMode.AUTOMATISCH }) {
                item {
                    Card(onClick = onEnter) {
                        Text("Meterstand of verbruik invullen", fontWeight = FontWeight.SemiBold, color = S.c.accent)
                        Text("Op de 1e van de maand krijg je er een herinnering voor.", fontSize = 12.sp, color = S.c.muted)
                    }
                }
            }
            status?.let { item { Text(it, fontSize = 12.sp, color = S.c.muted) } }
        }
    }
}

@Composable
private fun PriceCard(data: AppData, prices: List<app.lrvdlinden.standr.net.PricePoint>) {
    val s = data.supplier(Utility.STROOM)
    val now = Instant.now()
    val today = LocalDate.now(ZONE)
    val todays = prices.filter { it.start.atZone(ZONE).toLocalDate() == today }
    if (todays.isEmpty()) return
    fun allIn(p: Double) = s?.effectiveUnitPrice(p) ?: p
    val currentIdx = todays.indexOfLast { !it.start.isAfter(now) }.coerceAtLeast(0)
    val values = todays.map { allIn(it.price) }
    val avg = values.average()
    val lo = values.min(); val hi = values.max()
    Card {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Stroomprijs nu", fontWeight = FontWeight.SemiBold, color = S.c.text, modifier = Modifier.weight(1f))
            Text(if (s?.isDynamic == true) "alles in" else "marktprijs", fontSize = 11.sp, color = S.c.muted)
        }
        Text(Format.price(values[currentIdx]) + " /kWh", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = S.c.text)
        val muted = S.c.muted.copy(alpha = 0.35f)
        val ink = S.c.text
        Canvas(Modifier.fillMaxWidth().height(80.dp)) {
            val n = values.size
            val gap = 3.dp.toPx()
            val bw = (size.width - gap * (n - 1)) / n
            val base = (lo * 0.8)
            values.forEachIndexed { i, v ->
                val h = ((v - base) / (hi - base).coerceAtLeast(0.0001) * (size.height - 6)).toFloat() + 6
                val color = when {
                    i == currentIdx -> ink
                    v < avg - 0.03 -> Color(0xFF5DB47E)
                    v > avg + 0.05 -> Color(0xFFE0864A)
                    else -> muted
                }
                drawRoundRect(color, Offset(i * (bw + gap), size.height - h), Size(bw, h), CornerRadius(3.dp.toPx()))
            }
        }
        Row {
            listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEachIndexed { i, l ->
                Text(l, fontSize = 11.sp, color = S.c.muted, modifier = Modifier.weight(1f), textAlign = if (i == 4) androidx.compose.ui.text.style.TextAlign.End else null)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Laagst ${Format.price(lo)}", fontSize = 12.sp, color = S.c.text,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF5DB47E).copy(alpha = 0.16f)).padding(8.dp))
            Text("Hoogst ${Format.price(hi)}", fontSize = 12.sp, color = S.c.text,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFFE0864A).copy(alpha = 0.16f)).padding(8.dp))
        }
    }
}

@Composable
fun DetailScreen(u: Utility, onBack: () -> Unit, onEnter: () -> Unit) {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    val market = StandrApp.live.averageMarket()
    val m = Calc.month(data, u, market)
    val s = data.currentSupplier(u)
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Terug", tint = S.c.accent) }
                Text("${s?.name ?: "Geen leverancier"} · deze maand", fontSize = 13.sp, color = S.c.muted)
                Text(u.title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = S.c.text)
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(u.color.copy(alpha = 0.15f)).padding(16.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Verbruik tot nu toe", fontSize = 12.sp, color = S.c.muted)
                    Text(Format.usage(m.usageSoFar, u), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = S.c.text)
                }
                Column(Modifier.weight(1f)) {
                    Text("Prognose maand", fontSize = 12.sp, color = S.c.muted)
                    Text(Format.euro(m.costForecast), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = S.c.text)
                }
            }
        }
        if (s != null) {
            item {
                Card {
                    val price = s.effectiveUnitPrice(if (u == Utility.GAS) StandrApp.live.gasPrice.value else market)
                    KeyValue("Verbruik (prognose)", Format.euro(m.usageForecast * price), "${Format.usage(m.usageForecast, u)} × ${Format.price(price)}")
                    if (s.fixedPerYear > 0) KeyValue(if (u == Utility.WATER) "Vastrecht" else "Vaste leveringskosten", Format.euro(s.fixedPerYear / 12), "${Format.euro(s.fixedPerYear)} per jaar ÷ 12")
                    if (s.gridPerYear > 0) KeyValue("Netbeheerkosten", Format.euro(s.gridPerYear / 12), data.home.gridOperator.ifBlank { "per maand" })
                    if (s.meterPerYear > 0) KeyValue("Meetkosten", Format.euro(s.meterPerYear / 12), "${Format.euro(s.meterPerYear)} per jaar ÷ 12")
                    if (s.rentPerYear > 0) KeyValue("Huur afleverset", Format.euro(s.rentPerYear / 12), "${Format.euro(s.rentPerYear)} per jaar ÷ 12")
                    if (s.reductionPerYear > 0) KeyValue("Vermindering energiebelasting", Format.euro(-s.reductionPerYear / 12), "${Format.euro(s.reductionPerYear)} per jaar ÷ 12", S.c.positive)
                    KeyValue("Prognose deze maand", Format.euro(m.costForecast))
                }
            }
            if (s.note.isNotBlank()) item { Text(s.note, fontSize = 12.sp, color = S.c.muted) }
        }
        if (data.setup(u).mode != InputMode.AUTOMATISCH) {
            item {
                Card(onClick = onEnter) { Text("Meterstand invullen", fontWeight = FontWeight.SemiBold, color = S.c.accent) }
            }
        }
        val settlement = app.lrvdlinden.standr.data.Settlement.status(u, data, market)
        item { SectionTitle("Voorschot en jaarafrekening (indicatie)") }
        when (settlement) {
            is app.lrvdlinden.standr.data.SettlementStatus.Ready -> item { SettlementDetail(settlement.result) }
            app.lrvdlinden.standr.data.SettlementStatus.Incomplete -> item { FillAdvancePrompt() }
            app.lrvdlinden.standr.data.SettlementStatus.NoSettlement -> {
                val bills = app.lrvdlinden.standr.data.Settlement.monthlyBills(u, data, market)
                if (bills.isNotEmpty()) item { MonthlyBills(u, bills) }
                item { Text(app.lrvdlinden.standr.data.BillingMode.WERKELIJK.explanation, fontSize = 13.sp, color = S.c.muted) }
            }
            app.lrvdlinden.standr.data.SettlementStatus.CombinedWithElectricity -> item {
                Text("Gas telt mee in de indicatie van stroom (één voorschot).", fontSize = 13.sp, color = S.c.muted)
            }
        }
        item { Card { BillingEditor(u) } }
    }
}
