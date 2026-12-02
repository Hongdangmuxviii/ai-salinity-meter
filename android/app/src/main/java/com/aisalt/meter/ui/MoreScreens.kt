package com.aisalt.meter.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aisalt.meter.ble.LinkState
import com.aisalt.meter.data.Capture
import com.aisalt.meter.data.ContainerShape
import com.aisalt.meter.data.MeterUiState
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.data.UserStore
import com.aisalt.meter.data.Wording
import com.aisalt.meter.ui.kit.ChoiceChip
import com.aisalt.meter.ui.kit.ChoiceTile
import com.aisalt.meter.ui.kit.FlowScaffold
import com.aisalt.meter.ui.kit.LinkButton
import com.aisalt.meter.ui.kit.ListRow
import com.aisalt.meter.ui.kit.Pill
import com.aisalt.meter.ui.kit.PrimaryButton
import com.aisalt.meter.ui.kit.RowGroup
import com.aisalt.meter.ui.kit.SaltCard
import com.aisalt.meter.ui.kit.SectionLabel
import com.aisalt.meter.ui.kit.SecondaryButton
import com.aisalt.meter.ui.kit.Segmented
import com.aisalt.meter.ui.kit.Stepper
import com.aisalt.meter.ui.kit.StepHeader
import com.aisalt.meter.ui.kit.SwitchRow
import com.aisalt.meter.ui.theme.Salt
import com.aisalt.meter.ui.theme.tasteColor
import com.aisalt.meter.ui.theme.tasteSoft
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- history tab

@Composable
fun HistoryScreen(st: MeterUiState, modifier: Modifier) {
    val c = Salt.colors
    var mode by remember { mutableIntStateOf(0) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenTitle("기록")
        if (st.history.isEmpty()) {
            SaltCard { Text("아직 기록이 없어요. 간 맞추기를 마치면 음식별로 쌓이고, 다음부터 내 입맛대로 안내해요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2) }
            return@Column
        }
        Segmented(listOf("음식별", "날짜별"), mode) { mode = it }
        if (mode == 0) {
            UserStore.stats(st.history).forEach { s ->
                SaltCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.food, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        Text("${s.count}번 · ${whenText(s.lastEpochMs)}", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatBox("내 입맛", s.myTargetPct?.let { Wording.pct(it) } ?: "—", Modifier.weight(1f))
                        StatBox(
                            if (s.avgWaterMl != null && s.avgSaltG == null) "평균 물" else "평균 소금",
                            s.avgSaltG?.let { Wording.grams(it) } ?: s.avgWaterMl?.let { Wording.ml(it) } ?: "—",
                            Modifier.weight(1f),
                        )
                        val learned = (st.cook.correction?.takeIf { it.food == s.food }?.count ?: st.history.count { it.food == s.food && !it.measureOnly }) >= 3
                        StatBox("양 계산", if (learned) "익숙함" else "배우는 중", Modifier.weight(1f), highlight = learned)
                    }
                }
            }
        } else {
            RowGroup {
                st.history.forEachIndexed { i, r -> RecordRow(r, divider = i < st.history.lastIndex) }
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier, highlight: Boolean = false) {
    val c = Salt.colors
    SaltCard(modifier, color = if (highlight) c.okSoft else c.ground, padding = 12.dp, radius = 14.dp) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = if (highlight) c.ok else c.ink2)
        Text(value, style = MaterialTheme.typography.titleMedium, color = if (highlight) c.ok else c.ink)
    }
}

// ---------------------------------------------------------------- settings tab

@Composable
fun SettingsScreen(st: MeterUiState, vm: MeterViewModel, modifier: Modifier, push: (String) -> Unit) {
    val c = Salt.colors
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenTitle("설정")
        SectionLabel("사람")
        RowGroup {
            st.users.forEach { u ->
                ListRow(
                    u.name + if (u.id == st.activeUser?.id) "  (지금 사용 중)" else "",
                    tasteName(u.defaultTargetPct),
                    onClick = { push("profileEdit:${u.id}") }, chevron = true,
                ) { Avatar(u, 32.dp) }
            }
            ListRow("+ 사람 추가", titleColor = c.primary, onClick = { push("profileNew") })
            SwitchRow("앱을 열 때 누가 쓰는지 묻기", "두 명 이상일 때만 물어봐요", st.prefs.askUserOnLaunch, vm::setAskUserOnLaunch, divider = false)
        }
        SectionLabel("간")
        RowGroup {
            ListRow("${st.activeUser?.name ?: "나"}님의 평소 입맛", value = presetLabel(st.activeUser?.defaultTargetPct ?: st.prefs.defaultTargetPct), onClick = { push("taste") }, chevron = true)
            ListRow("소금 종류", value = "${st.prefs.saltName} · 1작은술 ${Wording.grams(st.prefs.gramsPerTsp)}", onClick = { push("taste") }, chevron = true, divider = false)
        }
        SectionLabel("내 냄비")
        RowGroup {
            st.profiles.forEach { p ->
                ListRow(p.name, value = "물로 등록 · ${Wording.ml(p.points.maxOfOrNull { it.volumeMl } ?: 0.0)}", onClick = { push("pots") }, chevron = true)
            }
            ListRow("치수로 입력한 냄비", value = "지름 ${st.settings.dimAMm.toInt()} mm", onClick = { push("potDims") }, chevron = true)
            ListRow("+ 냄비 등록", titleColor = c.primary, onClick = { push("potRegister") }, divider = false)
        }
        SectionLabel("기기")
        RowGroup {
            val name = (st.prefs.lastDeviceName ?: st.deviceName.takeIf { st.link == LinkState.READY })?.let { "내 염도계 (${Wording.deviceSuffix(it) ?: it})" } ?: "연결된 기기 없음"
            ListRow(
                name,
                value = when (st.link) { LinkState.READY -> "연결됨"; LinkState.CONNECTING -> "연결 중"; else -> "끊김" },
                valueColor = if (st.link == LinkState.READY) c.ok else c.ink2,
                onClick = { push("device") }, chevron = true, divider = false,
            )
        }
        SectionLabel("앱")
        RowGroup {
            ListRow("사용법", onClick = { push("help") }, chevron = true)
            ListRow("앱 정보 · 오픈소스 라이선스", value = APP_VERSION, onClick = { push("about") }, chevron = true)
            SwitchRow("전문가 모드", "보정값 · 원시 데이터 · 로그 (개발·실험용)", st.prefs.expertMode, vm::setExpertMode, divider = st.prefs.expertMode)
            if (st.prefs.expertMode) ListRow("전문가 메뉴 열기", titleColor = c.primary, onClick = { push("expert") }, chevron = true, divider = false)
        }
    }
}

const val APP_VERSION = "0.4.1"

private fun presetLabel(pct: Double): String =
    (Wording.presets.firstOrNull { kotlin.math.abs(it.pct - pct) < 0.005 }?.label ?: "직접") + " " + Wording.pct(pct, 1)

@Composable
fun TasteSettingsScreen(st: MeterUiState, vm: MeterViewModel, pop: () -> Unit) {
    val c = Salt.colors
    SubPage("간 · 소금", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val me = st.activeUser
            val current = me?.defaultTargetPct ?: st.prefs.defaultTargetPct
            Text("${me?.name ?: "나"}님의 평소 입맛", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Wording.presets.forEach { p ->
                    ChoiceTile(p.label, Wording.pct(p.pct, 1), kotlin.math.abs(current - p.pct) < 0.005, {
                        if (me != null) vm.updateUser(me.copy(defaultTargetPct = p.pct)) else vm.updatePrefs { it.copy(defaultTargetPct = p.pct) }
                    }, Modifier.weight(1f))
                }
            }
            Text("한 번 완성한 음식은 그때의 간(내 입맛)을 먼저 써요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
            Text("소금 종류", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            RowGroup {
                Wording.saltKinds.forEachIndexed { i, (name, g) ->
                    ListRow(name, "1작은술 ≈ ${Wording.grams(g)}", divider = i < Wording.saltKinds.lastIndex, onClick = { vm.updatePrefs { it.copy(saltName = name, gramsPerTsp = g) } }) {
                        RadioButton(st.prefs.saltName == name, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.primary))
                    }
                }
            }
            Text("“반 작은술” 같은 안내를 이 무게로 바꿔 계산해요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
}

// ---------------------------------------------------------------- pots

@Composable
fun PotsScreen(st: MeterUiState, vm: MeterViewModel, pop: () -> Unit, push: (String) -> Unit) {
    val c = Salt.colors
    var deleting by remember { mutableStateOf<String?>(null) }
    SubPage("내 냄비", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("냄비를 등록하면 국물 양을 더 정확히 계산해요. 쓰는 냄비를 눌러 고르세요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            RowGroup {
                st.profiles.forEach { p ->
                    ListRow(
                        p.name, "물로 등록 · ${p.points.size}번 측정 · 최대 ${Wording.ml(p.points.maxOfOrNull { it.volumeMl } ?: 0.0)}",
                        if (p.name == st.activeProfile) "사용 중" else null, valueColor = c.primary,
                        onClick = { vm.setActiveProfile(p.name) },
                    ) { LinkButton("삭제", { deleting = p.name }, color = c.high) }
                }
                ListRow(
                    "치수로 입력한 냄비", "지름 ${st.settings.dimAMm.toInt()} mm · 깊이 ${st.settings.depthMm.toInt()} mm",
                    if (st.activeProfile == null) "사용 중" else null, valueColor = c.primary,
                    onClick = { vm.setActiveProfile(null) },
                ) { LinkButton("수정", { push("potDims") }) }
                ListRow("+ 계량컵으로 냄비 등록 (권장)", titleColor = c.primary, onClick = { push("potRegister") }, divider = false)
            }
        }
    }
    deleting?.let { name ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("‘$name’을(를) 지울까요?") },
            text = { Text("지우면 이 냄비로 다시 계산할 수 없어요.") },
            confirmButton = { TextButton(onClick = { vm.deleteProfile(name); deleting = null }) { Text("지우기", color = c.high) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("취소") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PotRegisterScreen(st: MeterUiState, vm: MeterViewModel, pop: () -> Unit) {
    val c = Salt.colors
    val l = st.learning
    var naming by remember { mutableStateOf(false) }
    var pour by remember { mutableIntStateOf(500) }
    var name by remember { mutableStateOf("") }
    val busy = st.capture == Capture.LEARN_FLOOR || st.capture == Capture.LEARN_STEP
    val ready = st.link == LinkState.READY
    val step = when { l == null -> 1; naming -> 3; else -> 2 }
    val leave = { vm.cancelLearning(); pop() }
    FlowScaffold(
        header = { StepHeader(step, 3, close = false, onNav = { if (naming) naming = false else leave() }, title = null) },
        bottom = {
            when (step) {
                1 -> PrimaryButton("빈 냄비 재기", vm::startContainerLearning, enabled = ready, loading = busy)
                2 -> {
                    if ((l?.points?.size ?: 0) >= 2) SecondaryButton("다 부었어요 · 이름 정하기", { naming = true }, Modifier.fillMaxWidth())
                    PrimaryButton("부었어요 · 재기", { vm.learnPour(pour.toDouble()) }, enabled = ready, loading = busy)
                }
                else -> PrimaryButton("저장", { vm.saveLearnedContainer(name.ifBlank { "내 냄비" }); pop() })
            }
        },
    ) {
        Text("냄비 등록 $step / 3", style = MaterialTheme.typography.titleSmall, color = c.primary)
        when (step) {
            1 -> {
                Text("빈 냄비를 먼저 잴게요", style = MaterialTheme.typography.headlineMedium)
                Text("빈 냄비를 평평한 곳에 두고, 기기를 국물 잴 때와 같은 높이(냄비 위 20cm 정도)에서 수평으로 들고 버튼을 누르세요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
                SaltCard(color = c.primarySoft) { Text("계량컵(또는 종이컵)과 물을 준비해 주세요. 물을 나눠 부으며 3번 이상 재요. 약 3분 걸려요.", style = MaterialTheme.typography.bodyMedium) }
                l?.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.ink2) }
            }
            2 -> {
                val l = l ?: return@FlowScaffold
                Text("계량컵으로 물을\n나눠 부어 주세요", style = MaterialTheme.typography.headlineMedium)
                Text("부을 때마다 기기를 같은 높이로 들고 재요. 3번 이상 재면 이 냄비는 치수 없이도 정확해져요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                RowGroup {
                    ListRow("빈 냄비 바닥", value = "저장됨", valueColor = c.ok)
                    l.points.forEach { p -> ListRow("물 ${Wording.ml(p.volumeMl)} (누적)", value = "수위 %.1f cm".format(p.heightMm / 10)) }
                    ListRow("${l.points.size + 1}번째 — 지금 부어 주세요", titleColor = c.primary, divider = false)
                }
                l.message?.takeIf { it.startsWith("거부") || it.contains("부족") }?.let {
                    SaltCard(color = c.warnSoft) { Text("다시 재 주세요: 수면이 잘 보이지 않았거나 수위가 올라가지 않았어요.", style = MaterialTheme.typography.bodyMedium) }
                }
                Text("이번에 부은 양", style = MaterialTheme.typography.titleMedium)
                Stepper(pour, 50, 50, 3000, "mL") { pour = it }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(180 to "종이컵 1 (180)", 250 to "250", 500 to "500", 1000 to "1000").forEach { (v, label) ->
                        ChoiceChip(label, pour == v, { pour = v })
                    }
                }
                if (l.points.isNotEmpty()) LinkButton("마지막 측정 취소", vm::learnUndo)
            }
            else -> {
                Text("이 냄비의 이름을 정해 주세요", style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), placeholder = { Text("예: 큰 양수냄비") }, singleLine = true)
                Text("${l?.points?.size ?: 0}번 재서 최대 ${Wording.ml(l?.points?.maxOfOrNull { it.volumeMl } ?: 0.0)}까지 기억했어요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            }
        }
        if (!ready) SaltCard(color = c.warnSoft) { Text("염도계와 연결되어 있어야 잴 수 있어요.", style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
fun PotDimensionsScreen(st: MeterUiState, vm: MeterViewModel, pop: () -> Unit) {
    val c = Salt.colors
    val s = st.settings
    val round = s.shape == ContainerShape.ROUND
    SubPage("치수로 입력한 냄비", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("냄비 안쪽 치수를 자로 재서 넣어 주세요. 계량컵으로 등록하는 것보다 덜 정확해요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            Segmented(listOf("둥근 냄비", "네모난 냄비"), if (round) 0 else 1) { i ->
                vm.updateSettings { it.copy(shape = if (i == 0) ContainerShape.ROUND else ContainerShape.RECT) }
            }
            NumberField(if (round) "위쪽 안지름 (mm)" else "가로 (mm)", s.dimAMm, Modifier.fillMaxWidth(), 0) { v -> if (v != null && v > 20) vm.updateSettings { it.copy(dimAMm = v) } }
            NumberField(if (round) "바닥 안지름 (mm)" else "세로 (mm)", s.dimBMm, Modifier.fillMaxWidth(), 0) { v -> if (v != null && v > 20) vm.updateSettings { it.copy(dimBMm = v) } }
            NumberField("안쪽 깊이 (mm)", s.depthMm, Modifier.fillMaxWidth(), 0) { v -> if (v != null && v > 10) vm.updateSettings { it.copy(depthMm = v) } }
            Text("빈 냄비 바닥 재기", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            Text("빈 냄비 위에서 기기를 국물 잴 때와 같은 높이로 들고 누르세요. 수면 높이를 계산하는 기준이 돼요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            val floor = s.floorMm ?: st.tof?.floorMm
            SaltCard {
                Text(if (floor != null) "저장된 기준: 기기에서 바닥까지 %.0f mm".format(floor) else "아직 재지 않았어요", style = MaterialTheme.typography.bodyMedium)
            }
            PrimaryButton("빈 냄비 바닥 재기", vm::captureFloorOnDevice, enabled = st.link == LinkState.READY)
            LinkButton("이 냄비를 사용", { vm.setActiveProfile(null); pop() })
        }
    }
}

// ---------------------------------------------------------------- device

@Composable
fun DeviceScreen(st: MeterUiState, vm: MeterViewModel, access: BleAccess, pop: () -> Unit) {
    val c = Salt.colors
    var searching by remember { mutableStateOf(false) }
    SubPage("기기", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val h = st.hello
            RowGroup {
                ListRow("이름", value = st.prefs.lastDeviceName ?: st.deviceName ?: "—")
                ListRow("상태", value = when { st.link == LinkState.READY -> "연결됨"; st.reconnecting || st.link == LinkState.CONNECTING -> "연결 중"; else -> "끊김" }, valueColor = if (st.link == LinkState.READY) c.ok else c.ink2)
                if (h != null) {
                    ListRow("염도 센서", value = if (h.adc && h.tempSensor) "정상" else "확인 필요", valueColor = if (h.adc && h.tempSensor) c.ok else c.high)
                    ListRow("국물 양 센서", value = if (h.tof) "정상" else "확인 필요", valueColor = if (h.tof) c.ok else c.high)
                    ListRow("카메라", value = if (h.camera) "정상" else "없음", valueColor = if (h.camera) c.ok else c.ink2)
                    ListRow("화면", value = if (h.oled) "정상" else "없음", valueColor = if (h.oled) c.ok else c.ink2)
                    ListRow("펌웨어", value = h.fw ?: "—", divider = false)
                }
            }
            if (st.link == LinkState.READY) SecondaryButton("연결 끊기", vm::disconnect, Modifier.fillMaxWidth())
            else if (st.prefs.lastDeviceAddress != null) PrimaryButton("다시 연결", { vm.onPermissionsGranted() }, enabled = access.granted && access.bluetoothOn, loading = st.link == LinkState.CONNECTING)
            SecondaryButton("다른 기기 연결", { searching = true; vm.forgetDevice() }, Modifier.fillMaxWidth())
            VirtualMeterLink(vm)
            if (searching || st.scanning || st.found.isNotEmpty() && st.link != LinkState.READY) DeviceList(st, vm)
        }
    }
}

// ---------------------------------------------------------------- help & about

@Composable
fun HelpScreen(pop: () -> Unit) {
    val c = Salt.colors
    SubPage("사용법", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                "1. 기기를 켜요" to "염도계를 USB 전원에 꽂으면 켜져요. 앱을 열면 자동으로 연결돼요.",
                "2. 냄비를 한 번 등록해요" to "설정 › 내 냄비에서 계량컵으로 물을 나눠 부으며 등록하면 국물 양이 정확해져요. 처음 한 번만 하면 돼요.",
                "3. 간 맞추기를 시작해요" to "음식과 원하는 간을 고르고, 기기를 냄비 위 20cm에서 수평으로 들어 국물 양을 재요.",
                "4. 봉 끝을 담가 염도를 재요" to "봉 끝 3개가 모두 1cm 이상 잠기게 하고 4초 동안 움직이지 마세요.",
                "5. 안내대로 넣고 다시 재요" to "“소금 반 작은술”처럼 알려 드려요. 넣고 잘 저은 뒤 다시 재면 국물 양까지 더 정확히 맞춰요.",
            ).forEach { (t, b) ->
                SaltCard {
                    Text(t, style = MaterialTheme.typography.titleMedium)
                    Text(b, style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                }
            }
            SaltCard(color = c.warnSoft) {
                Text("주의", style = MaterialTheme.typography.titleMedium)
                Text("본체는 방수가 아니에요. 국물에는 봉 끝(헤드 아래쪽)만 담그고, 김이 많이 날 때는 잠깐 식힌 뒤 재 주세요.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun AboutScreen(st: MeterUiState, pop: () -> Unit) {
    val c = Salt.colors
    SubPage("앱 정보", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RowGroup {
                ListRow("앱 버전", value = APP_VERSION)
                ListRow("기기 펌웨어", value = st.hello?.fw ?: "—")
                ListRow("보정표", value = st.hello?.cal ?: "—", divider = false)
            }
            SectionLabel("오픈소스 라이선스")
            RowGroup {
                ListRow("Depth Anything V2 Small (깊이 추정 모델)", "Apache License 2.0")
                ListRow("ONNX Runtime", "MIT License")
                ListRow("Nordic Android BLE Library", "BSD 3-Clause License")
                ListRow("AndroidX · Jetpack Compose", "Apache License 2.0")
                ListRow("Kotlin · kotlinx", "Apache License 2.0", divider = false)
            }
            Text("측정값은 참고용이에요. 식품 안전·의료 목적의 정확도는 검증되지 않았어요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
}

// ---------------------------------------------------------------- expert

@Composable
fun ExpertScreen(st: MeterUiState, vm: MeterViewModel, pop: () -> Unit, push: (String) -> Unit) {
    val c = Salt.colors
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importDepthModel) }
    SubPage("전문가 모드", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill("개발·실험용", c.high, c.highSoft)
            val s = st.salinity
            SaltCard(color = c.ink) {
                val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                Text("마지막 측정 #${s?.seq ?: "—"}", style = mono, color = c.primarySoft)
                Text("pct ${s?.pct?.let { "%.3f".format(it) } ?: "—"} · table ${s?.tablePct?.let { "%.3f".format(it) } ?: "—"} · index ${s?.index?.let { "%.3f".format(it) } ?: "—"}", style = mono, color = c.ground)
                Text("trials ${s?.trials?.joinToString(" / ") { it?.let { v -> "%.2f".format(v) } ?: "—" } ?: "—"} · unstable ${s?.unstable ?: "—"}", style = mono, color = c.ground)
                Text("${s?.tempC?.let { "%.1f".format(it) } ?: "—"} °C · ${s?.span ?: "—"} · tcomp ${if (s?.temperatureCompensated == true) "on" else "off"}", style = mono, color = c.ground)
                Text("fw ${st.hello?.fw ?: "—"} · cal ${st.hello?.cal ?: "—"}", style = mono, color = c.ground)
            }
            RowGroup {
                ListRow("측정 · 부피 · 사진 상세", "응답 인덱스, 부피 중간값, 건더기 오버레이, 전송 속도", onClick = { push("expert/measure") }, chevron = true)
                ListRow("부피 계산 A–D", "용기 학습, 건더기 변위, 깊이 지도, 역산·학습", onClick = { push("expert/cook") }, chevron = true)
                ListRow("보정값 · 카메라–ToF 정합", "γ, ΔE, 건더기 방식, 화각, ToF 회전·반전, 해상도, K, Dfloor", onClick = { push("expert/params") }, chevron = true)
                ListRow("기기 · 센서 상태", "검색, 센서 감지, 보정표", onClick = { push("expert/connect") }, chevron = true)
                ListRow("통신 로그 · 명령 보내기", "JSON 원문, diag · drive · keys", onClick = { push("expert/log") }, chevron = true, divider = false)
            }
            if (vm.isVirtual) {
                var inLiquid by remember { mutableStateOf(true) }
                RowGroup {
                    ListRow("가상 기기: 봉 ${if (inLiquid) "담근 상태" else "꺼낸 상태"}", "누르면 바뀜 (NO_CONTACT 안내 시험)", divider = false, onClick = { inLiquid = vm.toggleVirtualProbe() })
                }
            }
            RowGroup {
                ListRow("깊이 모델", st.depthModel ?: "없음", onClick = { picker.launch(arrayOf("*/*")) }, value = "교체")
                ListRow("기록 내보내기 (CSV)", onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_SUBJECT, "salt-meter-history.csv")
                        putExtra(Intent.EXTRA_TEXT, historyCsv(st))
                    }
                    context.startActivity(Intent.createChooser(send, "기록 내보내기"))
                }, chevron = true)
                ListRow("기록 · 입맛 학습 지우기", titleColor = c.high, onClick = { confirmClear = true }, divider = false)
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("기록을 모두 지울까요?") },
            text = { Text("음식별 내 입맛도 함께 사라져요. 되돌릴 수 없어요.") },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text("지우기", color = c.high) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("취소") } },
        )
    }
}

private fun historyCsv(st: MeterUiState): String {
    val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val head = "date,food,final_pct,target_pct,salt_g,water_ml,broth_ml,rounds,measure_only,rating"
    return (listOf(head) + st.history.map { r ->
        listOf(
            f.format(Date(r.epochMs)), r.food.replace(",", " "), r.finalPct ?: "", r.targetPct, r.saltAddedG, r.waterAddedMl,
            r.brothMl?.toInt() ?: "", r.rounds, r.measureOnly, r.rating ?: "",
        ).joinToString(",")
    }).joinToString("\n")
}
