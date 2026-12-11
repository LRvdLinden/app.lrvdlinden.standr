package app.lrvdlinden.standr.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.BillingMode
import app.lrvdlinden.standr.data.BillingSettings
import app.lrvdlinden.standr.data.Format
import app.lrvdlinden.standr.data.NL
import app.lrvdlinden.standr.data.SettlementResult
import app.lrvdlinden.standr.data.SettlementStatus
import app.lrvdlinden.standr.data.Utility
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

val RefundGreen = Color(0xFF1F9D57)
val PayOrange = Color(0xFFE07A1F)

/** Termijnbedrag, frequentie en afrekenmaand van één voorziening. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillingEditor(u: Utility) {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    val b = data.billing(u)
    val store = StandrApp.store
    var amount by remember(u) { mutableStateOf(if (b.advanceAmount > 0) Format.number(b.advanceAmount, 2) else "") }
    val combinedGas = u == Utility.GAS && data.billing(Utility.STROOM).let { it.combinedWithGas && it.mode == BillingMode.VOORSCHOT } &&
        data.setup(Utility.STROOM).isActive

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Betalen en jaarafrekening", fontWeight = FontWeight.SemiBold, color = S.c.text)
        if (combinedGas) {
            Text("Gas zit in het termijnbedrag van stroom (één leverancier). Pas het aan bij stroom.", fontSize = 13.sp, color = S.c.muted)
            return@Column
        }
        PillRow(Modifier.fillMaxWidth()) {
            Pill("Voorschot", b.mode == BillingMode.VOORSCHOT, { store.setBilling(u) { it.copy(mode = BillingMode.VOORSCHOT, modeChosen = true) } }, Modifier.weight(1f))
            Pill("Werkelijk per maand", b.mode == BillingMode.WERKELIJK, { store.setBilling(u) { it.copy(mode = BillingMode.WERKELIJK, modeChosen = true) } }, Modifier.weight(1f))
        }
        Text(b.mode.explanation, fontSize = 12.sp, color = S.c.muted)
        if (b.mode == BillingMode.VOORSCHOT) {
            OutlinedTextField(
                amount,
                { amount = it; parseNumber(it)?.let { v -> store.setBilling(u) { s -> s.copy(advanceAmount = v) } } },
                label = { Text("Termijnbedrag incl. btw") }, prefix = { Text("€ ") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            Text("Hoe vaak betaal je?", fontSize = 13.sp, color = S.c.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BillingSettings.frequencies.forEach { (n, label) ->
                    Chip(label, b.advancesPerYear == n) { store.setBilling(u) { it.copy(advancesPerYear = n) } }
                }
            }
            Text("Maand van de jaarafrekening", fontSize = 13.sp, color = S.c.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Month.entries.forEach { m ->
                    Chip(m.getDisplayName(TextStyle.SHORT, NL).replace(".", ""), b.settlementMonth == m.value) {
                        store.setBilling(u) { it.copy(settlementMonth = m.value) }
                    }
                }
            }
            Text("Staat op je laatste jaarafrekening: het einde van de periode van 12 maanden.", fontSize = 12.sp, color = S.c.muted)
            if (u == Utility.STROOM && data.setup(Utility.GAS).isActive) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Eén termijnbedrag voor stroom en gas", color = S.c.text)
                        Text("Zelfde leverancier, één bedrag", fontSize = 12.sp, color = S.c.muted)
                    }
                    Switch(checked = b.combinedWithGas, onCheckedChange = { on -> store.setBilling(u) { it.copy(combinedWithGas = on) } })
                }
            }
        }
    }
}


/** Eén regel voor op de overzichtskaart. */
@Composable
fun SettlementLine(status: SettlementStatus, onFill: () -> Unit) {
    when (status) {
        is SettlementStatus.Ready -> {
            val r = status.result
            Text("${r.monthLabel}: ${r.shortText}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = if (r.isEven) S.c.muted else if (r.isRefund) RefundGreen else PayOrange)
        }
        SettlementStatus.NoSettlement -> Text("Je betaalt elke maand je werkelijke verbruik", fontSize = 12.sp, color = S.c.muted)
        SettlementStatus.CombinedWithElectricity -> Text("Jaarafrekening samen met stroom", fontSize = 12.sp, color = S.c.muted)
        SettlementStatus.Incomplete -> Text("Vul termijnbedrag en afrekenmaand in", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = S.c.accent, modifier = Modifier.clickable(onClick = onFill))
    }
}

/** Opbouw van de indicatie op het detailscherm. */
@Composable
fun SettlementDetail(r: SettlementResult) {
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", NL)
    Card {
        Text("Indicatie jaarafrekening", fontWeight = FontWeight.SemiBold, color = S.c.text)
        Text(r.sentence, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = if (r.isEven) S.c.text else if (r.isRefund) RefundGreen else PayOrange)
        Text("Periode ${r.periodStart.format(fmt)} – ${r.periodEndExclusive.minusDays(1).format(fmt)}" +
            if (r.utilities.size > 1) " (stroom en gas samen)" else "", fontSize = 12.sp, color = S.c.muted)
        KeyValue("Kosten tot nu toe", Format.euro(r.costSoFar), "verbruik × tarief + vaste kosten − vermindering")
        KeyValue("Prognose rest van de periode", Format.euro(r.costRest), "zelfde maanden vorig jaar of je daggemiddelde")
        if (r.oneOffs > 0) KeyValue("Waarvan eenmalige kosten", Format.euro(r.oneOffs))
        KeyValue("Verwachte kosten periode", Format.euro(r.totalCost))
        KeyValue("Betaalde en nog te betalen termijnen", "− " + Format.euro(r.advancesTotal), "${r.advancesCount} × ${Format.euro(r.advanceAmount)}")
        KeyValue(if (r.isRefund) "Terug (indicatie)" else "Bijbetalen (indicatie)", Format.euro(kotlin.math.abs(r.difference)),
            valueColor = if (r.isRefund) RefundGreen else PayOrange)
        KeyValue("Advies termijnbedrag", Format.euro(r.advice), "hiermee kom je ongeveer quitte uit")
        Text(r.confidence.label, fontSize = 12.sp, color = if (r.confidence.name == "LAAG") S.c.warning else S.c.muted)
        Text(SettlementResult.DISCLAIMER, fontSize = 12.sp, color = S.c.muted)
    }
}
