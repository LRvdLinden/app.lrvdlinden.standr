package app.lrvdlinden.standr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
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
import app.lrvdlinden.standr.data.MonthlyBill
import app.lrvdlinden.standr.data.SettlementMonth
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
        Text("Voorschot en afrekening", fontWeight = FontWeight.SemiBold, color = S.c.text)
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
                label = { Text("Voorschot per termijn (incl. btw)") }, prefix = { Text("€ ") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            Text("Hoe vaak betaal je?", fontSize = 13.sp, color = S.c.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BillingSettings.frequencies.forEach { (n, label) ->
                    Chip(label, b.advancesPerYear == n) { store.setBilling(u) { it.copy(advancesPerYear = n) } }
                }
            }
            Text("Maand van de jaarafrekening (optioneel)", fontSize = 13.sp, color = S.c.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Weet ik niet (vanaf eerste meting)", b.settlementMonth == 0) { store.setBilling(u) { it.copy(settlementMonth = 0) } }
                Month.entries.forEach { m ->
                    Chip(m.getDisplayName(TextStyle.SHORT, NL).replace(".", ""), b.settlementMonth == m.value) {
                        store.setBilling(u) { it.copy(settlementMonth = m.value) }
                    }
                }
            }
            Text("Je voorschot en de afrekenmaand staan op je jaarafrekening of in de app van je leverancier. De afrekenmaand is het einde van je periode van 12 maanden. Weet je die niet, dan rekent Standr vanaf je eerste meting.", fontSize = 12.sp, color = S.c.muted)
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
fun SettlementLine(status: SettlementStatus, lastMonth: MonthlyBill? = null, onFill: () -> Unit) {
    when (status) {
        is SettlementStatus.Ready -> {
            val r = status.result
            Text(r.soFarShort, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = if (kotlin.math.abs(r.balanceSoFar) < 5) S.c.muted else if (r.isAheadSoFar) RefundGreen else PayOrange)
        }
        SettlementStatus.NoSettlement -> Text(
            if (lastMonth != null && lastMonth.dataDays > 0)
                monthTitle(lastMonth) + ": " + Format.euro(lastMonth.total) + if (lastMonth.isActual) " (echt)" else ""
            else "Je betaalt elke maand je werkelijke verbruik",
            fontSize = 12.sp, color = S.c.muted)
        SettlementStatus.CombinedWithElectricity -> Text("Jaarafrekening samen met stroom", fontSize = 12.sp, color = S.c.muted)
        SettlementStatus.Incomplete -> Text("Vul je voorschot per maand in", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = S.c.accent, modifier = Modifier.clickable(onClick = onFill))
    }
}

/** Grote waarschuwing: alles is een indicatie. */
@Composable
fun IndicationDisclaimer(compact: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(S.c.warning.copy(alpha = 0.14f)).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = S.c.warning)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(SettlementResult.BIG_DISCLAIMER_TITLE, fontWeight = FontWeight.Bold, color = S.c.text)
            Text(if (compact) SettlementResult.DISCLAIMER else SettlementResult.BIG_DISCLAIMER, fontSize = 13.sp, color = S.c.text)
        }
    }
}

/** Opvallende knop als het voorschot nog ontbreekt. */
@Composable
fun FillAdvancePrompt(onClick: (() -> Unit)? = null) {
    Card(onClick = onClick) {
        Text("Vul je voorschot per maand in", fontWeight = FontWeight.Bold, color = S.c.accent, fontSize = 16.sp)
        Text("Dan zie je per maand je verbruik tegenover je voorschot, en of je tot nu toe moet bijbetalen of terugkrijgt. Vul het hieronder in.",
            fontSize = 13.sp, color = S.c.muted)
    }
}

/** Opbouw van de indicatie op het detailscherm: tot nu toe, per maand en de hele periode. */
@Composable
fun SettlementDetail(r: SettlementResult) {
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", NL)
    val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", NL)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IndicationDisclaimer()
        Card {
            Text("Tot nu toe", fontWeight = FontWeight.SemiBold, color = S.c.text)
            KeyValue("Kosten t/m vandaag", Format.euro(r.costSoFar))
            KeyValue("Betaalde voorschotten t/m deze maand", "− " + Format.euro(r.advancesPaidSoFar))
            KeyValue(if (r.isAheadSoFar) "Tot nu toe te veel betaald" else "Tot nu toe te weinig betaald",
                Format.euro(kotlin.math.abs(r.balanceSoFar)), valueColor = if (r.isAheadSoFar) RefundGreen else PayOrange)
            Text(if (r.isAheadSoFar) "Je hebt tot nu toe meer voorschot betaald dan je verbruik kostte. Als het zo blijft, krijg je geld terug."
                else "Je verbruik kostte tot nu toe meer dan je voorschot. Als het zo blijft, moet je bijbetalen.",
                fontSize = 12.sp, color = S.c.muted)
        }
        Card {
            Text("Per maand: verbruik tegenover voorschot", fontWeight = FontWeight.SemiBold, color = S.c.text)
            r.months.forEach { m -> MonthRow(m, monthFmt) }
            Text("Kosten per maand = verbruik × tarief + vaste kosten + eenmalige kosten. Maanden zonder metingen en de komende maanden zijn geschat (vorig jaar of je gemiddelde).",
                fontSize = 12.sp, color = S.c.muted)
        }
        Card {
            Text("Hele periode", fontWeight = FontWeight.SemiBold, color = S.c.text)
            Text(r.sentence, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = if (r.isEven) S.c.text else if (r.isRefund) RefundGreen else PayOrange)
            Text((if (r.settlementMonthAssumed) "Afrekenmaand onbekend: periode vanaf je eerste meting · " else "${r.monthLabel} · ") +
                "${r.periodStart.format(fmt)} – ${r.periodEndExclusive.minusDays(1).format(fmt)}" +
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
}

@Composable
private fun MonthRow(m: SettlementMonth, fmt: DateTimeFormatter) {
    val active = m.isPast || m.isCurrent
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.month.format(fmt).replaceFirstChar { it.titlecase(NL) }, fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp, color = if (active) S.c.text else S.c.muted)
            Spacer(Modifier.width(8.dp))
            Text(m.status, fontSize = 11.sp, color = S.c.muted, modifier = Modifier.weight(1f))
            Text(if (m.difference >= 0) "+ " + Format.euro(m.difference) else "− " + Format.euro(-m.difference),
                fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                color = if (m.difference > 0) PayOrange else RefundGreen)
        }
        Row {
            Text("Kosten ${Format.euro(m.cost)}", fontSize = 12.sp, color = S.c.muted, modifier = Modifier.weight(1f))
            Text("Voorschot ${Format.euro(m.advance)}", fontSize = 12.sp, color = S.c.muted)
        }
    }
}


private fun monthTitle(b: MonthlyBill, withYear: Boolean = false): String =
    b.month.format(DateTimeFormatter.ofPattern(if (withYear) "MMMM yyyy" else "MMMM", NL)).replaceFirstChar { it.titlecase(NL) }

/** Maandafrekeningen: per maand het echte verbruik en de kosten, bij een contract zonder jaarafrekening. */
@Composable
fun MonthlyBills(u: Utility, bills: List<MonthlyBill>) {
    var showAll by remember(u) { mutableStateOf(false) }
    val hasActual = bills.any { it.actualDays > 0 }
    Card {
        Text("Maandafrekeningen", fontWeight = FontWeight.SemiBold, color = S.c.text)
        Text("Per maand je echte verbruik en kosten", fontSize = 12.sp, color = S.c.muted)
        (if (showAll) bills else bills.take(6)).forEach { b ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(monthTitle(b, true), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = S.c.text)
                    if (b.isCurrent) {
                        Spacer(Modifier.width(8.dp))
                        Text("tot nu toe", fontSize = 11.sp, color = S.c.muted)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(Format.euro(b.total), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = S.c.text)
                }
                Text(Format.usage(b.usage, u) + (b.averagePrice?.let { " · gem. ${Format.price(it)} per ${u.unit}" } ?: ""),
                    fontSize = 13.sp, color = S.c.muted)
                Row {
                    Text("Verbruik ${Format.euro(b.usageCost)}", fontSize = 12.sp, color = S.c.text, modifier = Modifier.weight(1f))
                    Text(b.source, fontSize = 12.sp, fontWeight = if (b.isActual) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (b.isActual) RefundGreen else S.c.muted)
                }
                Row {
                    Text("Vaste kosten ${Format.euro(b.fixed)}", fontSize = 12.sp, color = S.c.text, modifier = Modifier.weight(1f))
                    Text("uit je tarief", fontSize = 12.sp, color = S.c.muted)
                }
                if (b.oneOff != 0.0) Text("Eenmalig ${Format.euro(b.oneOff)}", fontSize = 12.sp, color = S.c.text)
            }
        }
        if (bills.size > 6) {
            Text(if (showAll) "Minder tonen" else "Alle ${bills.size} maanden tonen", color = S.c.accent, fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp, modifier = Modifier.clickable { showAll = !showAll }.padding(vertical = 6.dp))
        }
        Text(if (hasActual) MonthlyBill.FOOTER_ACTUAL else MonthlyBill.FOOTER_CALCULATED, fontSize = 12.sp, color = S.c.muted)
    }
}
