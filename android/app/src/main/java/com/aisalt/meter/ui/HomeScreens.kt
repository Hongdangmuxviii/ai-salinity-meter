package com.aisalt.meter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aisalt.meter.ble.FoundDevice
import com.aisalt.meter.ble.LinkState
import com.aisalt.meter.data.CookRecord
import com.aisalt.meter.data.MeterUiState
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.data.Wording
import com.aisalt.meter.ui.kit.FlowScaffold
import com.aisalt.meter.ui.kit.IconTile
import com.aisalt.meter.ui.kit.LinkButton
import com.aisalt.meter.ui.kit.Pill
import com.aisalt.meter.ui.kit.PrimaryButton
import com.aisalt.meter.ui.kit.RowGroup
import com.aisalt.meter.ui.kit.SaltCard
import com.aisalt.meter.ui.kit.StatusDot
import com.aisalt.meter.ui.kit.StepHeader
import com.aisalt.meter.ui.theme.Salt
import com.aisalt.meter.ui.theme.tasteColor
import com.aisalt.meter.ui.theme.tasteSoft
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- glyphs

@Composable
fun BluetoothGlyph(color: Color, size: androidx.compose.ui.unit.Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val p = Path().apply {
            moveTo(w * 0.29f, w * 0.29f); lineTo(w * 0.71f, w * 0.71f); lineTo(w * 0.5f, w * 0.92f)
            lineTo(w * 0.5f, w * 0.08f); lineTo(w * 0.71f, w * 0.29f); lineTo(w * 0.29f, w * 0.71f)
        }
        drawPath(p, color, style = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun PotGlyph(color: Color, size: androidx.compose.ui.unit.Dp = 24.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val s = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(w * 0.17f, w * 0.38f); lineTo(w * 0.83f, w * 0.38f); lineTo(w * 0.83f, w * 0.62f)
            quadraticTo(w * 0.83f, w * 0.83f, w * 0.62f, w * 0.83f); lineTo(w * 0.38f, w * 0.83f)
            quadraticTo(w * 0.17f, w * 0.83f, w * 0.17f, w * 0.62f); close()
        }
        drawPath(body, color, style = s)
        drawLine(color, Offset(w * 0.06f, w * 0.38f), Offset(w * 0.94f, w * 0.38f), w * 0.085f, StrokeCap.Round)
        drawLine(color, Offset(w * 0.4f, w * 0.12f), Offset(w * 0.4f, w * 0.26f), w * 0.07f, StrokeCap.Round)
        drawLine(color, Offset(w * 0.6f, w * 0.12f), Offset(w * 0.6f, w * 0.26f), w * 0.07f, StrokeCap.Round)
    }
}

@Composable
fun ProbeGlyph(color: Color, size: androidx.compose.ui.unit.Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawLine(color, Offset(w * 0.5f, w * 0.1f), Offset(w * 0.5f, w * 0.55f), w * 0.09f, StrokeCap.Round)
        drawArc(color, 0f, 180f, false, Offset(w * 0.3f, w * 0.45f), androidx.compose.ui.geometry.Size(w * 0.4f, w * 0.4f), style = Stroke(w * 0.09f, cap = StrokeCap.Round))
    }
}

// ---------------------------------------------------------------- onboarding

@Composable
fun OnboardingScreen(st: MeterUiState, vm: MeterViewModel, access: BleAccess) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val c = Salt.colors
    BackHandler(enabled = step > 0) { step-- }
    when (step) {
        0 -> FlowScaffold(
            header = { Spacer(Modifier.height(48.dp)) },
            bottom = { PrimaryButton("시작하기", { step = 1 }) },
        ) {
            Spacer(Modifier.height(24.dp))
            IconTile(c.primarySoft, 72.dp) { PotGlyph(c.primary, 40.dp) }
            Text("AI 염도계", style = MaterialTheme.typography.headlineLarge)
            Text("국물 간을 재고, 소금이나 물을 얼마나 넣을지 알려 드려요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
            Spacer(Modifier.height(8.dp))
            listOf(
                "무엇을 만드는지만 고르면 순서대로 안내해요.",
                "“소금 반 작은술”처럼 쉬운 말로 알려 드려요.",
                "만들수록 내 입맛과 냄비를 기억해 더 정확해져요.",
            ).forEach { line ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.padding(top = 9.dp)) { StatusDot(c.primary) }
                    Text(line, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        1 -> FlowScaffold(
            header = { StepHeader(1, 3, close = false, onNav = { step = 0 }) },
            bottom = {
                VirtualMeterLink(vm) { step = 2 }
                when {
                    !access.granted -> PrimaryButton("블루투스 권한 허용", access.request)
                    !access.bluetoothOn -> PrimaryButton("블루투스 켜기", access.enable)
                    else -> PrimaryButton("다음", { step = 2 })
                }
            },
        ) {
            Text("시작하기 1 / 3", style = MaterialTheme.typography.titleSmall, color = c.primary)
            Text("블루투스로 염도계와 연결해요", style = MaterialTheme.typography.headlineMedium)
            Text("염도계를 찾고 연결하는 데만 쓰고, 위치 정보는 쓰지 않아요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
            SaltCard(color = c.primarySoft) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BluetoothGlyph(c.primary, 28.dp)
                    Text(
                        when {
                            !access.granted -> "다음 화면에서 ‘근처 기기’ 권한을 허용해 주세요."
                            !access.bluetoothOn -> "휴대폰의 블루투스가 꺼져 있어요."
                            else -> "준비됐어요."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            LaunchedEffect(access.granted, access.bluetoothOn) { if (access.granted && access.bluetoothOn) step = 2 }
        }
        else -> ConnectStep(st, vm, access, onBack = { step = 1 }, onDone = vm::completeOnboarding)
    }
}

/** Debug builds only: a link to the simulated meter (emulators have no real device). */
@Composable
fun VirtualMeterLink(vm: MeterViewModel, after: () -> Unit = {}) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val debuggable = (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    if (debuggable) LinkButton("가상 염도계로 시험 (개발용)", { vm.connectVirtual(); after() }, color = Salt.colors.warn)
}

@Composable
private fun ConnectStep(st: MeterUiState, vm: MeterViewModel, access: BleAccess, onBack: () -> Unit, onDone: () -> Unit) {
    val c = Salt.colors
    LaunchedEffect(access.granted, access.bluetoothOn) {
        if (access.granted && access.bluetoothOn && st.link != LinkState.READY) vm.startScan()
    }
    val ready = st.link == LinkState.READY
    FlowScaffold(
        header = { StepHeader(2, 3, close = false, onNav = { vm.stopScan(); onBack() }) },
        bottom = {
            if (ready) PrimaryButton("다음", { vm.stopScan(); onDone() })
            else {
                PrimaryButton(if (st.link == LinkState.CONNECTING) "연결하는 중…" else "기기를 골라 주세요", {}, enabled = false, loading = st.link == LinkState.CONNECTING)
                LinkButton("나중에 연결할게요", { vm.stopScan(); onDone() }, Modifier.align(Alignment.CenterHorizontally))
                Box(Modifier.align(Alignment.CenterHorizontally)) { VirtualMeterLink(vm) }
            }
        },
    ) {
        Text("시작하기 2 / 3", style = MaterialTheme.typography.titleSmall, color = c.primary)
        Text(if (ready) "연결됐어요" else "염도계를 연결할게요", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (ready) "${st.deviceName ?: "염도계"}와 연결됐어요. 다음부터는 앱을 열면 자동으로 연결돼요."
            else "기기를 USB 전원에 꽂아 켜 두세요. 기기 화면에 LINK가 보이면 준비된 거예요.",
            style = MaterialTheme.typography.bodyLarge, color = c.ink2,
        )
        if (!ready) {
            DeviceList(st, vm)
            Text("기기가 여러 대면 기기 화면에 보이는 4자리와 같은 것을 고르세요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
}

/** Found meters (strongest first) with a tap-to-connect row each. */
@Composable
fun DeviceList(st: MeterUiState, vm: MeterViewModel) {
    val c = Salt.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("찾은 기기", style = MaterialTheme.typography.titleSmall, color = c.ink2)
        if (st.scanning) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = c.ink3)
        Spacer(Modifier.weight(1f))
        if (!st.scanning && st.link != LinkState.READY) LinkButton("다시 찾기", vm::startScan)
    }
    if (st.found.isEmpty()) {
        SaltCard { Text(if (st.scanning) "주변의 염도계를 찾고 있어요…" else "찾은 기기가 없어요. 기기 전원을 확인하고 다시 찾아 주세요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2) }
    } else {
        RowGroup {
            st.found.forEachIndexed { i, d -> DeviceRow(d, st, vm, divider = i < st.found.lastIndex) }
        }
    }
}

@Composable
private fun DeviceRow(d: FoundDevice, st: MeterUiState, vm: MeterViewModel, divider: Boolean) {
    val c = Salt.colors
    val connected = st.link == LinkState.READY && st.prefs.lastDeviceAddress == d.device.address
    val connecting = st.link == LinkState.CONNECTING && st.deviceName == d.name
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = st.link != LinkState.READY && st.link != LinkState.CONNECTING) { vm.connect(d) }
                .semantics { role = Role.Button }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconTile(if (connected) c.primarySoft else c.surfaceMuted) { BluetoothGlyph(if (connected) c.primary else c.ink3) }
            Column(Modifier.weight(1f)) {
                Text("내 염도계 (${Wording.deviceSuffix(d.name) ?: d.name})", style = MaterialTheme.typography.titleMedium)
                Text(if (connected) "연결됨" else if (connecting) "연결하는 중…" else Wording.rssiLabel(d.rssi), style = MaterialTheme.typography.bodySmall, color = if (connected) c.ok else c.ink2)
            }
            if (connecting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        if (divider) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(c.line))
    }
}

// ---------------------------------------------------------------- home

@Composable
fun HomeScreen(st: MeterUiState, vm: MeterViewModel, access: BleAccess, modifier: Modifier, openHistory: () -> Unit, push: (String) -> Unit) {
    val c = Salt.colors
    val ready = st.link == LinkState.READY
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(st.activeUser?.let { "${it.name}님,\n오늘은 뭘 끓이세요?" } ?: "오늘은 뭘 끓이세요?", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            if (st.users.isNotEmpty()) WhoChip(st) { push("profiles") }
        }
        DeviceCard(st, vm, access) { push("device") }

        // Primary action
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(if (ready) c.primary else c.disabled)
                .clickable(enabled = ready) { vm.startFlow() }
                .semantics { role = Role.Button }
                .padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PotGlyph(if (ready) c.onPrimary else c.ink3, 40.dp)
            Text("간 맞추기 시작", style = MaterialTheme.typography.headlineSmall, color = if (ready) c.onPrimary else c.ink2)
            Text(
                if (ready) "국물 양과 염도를 재고, 소금이나 물을 얼마나 넣을지 알려 드려요. 약 1분."
                else "염도계를 연결하면 시작할 수 있어요.",
                style = MaterialTheme.typography.bodyMedium, color = if (ready) c.onPrimary else c.ink2,
            )
        }

        SaltCard(onClick = if (ready) vm::startQuickMeasure else null, padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconTile(c.primarySoft) { ProbeGlyph(c.primary) }
                Column(Modifier.weight(1f)) {
                    Text("염도만 빠르게 재기", style = MaterialTheme.typography.titleMedium, color = if (ready) c.ink else c.ink3)
                    Text("안내 없이 지금 간만 확인", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.ink3)
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("최근 기록", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (st.history.isNotEmpty()) LinkButton("전체 보기", openHistory)
        }
        if (st.history.isEmpty()) {
            SaltCard { Text("아직 기록이 없어요. 간 맞추기를 마치면 여기에 남아요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2) }
        } else {
            RowGroup {
                val recent = st.history.take(3)
                recent.forEachIndexed { i, r -> RecordRow(r, divider = i < recent.lastIndex) }
            }
        }
    }
}

@Composable
private fun DeviceCard(st: MeterUiState, vm: MeterViewModel, access: BleAccess, open: () -> Unit) {
    val c = Salt.colors
    val (dot, title, sub) = when {
        !access.granted -> Triple(c.warn, "블루투스 권한이 필요해요", "눌러서 권한을 허용해 주세요")
        !access.bluetoothOn -> Triple(c.warn, "블루투스가 꺼져 있어요", "눌러서 켜 주세요")
        st.link == LinkState.READY -> {
            val h = st.hello
            val ok = h == null || (h.adc && h.tempSensor && h.tof && h.camera)
            Triple(c.ok, "내 염도계 연결됨", if (ok) "센서 모두 정상 · USB 전원" else "일부 센서를 확인해 주세요")
        }
        st.link == LinkState.CONNECTING || st.reconnecting -> Triple(c.warn, "연결하는 중…", "기기가 켜져 있는지 확인해 주세요")
        st.prefs.lastDeviceAddress == null -> Triple(c.ink3, "연결된 염도계가 없어요", "눌러서 기기를 연결해 주세요")
        else -> Triple(c.high, "연결이 끊겼어요", "기기 전원을 확인해 주세요 · 눌러서 다시 연결")
    }
    val action: () -> Unit = when {
        !access.granted -> access.request
        !access.bluetoothOn -> access.enable
        st.link == LinkState.READY -> open
        st.prefs.lastDeviceAddress != null -> ({ vm.onPermissionsGranted() })
        else -> open
    }
    SaltCard(onClick = action, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusDot(dot)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = c.ink2)
            }
            if (st.link == LinkState.CONNECTING || st.reconnecting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.ink3)
        }
    }
}

fun whenText(epochMs: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = epochMs }
    val days = ((now.timeInMillis / 86_400_000L) - (epochMs / 86_400_000L)).toInt()
    return when {
        now.get(Calendar.YEAR) == then.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR) ->
            "오늘 " + SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(epochMs))
        days <= 1 -> "어제"
        else -> SimpleDateFormat("M월 d일", Locale.KOREA).format(Date(epochMs))
    }
}

@Composable
fun RecordRow(r: CookRecord, divider: Boolean) {
    val c = Salt.colors
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.food, style = MaterialTheme.typography.titleMedium)
                val what = when {
                    r.measureOnly -> "측정만"
                    r.saltAddedG > 0 && r.waterAddedMl > 0 -> "소금 ${Wording.grams(r.saltAddedG)} · 물 ${Wording.ml(r.waterAddedMl)}"
                    r.saltAddedG > 0 -> "소금 ${Wording.grams(r.saltAddedG)} 넣음"
                    r.waterAddedMl > 0 -> "물 ${Wording.ml(r.waterAddedMl)} 넣음"
                    else -> "그대로 완성"
                }
                Text("${whenText(r.epochMs)} · $what", style = MaterialTheme.typography.bodySmall, color = c.ink2)
            }
            r.finalPct?.let { p ->
                val t = Wording.taste(p, r.targetPct)
                Pill("${t.label} ${Wording.pct(p)}", c.tasteColor(t), c.tasteSoft(t))
            }
        }
        if (divider) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(c.line))
    }
}
