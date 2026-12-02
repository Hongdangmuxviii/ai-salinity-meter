package com.aisalt.meter.ui.biz

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aisalt.meter.biz.BizState
import com.aisalt.meter.biz.BizViewModel
import com.aisalt.meter.biz.Brand
import com.aisalt.meter.biz.MenuSpec
import com.aisalt.meter.biz.QcRecord
import com.aisalt.meter.biz.QcRules
import com.aisalt.meter.biz.QcSession
import com.aisalt.meter.biz.Verdict
import com.aisalt.meter.ble.LinkState
import com.aisalt.meter.data.MeterUiState
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.ui.VirtualMeterLink
import com.aisalt.meter.ui.kit.CheckGlyph
import com.aisalt.meter.ui.kit.FlowScaffold
import com.aisalt.meter.ui.kit.IconTile
import com.aisalt.meter.ui.kit.LinkButton
import com.aisalt.meter.ui.kit.ListRow
import com.aisalt.meter.ui.kit.Pill
import com.aisalt.meter.ui.kit.PrimaryButton
import com.aisalt.meter.ui.kit.ProgressRing
import com.aisalt.meter.ui.kit.RowGroup
import com.aisalt.meter.ui.kit.SaltCard
import com.aisalt.meter.ui.kit.SecondaryButton
import com.aisalt.meter.ui.kit.SectionLabel
import com.aisalt.meter.ui.kit.StatusDot
import com.aisalt.meter.ui.kit.StepHeader
import com.aisalt.meter.ui.kit.WarningGlyph
import com.aisalt.meter.ui.theme.Salt
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- home (측정)

@Composable
fun StoreHomeScreen(st: MeterUiState, vm: MeterViewModel, bs: BizState, biz: BizViewModel, modifier: Modifier, push: (String) -> Unit, openToday: () -> Unit) {
    val c = Salt.colors
    val ready = st.link == LinkState.READY
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BrandWordmark() }
            Pill(bs.store?.name ?: "매장 미선택", c.primary, c.primarySoft)
        }

        // Device
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).clickable { push("device") }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatusDot(if (ready) c.ok else if (st.reconnecting || st.link == LinkState.CONNECTING) c.warn else c.ink3)
            Text(
                when {
                    ready -> "염도계 연결됨"
                    st.reconnecting || st.link == LinkState.CONNECTING -> "염도계 연결하는 중…"
                    else -> "염도계가 연결되지 않았어요"
                },
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
            )
            Text(if (ready) (st.deviceName ?: "") else "연결하기", style = MaterialTheme.typography.bodySmall, color = if (ready) c.ink2 else c.primary, maxLines = 1)
        }

        // Head-office requests
        bs.openRequests.forEach { r ->
            SaltCard(color = c.warnSoft) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("본사 요청", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.warn)
                    Text("${r.from} · ${hhmm(r.time)}", style = MaterialTheme.typography.labelMedium, color = c.ink2)
                }
                Text(r.note, style = MaterialTheme.typography.titleMedium)
                PrimaryButton("${Brand.menu(r.menuId).name} 지금 측정", { biz.startSession(r.menuId, vm) })
            }
        }

        // Today at a glance
        val today = bs.today
        Row(Modifier.fillMaxWidth().clickable(onClick = openToday), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("${today.size}건", "오늘 측정", Modifier.weight(1f))
            val pass = if (today.isEmpty()) null else today.count { it.verdict == "PASS" } * 100 / today.size
            StatTile(pass?.let { "$it%" } ?: "—", "적합률", Modifier.weight(1f), color = if (pass == null || pass >= 90) c.ok else c.warn)
            StatTile("${today.count { it.fixes.isNotEmpty() }}건", "보정함", Modifier.weight(1f))
        }

        SectionLabel("메뉴를 골라 한 그릇을 재 주세요")
        Brand.menus.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { m -> MenuCard(m, Modifier.weight(1f)) { biz.startSession(m.id, vm) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceMuted).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BowlGlyph(c.ink2, 30.dp)
            Text("본사 전용 그릇을 쓰기 때문에 국물 양은 재지 않아요. 표시선까지만 담아 주세요.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
}

@Composable
private fun MenuCard(m: MenuSpec, modifier: Modifier, onClick: () -> Unit) {
    val c = Salt.colors
    Column(
        modifier.heightIn(min = 132.dp).clip(RoundedCornerShape(20.dp)).background(c.surface).clickable(onClick = onClick)
            .semantics { role = Role.Button }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(m.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Text(m.desc, style = MaterialTheme.typography.bodySmall, color = c.ink2, maxLines = 1)
        Spacer(Modifier.weight(1f, fill = false).height(6.dp))
        Text("기준 ${QcRules.pct(m.targetPct)}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = c.primary)
        Text("${m.bowl.removePrefix("전용 ")} · ${m.brothMl.toInt()} mL", style = MaterialTheme.typography.labelSmall, color = c.ink3, maxLines = 1)
    }
}

// ---------------------------------------------------------------- one bowl

@Composable
fun QcSessionScreen(st: MeterUiState, vm: MeterViewModel, bs: BizState, biz: BizViewModel, openDevice: () -> Unit) {
    val s = bs.session ?: return
    val spec = s.spec
    val c = Salt.colors
    val ready = st.link == LinkState.READY
    val j = s.judgement
    FlowScaffold(
        header = { StepHeader(0, 0, close = true, onNav = { if (!s.measuring) biz.closeSession() }, title = "${spec.name} 염도 QC") },
        bottom = {
            when {
                s.done != null -> {
                    PrimaryButton("${spec.name} 한 그릇 더 재기", { biz.startSession(spec.id, vm) })
                    SecondaryButton("측정 홈으로", biz::closeSession, Modifier.fillMaxWidth())
                }
                s.measuring -> PrimaryButton("재는 중…", {}, loading = true)
                j == null -> {
                    if (ready) PrimaryButton("측정 시작", { biz.measure(vm) })
                    else PrimaryButton("염도계 연결하러 가기", openDevice)
                }
                j.verdict == Verdict.PASS -> PrimaryButton("기록하고 본사로 보내기", { biz.finish() })
                j.verdict == Verdict.CAUTION -> {
                    PrimaryButton("맞췄어요, 다시 재기", { biz.applyFix(vm) }, enabled = ready)
                    SecondaryButton("이대로 내가고 기록", { biz.finish() }, Modifier.fillMaxWidth())
                }
                else -> {
                    PrimaryButton("맞췄어요, 다시 재기", { biz.applyFix(vm) }, enabled = ready)
                    LinkButton("내가지 않고 폐기로 기록", { biz.finish(discard = true) }, Modifier.align(Alignment.CenterHorizontally), color = c.high)
                }
            }
        },
    ) {
        when {
            s.done != null -> DoneView(s, s.done)
            s.measuring -> MeasuringView(s)
            j == null -> ReadyView(spec, ready, vm)
            else -> ResultView(s, ready, vm)
        }
    }
}

@Composable
private fun SpecStrip(spec: MenuSpec) {
    val c = Salt.colors
    RowGroup {
        ListRow("본사 기준", value = "${QcRules.pct(spec.targetPct)}  (적합 ${QcRules.range(spec)})", valueColor = c.primary)
        ListRow("그릇", value = "${spec.bowl} · 국물 ${spec.brothMl.toInt()} mL", divider = false)
    }
}

@Composable
private fun ReadyView(spec: MenuSpec, ready: Boolean, vm: MeterViewModel) {
    val c = Salt.colors
    Text("한 그릇을 재 볼게요", style = MaterialTheme.typography.headlineMedium)
    SpecStrip(spec)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.primarySoft).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BowlGlyph(c.primary, 32.dp)
        Column(Modifier.weight(1f)) {
            Text("국물 양은 재지 않아요", style = MaterialTheme.typography.titleSmall, color = c.primary)
            Text("본사 전용 그릇이라 표시선까지 담으면 국물이 ${spec.brothMl.toInt()} mL로 정해져 있어요. 보정량도 이 양으로 계산해요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
    SaltCard {
        listOf(
            "표시선까지 담고 국자로 한 번 저어요",
            "봉 끝 3개를 1cm 이상 잠가요 (그릇 바닥·벽에 닿지 않게)",
            "측정 시작을 누르고 4초 동안 움직이지 마세요",
        ).forEachIndexed { i, t ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(c.surfaceMuted), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
                Text(t, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (!ready) {
        SaltCard(color = c.warnSoft) {
            Text("염도계가 연결되지 않았어요", style = MaterialTheme.typography.titleSmall, color = c.warn)
            Text("기기 전원을 확인하고 연결해 주세요. 기기 버튼으로 잰 값은 연결된 뒤에 들어와요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
            VirtualMeterLink(vm)
        }
    }
}

@Composable
private fun MeasuringView(s: QcSession) {
    val c = Salt.colors
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(s.measureStartedAt) {
        while (true) { now = System.currentTimeMillis(); delay(100) }
    }
    val elapsed = (now - s.measureStartedAt).coerceAtLeast(0)
    val left = ((5_000 - elapsed) / 1000.0).coerceAtLeast(0.0)
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        ProgressRing((elapsed / 5_000f).coerceAtMost(0.97f), if (left > 0) "${kotlin.math.ceil(left).toInt()}" else "…", "초")
    }
    Text(if (s.measurements.isEmpty()) "재는 중이에요" else "${s.measurements.size + 1}번째로 재는 중이에요", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text("봉을 움직이지 말고 그대로 잡아 주세요.", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, color = c.ink2, textAlign = TextAlign.Center)
}

private fun verdictLine(v: Verdict, low: Boolean): Pair<String, String> = when (v) {
    Verdict.PASS -> "기준 간이에요" to "그대로 내가세요."
    Verdict.CAUTION -> (if (low) "기준보다 조금 싱거워요" else "기준보다 조금 짜요") to "내가도 되지만, 맞추면 본사 기준과 같아져요."
    Verdict.FAIL -> (if (low) "기준보다 싱거워요" else "기준보다 짜요") to "이대로 내가면 안 돼요. 맞춘 뒤 다시 재 주세요."
}

@Composable
private fun ResultView(s: QcSession, ready: Boolean, vm: MeterViewModel) {
    val c = Salt.colors
    val j = s.judgement ?: return
    val spec = s.spec
    val (title, body) = verdictLine(j.verdict, j.low)
    SaltCard(color = verdictSoft(j.verdict, c), radius = 24.dp, padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(c.surface, 48.dp) { if (j.verdict == Verdict.PASS) CheckGlyph(c.ok, 36.dp) else WarningGlyph(verdictColor(j.verdict, c)) }
            Column(Modifier.weight(1f)) {
                Text(j.verdict.label, style = MaterialTheme.typography.labelLarge, color = verdictColor(j.verdict, c))
                Text(title, style = MaterialTheme.typography.headlineSmall)
            }
        }
        Text(body, style = MaterialTheme.typography.bodyLarge, color = c.ink2)
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(QcRules.pct(j.pct), style = MaterialTheme.typography.displayMedium, color = verdictColor(j.verdict, c))
        Text(
            if (j.verdict == Verdict.PASS && kotlin.math.abs(j.deltaPct) < 0.005) "기준과 같음"
            else "기준보다 ${QcRules.pp(j.deltaPct)} ${if (j.low) "낮음" else "높음"}",
            Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium, color = c.ink2,
        )
    }
    QcGauge(j.pct, spec)
    val fix = j.fix
    if (fix != null) {
        SaltCard {
            Text("이렇게 맞춰 주세요", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.ink2)
            Text(QcRules.fixTitle(fix), style = MaterialTheme.typography.titleLarge)
            Text(QcRules.fixDetail(fix), style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            Text("${spec.bowl} 국물 ${spec.brothMl.toInt()} mL 기준으로 계산했어요.", style = MaterialTheme.typography.bodySmall, color = c.ink3)
        }
    }
    if (s.measurements.size > 1) {
        Text(
            "측정 " + s.measurements.mapIndexed { i, p -> "${i + 1}차 ${QcRules.pct(p)}" }.joinToString(" → "),
            style = MaterialTheme.typography.bodySmall, color = c.ink2,
        )
    }
    if (s.measurements.size >= 3 && j.verdict == Verdict.FAIL) {
        SaltCard(color = c.surfaceMuted) {
            Text("계속 벗어나면 육수 통을 확인하세요", style = MaterialTheme.typography.titleSmall)
            Text("한 그릇만이 아니라 육수 통 희석 비율이 기준과 다를 수 있어요. 본사 레시피 카드의 희석 비율을 확인해 주세요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
    if (!ready) Text("염도계 연결이 끊겼어요. 다시 연결되면 이어서 잴 수 있어요.", style = MaterialTheme.typography.bodySmall, color = c.high)
}

@Composable
private fun DoneView(s: QcSession, rec: QcRecord) {
    val c = Salt.colors
    val v = Verdict.valueOf(rec.verdict)
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(if (rec.discarded) c.highSoft else c.okSoft), contentAlignment = Alignment.Center) {
            if (rec.discarded) WarningGlyph(c.high) else CheckGlyph(c.ok, 52.dp)
        }
    }
    Text(if (rec.discarded) "폐기로 기록했어요" else "기록했어요", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (!rec.synced) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = c.ink3)
            Spacer(Modifier.size(8.dp))
            Text("본사로 보내는 중…", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
        } else {
            StatusDot(c.ok)
            Spacer(Modifier.size(8.dp))
            Text("본사로 보냈어요 · ${hhmm(rec.time)}", style = MaterialTheme.typography.bodyMedium, color = c.ok)
        }
    }
    RowGroup {
        ListRow("메뉴", value = s.spec.name)
        ListRow("최종 염도", value = QcRules.pct(rec.finalPct), valueColor = verdictColor(v, c))
        ListRow("판정", value = v.label + if (rec.firstVerdict != rec.verdict) " (처음 ${Verdict.valueOf(rec.firstVerdict).label})" else "", valueColor = verdictColor(v, c))
        ListRow("측정", value = "${rec.measurements.size}번")
        ListRow("보정", value = if (rec.fixes.isEmpty()) "없음" else rec.fixes.joinToString(", "))
        ListRow("처리", value = if (rec.discarded) "폐기" else "서빙", divider = false)
    }
}

// ---------------------------------------------------------------- today (오늘 기록)

@Composable
fun TodayScreen(bs: BizState, modifier: Modifier) {
    val c = Salt.colors
    val today = bs.today
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("오늘 기록", style = MaterialTheme.typography.headlineSmall)
        Text("${Brand.NAME} ${bs.store?.name ?: ""} · 모든 기록은 본사로 자동 전송돼요", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("${today.size}건", "측정", Modifier.weight(1f))
            StatTile("${today.count { it.verdict == "PASS" }}건", "적합", Modifier.weight(1f), color = c.ok)
            StatTile("${today.count { it.verdict != "PASS" }}건", "주의·부적합", Modifier.weight(1f), color = if (today.any { it.verdict == "FAIL" }) c.high else c.ink)
        }
        if (today.isEmpty()) {
            SaltCard { Text("오늘은 아직 잰 그릇이 없어요. 측정 탭에서 메뉴를 골라 한 그릇을 재 보세요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2) }
            return@Column
        }
        SectionLabel("메뉴별")
        RowGroup {
            val byMenu = today.groupBy { it.menuId }
            byMenu.entries.forEachIndexed { i, (id, list) ->
                val m = Brand.menu(id)
                val avg = list.map { it.finalPct }.average()
                val pass = list.count { it.verdict == "PASS" } * 100 / list.size
                ListRow(
                    m.name,
                    subtitle = "${list.size}건 · 평균 ${QcRules.pct(avg)} (기준 ${QcRules.pct(m.targetPct)})",
                    value = "적합 $pass%",
                    valueColor = if (pass >= 90) c.ok else c.warn,
                    divider = i < byMenu.size - 1,
                )
            }
        }
        SectionLabel("측정 순서")
        RowGroup {
            today.forEachIndexed { i, r ->
                val v = Verdict.valueOf(r.verdict)
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(hhmm(r.time), style = MaterialTheme.typography.titleSmall, color = c.ink2)
                        Column(Modifier.weight(1f)) {
                            Text(Brand.menu(r.menuId).name + if (r.discarded) " · 폐기" else "", style = MaterialTheme.typography.titleSmall)
                            Text(
                                r.measurements.joinToString(" → ") { QcRules.pct(it) } + if (r.fixes.isNotEmpty()) " · ${r.fixes.joinToString()}" else "",
                                style = MaterialTheme.typography.bodySmall, color = c.ink2,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            VerdictPill(v)
                            Text(if (r.synced) "전송됨" else "전송 중", style = MaterialTheme.typography.labelSmall, color = if (r.synced) c.ink3 else c.warn)
                        }
                    }
                    if (i < today.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(c.line))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- settings (기기·매장)

@Composable
fun StoreSettingsScreen(st: MeterUiState, bs: BizState, biz: BizViewModel, modifier: Modifier, push: (String) -> Unit) {
    val c = Salt.colors
    val ready = st.link == LinkState.READY
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("기기·매장", style = MaterialTheme.typography.headlineSmall)
        SectionLabel("매장")
        RowGroup {
            ListRow("매장", value = bs.store?.let { "${Brand.NAME} ${it.name}" } ?: "—")
            ListRow("매장 코드", value = bs.store?.code ?: "—")
            ListRow("본사 기준표", subtitle = Brand.RECIPE_DEPLOYED, value = Brand.RECIPE_VERSION, chevron = true, divider = false, onClick = { push("specs") })
        }
        SectionLabel("염도계")
        RowGroup {
            ListRow("염도계", subtitle = st.deviceName ?: st.prefs.lastDeviceName, value = if (ready) "연결됨" else "연결 안 됨", valueColor = if (ready) c.ok else c.ink2, chevron = true, divider = false, onClick = { push("device") })
        }
        SectionLabel("도움말")
        RowGroup {
            ListRow("사용법", chevron = true, onClick = { push("help") })
            ListRow("앱 정보", value = "${Brand.APP} 1.0.0 (데모)", divider = false)
        }
        SaltCard(color = c.surfaceMuted) {
            Text("이 앱은 개인 설정을 저장하지 않아요", style = MaterialTheme.typography.titleSmall)
            Text("사용자별 입맛 학습이나 그릇 등록 없이, 본사 기준표와 매장 코드만으로 동작해요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
        LinkButton("매장 다시 선택", biz::resetSetup)
        LinkButton("오늘 기록 지우기 (데모용)", biz::clearRecords, color = c.high)
    }
}

