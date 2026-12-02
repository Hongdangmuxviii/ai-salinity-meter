package com.aisalt.meter.ui.biz

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aisalt.meter.biz.BizState
import com.aisalt.meter.biz.BizViewModel
import com.aisalt.meter.biz.Brand
import com.aisalt.meter.biz.HqStoreStat
import com.aisalt.meter.biz.QcRules
import com.aisalt.meter.biz.Verdict
import com.aisalt.meter.ui.kit.ListRow
import com.aisalt.meter.ui.kit.Pill
import com.aisalt.meter.ui.kit.RowGroup
import com.aisalt.meter.ui.kit.SaltCard
import com.aisalt.meter.ui.kit.SecondaryButton
import com.aisalt.meter.ui.kit.SectionLabel
import com.aisalt.meter.ui.kit.StatusDot
import com.aisalt.meter.ui.theme.Salt
import kotlinx.coroutines.delay

/**
 * Head-office live QC — a mock. The numbers come from [BizViewModel]'s simulated feed, plus
 * this store's real measurements, to show what head office would see.
 */
@Composable
fun HqScreen(bs: BizState, biz: BizViewModel, modifier: Modifier, push: (String) -> Unit, myMeterOnline: Boolean = true) {
    val c = Salt.colors
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now = System.currentTimeMillis() } }
    var detail by remember { mutableStateOf<String?>(null) }
    val stores = bs.hqStores
    val total = stores.sumOf { it.today }
    val passed = stores.sumOf { it.passed }
    val needCheck = stores.filter { it.online && it.status == Verdict.FAIL }
    val offline = stores.filterNot { it.online }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("본사 실시간 QC", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            LiveBadge()
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("전국 ${stores.size}개 매장 · ${Brand.RECIPE_VERSION}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            Pill("데모 데이터", c.ink2, c.surfaceMuted)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("${total}건", "오늘 측정", Modifier.weight(1f))
            val rate = if (total == 0) 100 else passed * 100 / total
            StatTile("$rate%", "적합률", Modifier.weight(1f), color = if (rate >= 90) c.ok else c.warn)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("${needCheck.size}곳", "점검 필요 매장", Modifier.weight(1f), color = if (needCheck.isEmpty()) c.ok else c.high)
            StatTile("${stores.count { it.online }}/${stores.size}", "접속 중 매장", Modifier.weight(1f))
        }

        // Alerts
        if (needCheck.isNotEmpty() || offline.isNotEmpty()) {
            SectionLabel("알림")
            needCheck.forEach { s ->
                SaltCard(color = c.highSoft) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VerdictPill(Verdict.FAIL, text = "점검 필요")
                        Text(s.store.name, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        (if (s.failStreak >= 2) "부적합 ${s.failStreak}회 연속 · " else "") +
                            "오늘 적합률 ${(s.passRate * 100).toInt()}% · 최근 ${s.lastMenuId?.let { Brand.menu(it).name } ?: ""} ${QcRules.pct(s.lastPct)}",
                        style = MaterialTheme.typography.bodyMedium, color = c.ink2,
                    )
                    Text("추정 원인: 육수 통 희석 비율 확인 필요", style = MaterialTheme.typography.bodySmall, color = c.ink3)
                    SecondaryButton(if (s.requested) "재측정 요청함 · 응답 기다리는 중" else "재측정 요청 보내기", { biz.requestRecheck(s.store.code) }, Modifier.fillMaxWidth(), enabled = !s.requested)
                }
            }
            offline.forEach { s ->
                SaltCard(color = c.surfaceMuted) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusDot(c.ink3)
                        Text("${s.store.name} 염도계 접속 끊김", style = MaterialTheme.typography.titleSmall)
                    }
                    Text("마지막 측정 ${ago(s.lastTime, now)} · 매장에 전원 확인 알림 보냄", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
            }
        }

        // Stores
        SectionLabel("매장별 현황")
        RowGroup {
            stores.sortedWith(compareBy<HqStoreStat>({ !it.mine }, { -it.status.ordinal }, { it.store.code })).forEachIndexed { i, s ->
                StoreRow(s, now, divider = i < stores.lastIndex) { detail = s.store.code }
            }
        }

        // Menu averages vs spec, from the live feed
        SectionLabel("메뉴별 평균 · 최근 측정 기준")
        SaltCard {
            val byMenu = bs.hqFeed.groupBy { it.menuId }
            Brand.menus.filter { byMenu.containsKey(it.id) }.forEach { m ->
                val list = byMenu.getValue(m.id)
                val avg = list.map { it.pct }.average()
                val v = QcRules.judge(avg, m).verdict
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text("${list.size}건 · ", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                    Text(QcRules.pct(avg), style = MaterialTheme.typography.titleSmall, color = verdictColor(v, c))
                }
                QcGauge(avg, m, height = 16.dp, labels = false)
            }
        }

        // Live feed
        SectionLabel("실시간 측정")
        RowGroup {
            val feed = bs.hqFeed.take(12)
            feed.forEachIndexed { i, e ->
                val m = Brand.menu(e.menuId)
                val name = Brand.store(e.storeCode)?.name ?: e.storeCode
                val mine = e.storeCode == bs.storeCode
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(hhmm(e.time), style = MaterialTheme.typography.labelMedium, color = c.ink3)
                        Column(Modifier.weight(1f)) {
                            Text(name + if (mine) " (이 매장)" else "", style = MaterialTheme.typography.titleSmall, color = if (mine) c.primary else c.ink)
                            Text(m.name + " · " + QcRules.pct(e.pct) + if (e.fixed) " · 보정 후" else "", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                        VerdictPill(e.verdict)
                    }
                    if (i < feed.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.line))
                }
            }
        }

        // Recipe deployment
        SectionLabel("기준표 배포")
        RowGroup {
            ListRow(Brand.RECIPE_VERSION, subtitle = Brand.RECIPE_DEPLOYED, value = "${stores.size - offline.size}/${stores.size} 매장 적용", valueColor = c.ok)
            ListRow("기준표 보기", chevron = true, divider = false, onClick = { push("specs") })
        }
        Text("이 화면은 본사 관리자용 화면을 미리 보여 주는 목업이에요. 이 매장에서 잰 결과는 실제로 이 화면에 함께 나타나요.", style = MaterialTheme.typography.bodySmall, color = c.ink3)
    }

    detail?.let { code ->
        val s = stores.firstOrNull { it.store.code == code }
        if (s == null) { detail = null; return@let }
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text("${Brand.NAME} ${s.store.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${s.store.region} · ${s.store.code}" + if (s.mine) " · 이 매장" else "", color = c.ink2)
                    Text("오늘 ${s.today}건 · 적합률 ${(s.passRate * 100).toInt()}%")
                    Text("최근 ${s.lastMenuId?.let { Brand.menu(it).name } ?: "—"} ${QcRules.pct(s.lastPct)} · ${ago(s.lastTime, now)}")
                    val on = if (s.mine) myMeterOnline else s.online
                    Text(if (on) "염도계 접속 중" else "염도계 접속 끊김", color = if (on) c.ok else c.ink3)
                }
            },
            confirmButton = {
                TextButton(onClick = { biz.requestRecheck(s.store.code); detail = null }, enabled = s.online && !s.requested) { Text("재측정 요청") }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("닫기") } },
        )
    }
}

@Composable
private fun StoreRow(s: HqStoreStat, now: Long, divider: Boolean, onClick: () -> Unit) {
    val c = Salt.colors
    val col = if (!s.online) c.ink3 else verdictColor(s.status, c)
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusDot(col)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(s.store.name, style = MaterialTheme.typography.titleSmall)
                    if (s.mine) Pill("이 매장", c.primary, c.primarySoft)
                    if (s.requested) Pill("요청함", c.warn, c.warnSoft)
                }
                Text(
                    if (!s.online) "접속 끊김 · 마지막 ${ago(s.lastTime, now)}"
                    else if (s.today == 0) "오늘 측정 없음"
                    else "오늘 ${s.today}건 · 적합 ${(s.passRate * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall, color = c.ink2,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(QcRules.pct(s.lastPct), style = MaterialTheme.typography.titleSmall, color = s.lastVerdict?.let { verdictColor(it, c) } ?: c.ink3)
                Text(s.lastMenuId?.let { Brand.menu(it).name } ?: "", style = MaterialTheme.typography.labelSmall, color = c.ink3)
            }
        }
        if (divider) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.line))
    }
}

@Composable
private fun LiveBadge() {
    val c = Salt.colors
    val t = rememberInfiniteTransition(label = "live")
    val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "blink")
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(c.highSoft).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(c.high))
        Text("LIVE", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.high)
    }
}
