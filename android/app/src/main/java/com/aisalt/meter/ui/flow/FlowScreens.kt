package com.aisalt.meter.ui.flow

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aisalt.meter.analysis.GuideKind
import com.aisalt.meter.ble.LinkState
import com.aisalt.meter.data.FlowStep
import com.aisalt.meter.data.FlowUi
import com.aisalt.meter.data.MeterUiState
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.data.Taste
import com.aisalt.meter.data.Wording
import com.aisalt.meter.ui.PotGlyph
import com.aisalt.meter.ui.ProbeGlyph
import com.aisalt.meter.ui.kit.CheckGlyph
import com.aisalt.meter.ui.kit.ChoiceChip
import com.aisalt.meter.ui.kit.ChoiceTile
import com.aisalt.meter.ui.kit.FlowScaffold
import com.aisalt.meter.ui.kit.IconTile
import com.aisalt.meter.ui.kit.LinkButton
import com.aisalt.meter.ui.kit.ListRow
import com.aisalt.meter.ui.kit.PrimaryButton
import com.aisalt.meter.ui.kit.ProgressRing
import com.aisalt.meter.ui.kit.RowGroup
import com.aisalt.meter.ui.kit.SaltCard
import com.aisalt.meter.ui.kit.SaltGauge
import com.aisalt.meter.ui.kit.SecondaryButton
import com.aisalt.meter.ui.kit.StepHeader
import com.aisalt.meter.ui.theme.Salt
import com.aisalt.meter.ui.theme.tasteColor
import com.aisalt.meter.ui.theme.tasteSoft
import java.util.Locale

@Composable
fun FlowHost(st: MeterUiState, vm: MeterViewModel, onOpenPot: () -> Unit) {
    val f = st.flow ?: return
    BackHandler {
        when (f.step) {
            FlowStep.FOOD, FlowStep.DONE -> vm.flowClose()
            FlowStep.VOLUME -> vm.flowGoTo(FlowStep.FOOD)
            FlowStep.MEASURE -> when {
                f.measuring -> Unit
                f.quick -> vm.flowClose()
                else -> vm.flowGoTo(if (f.measurements > 0) FlowStep.RESULT else FlowStep.VOLUME)
            }
            FlowStep.RESULT -> vm.flowClose()
        }
    }
    when (f.step) {
        FlowStep.FOOD -> FoodStep(st, f, vm, onOpenPot)
        FlowStep.VOLUME -> VolumeStep(st, f, vm, onOpenPot)
        FlowStep.MEASURE -> MeasureStep(st, f, vm)
        FlowStep.RESULT -> ResultStep(st, f, vm)
        FlowStep.DONE -> DoneStep(st, f, vm)
    }
}

// ---------------------------------------------------------------- ① food & target

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoodStep(st: MeterUiState, f: FlowUi, vm: MeterViewModel, onOpenPot: () -> Unit) {
    val c = Salt.colors
    var custom by remember { mutableStateOf(false) }
    val foods = (Wording.foods + st.history.map { it.food }).distinct().let { if (f.food in it) it else listOf(f.food) + it }
    val mine = vm.myTargetFor(f.food)
    FlowScaffold(
        header = { StepHeader(1, 4, close = true, onNav = vm::flowClose) },
        bottom = { PrimaryButton("다음 · 국물 양 재기", vm::flowStartVolume, enabled = st.link == LinkState.READY) },
    ) {
        Text("무엇을 만들고 있나요?", style = MaterialTheme.typography.headlineMedium)
        Text("음식마다 입맛을 기억해서 다음엔 더 정확해져요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            foods.forEach { food -> ChoiceChip(food, food == f.food, { vm.flowChooseFood(food) }) }
            ChoiceChip("+ 직접 입력", false, { custom = true }, dashed = true)
        }
        Text("간은 어떻게 할까요?", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tiles = Wording.presets.map { p ->
                if (p.label == "보통" && mine != null) com.aisalt.meter.data.TargetPreset("내 입맛", mine) else p
            }
            tiles.forEach { p ->
                ChoiceTile(p.label, Wording.pct(p.pct, if (p.label == "내 입맛") 2 else 1), kotlin.math.abs(f.targetPct - p.pct) < 0.005, { vm.flowChooseTarget(p.pct) }, Modifier.weight(1f))
            }
        }
        Text(
            if (mine != null) "“내 입맛”은 지난 ${f.food}을(를) 완성한 간이에요." else "처음 만드는 음식이면 “보통 0.8%”가 나와요. 다음부터는 내 입맛을 기억해요.",
            style = MaterialTheme.typography.bodySmall, color = c.ink2,
        )
        Text("어떤 냄비인가요?", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
        PotPicker(st, vm, onOpenPot)
        if (st.link != LinkState.READY) DisconnectedNote(st)
    }
    if (custom) {
        TextInputDialog("음식 이름", "예: 육개장", KeyboardType.Text, onDismiss = { custom = false }) { name ->
            custom = false
            vm.flowChooseFood(name)
        }
    }
}

@Composable
private fun PotPicker(st: MeterUiState, vm: MeterViewModel, onOpenPot: () -> Unit) {
    val c = Salt.colors
    var open by remember { mutableStateOf(false) }
    val active = st.profiles.firstOrNull { it.name == st.activeProfile }
    val title = active?.name ?: "치수로 입력한 냄비"
    val sub = if (active != null) "물로 등록 · 최대 ${Wording.ml(active.points.maxOfOrNull { it.volumeMl } ?: 0.0)}"
    else "지름 ${st.settings.dimAMm.toInt()} mm · 깊이 ${st.settings.depthMm.toInt()} mm"
    SaltCard(onClick = { open = true }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(c.primarySoft) { PotGlyph(c.primary) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = c.ink2)
            }
            Text("바꾸기", style = MaterialTheme.typography.titleSmall, color = c.primary)
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("냄비 고르기") },
            text = {
                RowGroup {
                    st.profiles.forEach { p ->
                        ListRow(p.name, "물로 등록", if (p.name == st.activeProfile) "사용 중" else null, valueColor = c.primary, onClick = { vm.setActiveProfile(p.name); open = false })
                    }
                    ListRow("치수로 입력한 냄비", "지름 ${st.settings.dimAMm.toInt()} mm", if (st.activeProfile == null) "사용 중" else null, valueColor = c.primary, divider = false, onClick = { vm.setActiveProfile(null); open = false })
                }
            },
            confirmButton = { TextButton(onClick = { open = false; onOpenPot() }) { Text("냄비 등록 · 관리") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("닫기") } },
            containerColor = c.ground,
        )
    }
}

@Composable
private fun DisconnectedNote(st: MeterUiState) {
    val c = Salt.colors
    SaltCard(color = c.warnSoft) {
        Text(if (st.reconnecting || st.link == LinkState.CONNECTING) "염도계에 다시 연결하는 중이에요…" else "염도계와 연결이 끊겼어요. 기기 전원을 확인해 주세요.", style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------------------------------------------------------- ② broth volume

@Composable
private fun VolumeStep(st: MeterUiState, f: FlowUi, vm: MeterViewModel, onOpenPot: () -> Unit) {
    val c = Salt.colors
    var manual by remember { mutableStateOf(false) }
    val plan = st.analysis?.plan
    val brothMl = f.manualBrothMl ?: plan?.final?.valueMl ?: st.analysis?.estimate?.brothMl
    val scanning = f.volumeRequested || (f.volumeScanned && st.analyzing && brothMl == null)
    val have = (f.volumeScanned || f.manualBrothMl != null) && brothMl != null
    val failed = f.volumeScanned && !scanning && brothMl == null && f.manualBrothMl == null
    FlowScaffold(
        header = { StepHeader(2, 4, close = false, onNav = { vm.flowGoTo(FlowStep.FOOD) }) },
        bottom = {
            when {
                have -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("다시 재기", vm::flowScanVolume, Modifier.weight(1f), enabled = st.link == LinkState.READY)
                        SecondaryButton("양 직접 입력", { manual = true }, Modifier.weight(1f))
                    }
                    PrimaryButton("맞아요 · 염도 재기", { vm.flowConfirmVolume() })
                }
                failed -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("다시 재기", vm::flowScanVolume, Modifier.weight(1f), enabled = st.link == LinkState.READY)
                        SecondaryButton("양 직접 입력", { manual = true }, Modifier.weight(1f))
                    }
                    PrimaryButton("양 모름 · 1 L 기준으로 안내", { vm.flowConfirmVolume(skip = true) })
                }
                else -> {
                    PrimaryButton(if (scanning) "재는 중…" else "국물 양 재기", vm::flowScanVolume, enabled = st.link == LinkState.READY, loading = scanning)
                    LinkButton("양을 알아요 · 직접 입력", { manual = true }, Modifier.align(Alignment.CenterHorizontally))
                }
            }
        },
    ) {
        when {
            have -> {
                Text("국물이 ${Wording.approxLiters(brothMl!!)} 있어요", style = MaterialTheme.typography.headlineMedium)
                Text(if (f.manualBrothMl != null) "직접 입력한 양으로 계산해요." else "건더기를 빼고 계산했어요. 맞으면 다음으로 넘어가세요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            }
            failed -> {
                Text("국물 양을 계산하지 못했어요", style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (st.activeProfile == null && st.settings.floorMm == null && st.tof?.floorMm == null)
                        "빈 냄비의 깊이를 아직 몰라요. 냄비를 한 번 등록하면 다음부터 양을 잴 수 있어요. 지금은 직접 입력하거나 1 L 기준으로 안내받을 수 있어요."
                    else "국물 표면이 잘 보이지 않았어요. 기기를 냄비 위 15~30cm에서 수평으로 들고 다시 재 보세요.",
                    style = MaterialTheme.typography.bodyMedium, color = c.ink2,
                )
                if (st.activeProfile == null && st.settings.floorMm == null) LinkButton("냄비 등록하러 가기", onOpenPot)
            }
            else -> {
                Text("국물 양을 잴게요", style = MaterialTheme.typography.headlineMedium)
                Text("기기를 냄비 위 20cm 정도에서 수평으로 들고 아래 버튼을 누르세요. 2~3초면 끝나요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
            }
        }
        PhotoBox(st, scanning)
        if (have && f.manualBrothMl == null) {
            RowGroup {
                ListRow("국물", null, "${Wording.approxLiters(brothMl!!)}" + (plan?.final?.let { e -> rangeText(e.valueMl, e.relSigma) } ?: ""), valueColor = c.ink)
                ListRow("건더기", null, plan?.solidsMl?.let { if (it < 25) "거의 없음" else Wording.approxLiters(it) } ?: "—", valueColor = c.ink, divider = false)
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(f.solidsPending, role = Role.Checkbox, onValueChange = vm::flowSetSolidsPending),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(f.solidsPending, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = c.primary))
            Text("건더기를 아직 안 넣었어요 (넣은 뒤 한 번 더 재면 더 정확해요)", style = MaterialTheme.typography.bodyMedium)
        }
        if (st.prefs.expertMode) ExpertLine(volumeExpert(st))
        if (st.link != LinkState.READY) DisconnectedNote(st)
    }
    if (manual) {
        TextInputDialog("국물 양 (mL)", "예: 1200", KeyboardType.Number, onDismiss = { manual = false }) { text ->
            manual = false
            text.toDoubleOrNull()?.let { vm.flowSetManualBroth(it) }
        }
    }
}

private fun rangeText(v: Double, rel: Double): String {
    val lo = v * (1 - rel)
    val hi = v * (1 + rel)
    return if (v >= 1000) String.format(Locale.US, " (%.1f~%.1f)", lo / 1000, hi / 1000) else " (${(lo / 10).toInt() * 10}~${(hi / 10).toInt() * 10})"
}

private fun volumeExpert(st: MeterUiState): String {
    val e = st.analysis?.estimate
    val p = st.analysis?.plan
    return "H ${e?.fillMm?.let { "%.1f".format(it) } ?: "—"} mm · Vtotal ${p?.totalMl?.toInt() ?: "—"} · solids ${p?.solidsSource} ${p?.solidsMl?.toInt() ?: "—"} · α ${st.analysis?.segmentation?.alpha?.let { "%.2f".format(it) } ?: "—"}"
}

@Composable
private fun PhotoBox(st: MeterUiState, scanning: Boolean) {
    val c = Salt.colors
    val img = st.image
    val receiving = st.imageProgress?.let { p -> img?.id != p.id && p.received < p.total }
    Box(
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(24.dp)).background(c.surfaceMuted),
        contentAlignment = Alignment.Center,
    ) {
        if (img != null) {
            Image(img.bitmap.asImageBitmap(), contentDescription = "냄비 사진", Modifier.fillMaxWidth().aspectRatio(4f / 3f), contentScale = ContentScale.Crop)
            val overlay = st.analysis?.overlay
            if (overlay != null) Image(overlay.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(4f / 3f), contentScale = ContentScale.Crop, alpha = 0.55f)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PotGlyph(c.ink3, 56.dp)
                Text("사진이 여기에 나와요", style = MaterialTheme.typography.bodySmall, color = c.ink2)
            }
        }
        if (scanning || receiving == true) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(999.dp)).background(c.ink.copy(alpha = 0.7f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = c.ground)
                Text(if (receiving == true) "사진 받는 중" else "재는 중", style = MaterialTheme.typography.labelMedium, color = c.ground)
            }
        } else if (img != null && st.analysis?.overlay != null) {
            Text(
                "빨간 부분 = 건더기로 본 곳",
                Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(999.dp)).background(c.ink.copy(alpha = 0.65f)).padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = c.ground,
            )
        }
    }
}

// ---------------------------------------------------------------- ③ salinity

@Composable
private fun MeasureStep(st: MeterUiState, f: FlowUi, vm: MeterViewModel) {
    val c = Salt.colors
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(f.measuring, f.measureStartedAt) {
        while (f.measuring) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(100)
        }
    }
    val expectedMs = 5_000f
    val elapsed = (now - f.measureStartedAt).coerceAtLeast(0)
    val remaining = ((expectedMs - elapsed) / 1000f).let { kotlin.math.ceil(it).toInt() }
    val again = f.measurements > 0
    FlowScaffold(
        header = {
            if (f.quick) StepHeader(0, 0, close = true, onNav = vm::flowClose, title = "염도 재기")
            else StepHeader(3, 4, close = false, onNav = { if (!f.measuring) vm.flowGoTo(if (again) FlowStep.RESULT else FlowStep.VOLUME) })
        },
        bottom = {
            if (f.measuring) PrimaryButton("재는 중…", {}, enabled = false)
            else PrimaryButton(if (again) "다시 재기" else "재기", vm::flowMeasure, enabled = st.link == LinkState.READY)
        },
    ) {
        Text(
            when {
                f.measuring -> "염도를 재고 있어요"
                f.pendingAmount != null -> "잘 저은 뒤 봉 끝을 담가 주세요"
                else -> "봉 끝을 국물에 담가 주세요"
            },
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            if (f.measuring) "봉 끝을 담근 채로 움직이지 마세요." else "담근 상태에서 아래 버튼을 누르세요. 기기 버튼으로 재도 돼요.",
            style = MaterialTheme.typography.bodyLarge, color = c.ink2,
        )
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            if (f.measuring) {
                ProgressRing(elapsed / expectedMs, if (remaining > 0) "$remaining" else "…", if (remaining > 0) "초 남았어요" else "거의 다 됐어요")
            } else {
                Box(Modifier.size(232.dp).clip(CircleShape).background(c.primarySoft), contentAlignment = Alignment.Center) {
                    ProbeGlyph(c.primary, 96.dp)
                }
            }
        }
        SaltCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconTile(c.primarySoft, 56.dp) { ProbeGlyph(c.primary, 32.dp) }
                Text("봉 끝 1cm 이상 잠기게 · 냄비 바닥·벽에 닿지 않게 · 끝나면 “삐삐” 소리가 나요", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
        }
        f.pendingAmount?.let { a ->
            val salt = f.pendingKind == "SALT"
            Text(
                "넣은 양: ${if (salt) "소금 ${Wording.grams(a)}" else "물 ${Wording.ml(a)}"} — 이 값으로 국물 양을 더 정확히 맞춰요.",
                style = MaterialTheme.typography.bodySmall, color = c.ink2,
            )
        }
        if (st.link != LinkState.READY) DisconnectedNote(st)
    }
}

// ---------------------------------------------------------------- ④ result & guidance

@Composable
private fun ResultStep(st: MeterUiState, f: FlowUi, vm: MeterViewModel) {
    val c = Salt.colors
    val s = st.salinity
    val pct = s?.pct
    var otherAmount by remember { mutableStateOf(false) }
    var saveAs by remember { mutableStateOf(false) }
    if (pct == null) {
        // Should not happen (problems are shown as a sheet), but keep a way forward.
        MeasureStep(st, f.copy(step = FlowStep.MEASURE), vm)
        return
    }
    val taste = Wording.taste(pct, f.targetPct)
    val guide = st.guide
    val step = st.stepAmount
    val onTarget = guide.kind == GuideKind.ON_TARGET
    FlowScaffold(
        header = {
            if (f.quick) StepHeader(0, 0, close = true, onNav = vm::flowClose, title = "지금 간")
            else StepHeader(4, 4, close = true, onNav = vm::flowClose)
        },
        bottom = {
            when {
                f.quick -> {
                    SecondaryButton("먹은 음식으로 기록", { saveAs = true }, Modifier.fillMaxWidth())
                    PrimaryButton("간 맞추기로 이어가기", { vm.quickToFull() })
                    LinkButton("닫기", vm::flowClose, Modifier.align(Alignment.CenterHorizontally))
                }
                onTarget -> PrimaryButton("완성", vm::flowFinish)
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        if (guide.kind == GuideKind.ADD_SALT || guide.kind == GuideKind.ADD_WATER) LinkButton("넣은 양이 달라요", { otherAmount = true })
                        LinkButton("이대로 끝내기", vm::flowFinish, color = c.ink2)
                    }
                    PrimaryButton("넣고 저었어요 · 다시 재기", { vm.flowAdded() })
                }
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.tasteSoft(taste)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(if (f.quick) "지금 간" else "${f.food} · ${f.measurements}번째 측정", style = MaterialTheme.typography.titleSmall, color = c.tasteColor(taste))
            Text(taste.label, style = MaterialTheme.typography.headlineLarge, color = c.tasteColor(taste))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Wording.pct(pct), style = MaterialTheme.typography.displayMedium)
                Text("목표 ${Wording.pct(f.targetPct)}", Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            }
            Spacer(Modifier.height(8.dp))
            SaltGauge(pct, f.targetPct)
            if (s.span == "BELOW_REFERENCE_SPAN") Text("0.5%보다 싱거우면 값이 덜 정확해요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
        if (s.unstable) {
            SaltCard(color = c.warnSoft) { Text(Wording.unstableHint(), style = MaterialTheme.typography.bodyMedium) }
        }
        if (!f.quick) {
            if (onTarget) {
                SaltCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IconTile(c.okSoft, 64.dp) { CheckGlyph(c.ok, 40.dp) }
                        Column(Modifier.weight(1f)) {
                            Text("더 넣을 필요 없어요", style = MaterialTheme.typography.titleLarge)
                            Text("“완성”을 누르면 오늘 간을 기억해요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                    }
                }
            } else {
                SaltCard(radius = 24.dp, padding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        IconTile(if (guide.kind == GuideKind.ADD_SALT) c.warnSoft else c.lowSoft, 64.dp) {
                            if (guide.kind == GuideKind.ADD_SALT) PotGlyph(c.warn, 36.dp) else ProbeGlyph(c.low, 36.dp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("지금 넣을 양", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                            Text(Wording.instruction(guide, step, st.prefs.gramsPerTsp), style = MaterialTheme.typography.headlineSmall)
                            Text(Wording.instructionDetail(guide, step, st.prefs.saltName), style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                    }
                }
                val full = guide.amount
                if (full != null && step != null && step < full * 0.98) {
                    val unit = if (guide.kind == GuideKind.ADD_SALT) Wording.grams(full) else Wording.ml(full)
                    Text("계산상 필요한 양은 ${unit}이에요. 처음엔 넘치지 않게 조금 덜 넣고, 다시 재서 정확히 맞춰요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
                if (guide.perLiter) Text("국물 양을 몰라 1 L 기준으로 안내해요. 국물이 2 L면 두 배로 넣으세요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                if (st.session.adviseManual) {
                    SaltCard(color = c.warnSoft) { Text("여러 번 조정했어요. 맛을 보고 직접 조절하거나 “이대로 끝내기”를 눌러 주세요.", style = MaterialTheme.typography.bodyMedium) }
                }
            }
            if (f.solidsPending && st.cook.waitingForAfter) {
                SecondaryButton("건더기 넣었어요 · 양 다시 계산", vm::flowSolidsAdded, Modifier.fillMaxWidth())
            }
        }
        if (st.prefs.expertMode) {
            ExpertLine(
                "index ${s.index?.let { "%.3f".format(it) } ?: "—"} · ${s.tempC?.let { "%.1f".format(it) } ?: "—"}°C · ${s.span ?: ""} · " +
                    "broth ${st.analysis?.plan?.final?.valueMl?.toInt() ?: "—"} mL · ${st.analysis?.plan?.final?.source ?: ""}",
            )
        }
    }
    if (saveAs) {
        TextInputDialog("무슨 음식이었나요?", "예: 회사 식당 된장국", KeyboardType.Text, onDismiss = { saveAs = false }) { name ->
            saveAs = false
            vm.flowQuickSave(name)
        }
    }
    if (otherAmount) {
        val salt = guide.kind == GuideKind.ADD_SALT
        TextInputDialog(if (salt) "실제로 넣은 소금 (g)" else "실제로 넣은 물 (mL)", if (salt) "예: 3" else "예: 150", KeyboardType.Decimal, onDismiss = { otherAmount = false }) { text ->
            otherAmount = false
            text.replace(',', '.').toDoubleOrNull()?.let { vm.flowAdded(it) }
        }
    }
}

// ---------------------------------------------------------------- done

@Composable
private fun DoneStep(st: MeterUiState, f: FlowUi, vm: MeterViewModel) {
    val c = Salt.colors
    val r = f.savedRecord
    val pct = r?.finalPct
    val taste = pct?.let { Wording.taste(it, f.targetPct) }
    FlowScaffold(
        header = { Spacer(Modifier.height(40.dp)) },
        bottom = { PrimaryButton("홈으로", vm::flowClose) },
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(112.dp).clip(CircleShape).background(c.okSoft), contentAlignment = Alignment.Center) { CheckGlyph(c.ok, 64.dp) }
        }
        Text(if (taste == Taste.JUST_RIGHT && !f.quick) "딱 좋아요!" else "기록했어요", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Text(
            if (f.quick) "${f.food}의 염도를 ‘내 염도’에 남겼어요." else "${f.food} 간을 기억해서 다음엔 더 정확하게 안내할게요.",
            Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, color = c.ink2, textAlign = TextAlign.Center,
        )
        RowGroup {
            ListRow("최종 간", null, Wording.pct(pct), valueColor = taste?.let { c.tasteColor(it) } ?: c.ink)
            if (f.saltAddedG > 0) ListRow("넣은 소금", null, "${Wording.grams(f.saltAddedG)} (${Wording.spoons(f.saltAddedG, st.prefs.gramsPerTsp)})", valueColor = c.ink)
            if (f.waterAddedMl > 0) ListRow("넣은 물", null, Wording.ml(f.waterAddedMl), valueColor = c.ink)
            r?.brothMl?.let { ListRow("국물", null, Wording.approxLiters(it), valueColor = c.ink) }
            ListRow("측정", null, "${f.measurements}번 · ${(r?.durationMs ?: 0) / 60_000}분 ${((r?.durationMs ?: 0) / 1000) % 60}초", valueColor = c.ink, divider = false)
        }
        if (st.users.isNotEmpty()) {
            Text("누가 드시나요?", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            EatersPicker(st, f.eaters) { vm.flowSetEaters(it) }
            Text("고른 사람의 ‘내 염도’에 이 음식이 기록돼요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
        Text("오늘 간 어땠어요?", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(-1 to "싱거웠어요", 0 to "딱 좋았어요", 1 to "짰어요").forEach { (v, label) ->
                ChoiceTile(label, "", r?.rating == v, { vm.flowRate(v) }, Modifier.weight(1f))
            }
        }
        Text("고르면 다음부터 목표 간을 조금씩 옮겨 드려요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EatersPicker(st: MeterUiState, selected: List<String>, onChange: (List<String>) -> Unit) {
    val c = Salt.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        st.users.forEach { u ->
            val on = u.id in selected
            Row(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                    .background(if (on) c.primarySoft else c.surface)
                    .border(if (on) 2.dp else 1.dp, if (on) c.primary else c.line, RoundedCornerShape(24.dp))
                    .toggleable(on, role = Role.Checkbox) { checked -> onChange(if (checked) selected + u.id else selected - u.id) }
                    .padding(start = 6.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                com.aisalt.meter.ui.Avatar(u, 34.dp)
                Text(u.name, style = MaterialTheme.typography.bodyLarge, color = if (on) c.primary else c.ink)
            }
        }
    }
}

// ---------------------------------------------------------------- shared bits

@Composable
fun ExpertLine(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Salt.colors.surfaceMuted).padding(10.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = Salt.colors.ink2,
    )
}

@Composable
fun TextInputDialog(title: String, hint: String, keyboard: KeyboardType, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(text, { text = it }, placeholder = { Text(hint) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = keyboard))
        },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onDone(text.trim()) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
