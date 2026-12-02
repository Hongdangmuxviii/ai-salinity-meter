package com.aisalt.meter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aisalt.meter.data.CookRecord
import com.aisalt.meter.data.MeterUiState
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.data.SaltReport
import com.aisalt.meter.data.Taste
import com.aisalt.meter.data.Wording
import com.aisalt.meter.ui.kit.Pill
import com.aisalt.meter.ui.kit.RowGroup
import com.aisalt.meter.ui.kit.SaltCard
import com.aisalt.meter.ui.kit.SectionLabel
import com.aisalt.meter.ui.kit.Segmented
import com.aisalt.meter.ui.theme.Salt
import com.aisalt.meter.ui.theme.tasteColor
import com.aisalt.meter.ui.theme.tasteSoft
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** "내 염도": how salty the food this person ate recently was. */
@Composable
fun ReportScreen(st: MeterUiState, vm: MeterViewModel, modifier: Modifier, push: (String) -> Unit) {
    val c = Salt.colors
    val user = st.activeUser
    var range by rememberSaveable { mutableIntStateOf(0) }
    val days = if (range == 0) 7 else 30
    val report = remember(st.history, user?.id, days) {
        user?.let { SaltReport.build(st.history, it.id, System.currentTimeMillis(), days) }
    }
    val target = user?.defaultTargetPct ?: Wording.DEFAULT_TARGET
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle("내 염도", Modifier.weight(1f))
            WhoChip(st) { push("profiles") }
        }
        Segmented(listOf("최근 7일", "최근 30일"), range) { range = it }
        if (report == null || report.meals.isEmpty()) {
            SaltCard {
                Text("아직 먹은 기록이 없어요", style = MaterialTheme.typography.titleMedium)
                Text(
                    "간 맞추기를 마치고 ‘누가 드시나요?’에서 ${user?.name ?: "나"}님을 고르거나, 밖에서 먹은 국물을 ‘염도만 빠르게 재기’로 재고 ‘먹은 음식으로 기록’을 누르면 여기에 쌓여요.",
                    style = MaterialTheme.typography.bodyMedium, color = c.ink2,
                )
            }
            return@Column
        }
        val avg = report.avgPct!!
        val taste = Wording.taste(avg, target)
        // Summary
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.tasteSoft(taste)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("최근 ${days}일 · ${report.meals.size}번 먹은 국물 평균", style = MaterialTheme.typography.titleSmall, color = c.tasteColor(taste))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Wording.pct(avg), style = MaterialTheme.typography.displayMedium)
                report.trendPct?.let { d ->
                    val txt = when {
                        abs(d) < 0.02 -> "지난 ${days}일과 비슷해요"
                        d > 0 -> "지난 ${days}일보다 ${fmtP(d)}%p 짜졌어요"
                        else -> "지난 ${days}일보다 ${fmtP(-d)}%p 싱거워졌어요"
                    }
                    Text(txt, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
            }
            Text(summaryLine(taste, user?.name), style = MaterialTheme.typography.titleMedium)
        }
        // Bowl salt
        report.saltPerBowlG?.let { g ->
            SaltCard {
                Text("국 한 그릇(250 mL)에 든 소금", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                Text("약 ${Wording.grams(g)}", style = MaterialTheme.typography.headlineSmall)
                val share = ((report.bowlShareOfDailyLimit ?: 0.0) * 100).roundToInt()
                ShareBar(share)
                Text(
                    "국물을 다 마셨을 때 기준이에요. 세계보건기구는 어른 하루 소금을 5 g 미만으로 권해요. 한 그릇이 그중 약 $share%예요.",
                    style = MaterialTheme.typography.bodySmall, color = c.ink2,
                )
            }
        }
        // Chart
        SectionLabel("먹은 날마다")
        SaltCard {
            MealChart(report.meals, target, days)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendSwatch(c.ok.copy(alpha = 0.18f)); Text("내 입맛 ±0.05", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                LegendDot(c.ink); Text("먹은 국물", style = MaterialTheme.typography.bodySmall, color = c.ink2)
            }
        }
        // By food
        SectionLabel("음식별")
        RowGroup {
            report.byFood.forEachIndexed { i, f ->
                val t = Wording.taste(f.avgPct, target)
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.food, style = MaterialTheme.typography.titleMedium)
                            Text("${f.count}번 · 마지막 ${whenText(f.lastEpochMs)}", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                        Pill("${t.label} ${Wording.pct(f.avgPct)}", c.tasteColor(t), c.tasteSoft(t))
                    }
                    if (i < report.byFood.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(c.line))
                }
            }
        }
        if (report.meals.size >= 2 && report.saltiest != null && report.blandest != null && report.saltiest.id != report.blandest.id) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExtremeCard("가장 짰던", report.saltiest, target, Modifier.weight(1f))
                ExtremeCard("가장 싱거웠던", report.blandest, target, Modifier.weight(1f))
            }
        }
        SaltCard(color = c.primarySoft) {
            Text("한 가지 팁", style = MaterialTheme.typography.titleSmall, color = c.primary)
            Text(tip(taste), style = MaterialTheme.typography.bodyMedium)
        }
        SectionLabel("최근 먹은 음식")
        RowGroup {
            val recent = report.meals.take(10)
            recent.forEachIndexed { i, r -> RecordRow(r, divider = i < recent.lastIndex) }
        }
        Text("측정값은 국물 기준 참고치예요. 건강 관리는 전문가와 상의하세요.", style = MaterialTheme.typography.bodySmall, color = c.ink3)
        Spacer(Modifier.height(8.dp))
    }
}

private fun fmtP(v: Double) = String.format(Locale.US, "%.2f", v)

private fun summaryLine(t: Taste, name: String?): String {
    val who = name?.let { "${it}님은 " } ?: ""
    return when (t) {
        Taste.JUST_RIGHT -> "${who}평소 입맛대로 드셨어요"
        Taste.SLIGHTLY_BLAND -> "${who}평소 입맛보다 조금 싱겁게 드셨어요"
        Taste.BLAND -> "${who}평소보다 꽤 싱겁게 드셨어요"
        Taste.SLIGHTLY_SALTY -> "${who}평소 입맛보다 조금 짜게 드셨어요"
        Taste.SALTY -> "${who}평소보다 꽤 짜게 드셨어요"
    }
}

private fun tip(t: Taste): String = when {
    t.isHigh -> "국물은 조금 남기고 건더기 위주로 드시면 같은 국이라도 소금을 덜 드시게 돼요."
    t == Taste.JUST_RIGHT -> "입맛대로 잘 맞추고 있어요. 간을 맞출 때 목표를 0.1%만 낮춰 봐도 맛 차이는 작고 소금은 줄어요."
    else -> "싱겁게 드시고 있어요. 지금 습관을 유지해 보세요."
}

@Composable
private fun ShareBar(percent: Int) {
    val c = Salt.colors
    Canvas(Modifier.fillMaxWidth().height(10.dp).semantics { contentDescription = "하루 권장량의 $percent 퍼센트" }) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(c.line, cornerRadius = r)
        drawRoundRect(if (percent >= 50) c.high else c.warn, size = Size(size.width * (percent / 100f).coerceIn(0f, 1f), size.height), cornerRadius = r)
    }
}

@Composable
private fun LegendSwatch(color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(18.dp, 12.dp).clip(RoundedCornerShape(3.dp)).background(color))
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(10.dp)) { drawCircle(color, size.minDimension / 2, center) }
}

/** One dot per meal over the period; band = this person's taste ±0.05 %p. */
@Composable
private fun MealChart(meals: List<CookRecord>, target: Double, days: Int) {
    val c = Salt.colors
    val now = System.currentTimeMillis()
    val from = now - days * 86_400_000L
    val values = meals.mapNotNull { it.finalPct }
    val lo = minOf(values.minOrNull() ?: target, target - 0.2).coerceAtLeast(0.0) - 0.05
    val hi = maxOf(values.maxOrNull() ?: target, target + 0.2) + 0.05
    val avg = values.average()
    Canvas(
        Modifier.fillMaxWidth().height(160.dp).semantics {
            contentDescription = "최근 ${days}일 동안 ${meals.size}번, 평균 ${Wording.pct(avg)}"
        },
    ) {
        fun y(p: Double) = (size.height * (1 - (p - lo) / (hi - lo))).toFloat()
        fun x(t: Long) = (size.width * ((t - from).toDouble() / (now - from))).toFloat().coerceIn(6f, size.width - 6f)
        // band
        drawRect(c.ok.copy(alpha = 0.18f), Offset(0f, y(target + 0.05)), Size(size.width, y(target - 0.05) - y(target + 0.05)))
        // grid at the three presets
        Wording.presets.forEach { p ->
            if (p.pct in lo..hi) drawLine(c.line, Offset(0f, y(p.pct)), Offset(size.width, y(p.pct)), 1.dp.toPx())
        }
        // average
        drawLine(c.ink2, Offset(0f, y(avg)), Offset(size.width, y(avg)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        meals.forEach { m ->
            val p = m.finalPct ?: return@forEach
            val t = Wording.taste(p, target)
            drawCircle(c.surface, 7.dp.toPx(), Offset(x(m.epochMs), y(p)))
            drawCircle(c.tasteColor(t), 5.dp.toPx(), Offset(x(m.epochMs), y(p)))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text("${days}일 전", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Salt.colors.ink3)
        Text("평균 ${Wording.pct(avg)} (점선)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Salt.colors.ink2)
        Text("오늘", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Salt.colors.ink3, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun ExtremeCard(label: String, r: CookRecord, target: Double, modifier: Modifier) {
    val c = Salt.colors
    val t = Wording.taste(r.finalPct ?: target, target)
    SaltCard(modifier, padding = 14.dp) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.ink2)
        Text(r.food, style = MaterialTheme.typography.titleMedium)
        Text(Wording.pct(r.finalPct), style = MaterialTheme.typography.titleLarge, color = c.tasteColor(t))
        Text(whenText(r.epochMs), style = MaterialTheme.typography.bodySmall, color = c.ink3)
    }
}
