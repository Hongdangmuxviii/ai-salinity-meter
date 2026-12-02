package com.aisalt.meter.ui.biz

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aisalt.meter.biz.BizState
import com.aisalt.meter.biz.BizViewModel
import com.aisalt.meter.biz.Brand
import com.aisalt.meter.ble.LinkState
import com.aisalt.meter.data.MeterUiState
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.ui.BleAccess
import com.aisalt.meter.ui.DeviceList
import com.aisalt.meter.ui.DeviceScreen
import com.aisalt.meter.ui.VirtualMeterLink
import com.aisalt.meter.ui.blePermissions
import com.aisalt.meter.ui.bluetoothEnabled
import com.aisalt.meter.ui.kit.FlowScaffold
import com.aisalt.meter.ui.kit.LinkButton
import com.aisalt.meter.ui.kit.PrimaryButton
import com.aisalt.meter.ui.kit.ProblemSheet
import com.aisalt.meter.ui.kit.RowGroup
import com.aisalt.meter.ui.kit.SaltCard
import com.aisalt.meter.ui.theme.Salt

@Composable
fun BizRoot(vm: MeterViewModel = viewModel(), biz: BizViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val bs by biz.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(blePermissions().all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED })
    }
    var btOn by remember { mutableStateOf(bluetoothEnabled(context)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        granted = r.values.all { it }
        btOn = bluetoothEnabled(context)
    }
    val enableBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        btOn = bluetoothEnabled(context)
        if (btOn) vm.onPermissionsGranted()
    }
    val access = BleAccess(
        granted = granted,
        bluetoothOn = btOn,
        request = { permLauncher.launch(blePermissions()) },
        enable = { runCatching { enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } },
    )
    LaunchedEffect(granted, btOn) { if (granted && btOn) vm.onPermissionsGranted() }
    // Every salinity event from the device engine goes to the QC session.
    LaunchedEffect(st.salinity) { st.salinity?.let(biz::onSalinity) }

    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Surface(Modifier.fillMaxSize(), color = Salt.colors.ground, contentColor = Salt.colors.ink) {
        Box(Modifier.fillMaxSize()) {
            when {
                !bs.setupDone -> BizOnboarding(st, vm, bs, biz, access)
                bs.session != null -> {
                    BackHandler { if (bs.session?.measuring != true) biz.closeSession() }
                    QcSessionScreen(st, vm, bs, biz, openDevice = { biz.closeSession(); sub = "device" })
                }
                sub != null -> {
                    BackHandler { sub = null }
                    when (sub) {
                        "device" -> DeviceScreen(st, vm, access) { sub = null }
                        "specs" -> SpecTableScreen { sub = null }
                        "help" -> BizHelpScreen { sub = null }
                        else -> sub = null
                    }
                }
                else -> BizTabs(tab, { tab = it }, st, vm, bs, biz, push = { sub = it })
            }
            bs.problem?.let { p ->
                ProblemSheet(p, expert = false, onAction = { biz.dismissProblem(); biz.measure(vm) }, onDismiss = biz::dismissProblem)
            }
        }
    }
}

@Composable
private fun BizTabs(tab: Int, setTab: (Int) -> Unit, st: MeterUiState, vm: MeterViewModel, bs: BizState, biz: BizViewModel, push: (String) -> Unit) {
    val c = Salt.colors
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(bs.toast) {
        val t = bs.toast
        if (t != null) {
            biz.clearToast()
            snack.showSnackbar(t)
        }
    }
    Scaffold(
        containerColor = c.ground,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = c.surface, tonalElevation = 0.dp) {
                listOf(
                    Triple("측정", Icons.Filled.Home, 0),
                    Triple("오늘 기록", Icons.AutoMirrored.Filled.List, 1),
                    Triple("본사 QC", Icons.Filled.Place, 2),
                    Triple("기기·매장", Icons.Filled.Settings, 3),
                ).forEach { (label, icon, i) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { setTab(i) },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(label, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = c.primary, selectedTextColor = c.primary,
                            indicatorColor = c.primarySoft, unselectedIconColor = c.ink2, unselectedTextColor = c.ink2,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        val m = Modifier.fillMaxSize().padding(padding)
        when (tab) {
            0 -> StoreHomeScreen(st, vm, bs, biz, m, push, openToday = { setTab(1) })
            1 -> TodayScreen(bs, m)
            2 -> HqScreen(bs, biz, m, push, myMeterOnline = st.link == LinkState.READY)
            else -> StoreSettingsScreen(st, bs, biz, m, push)
        }
    }
}

// ---------------------------------------------------------------- onboarding

@Composable
private fun BizOnboarding(st: MeterUiState, vm: MeterViewModel, bs: BizState, biz: BizViewModel, access: BleAccess) {
    val c = Salt.colors
    var step by rememberSaveable { mutableIntStateOf(0) }
    when (step) {
        0 -> FlowScaffold(
            header = { Spacer(Modifier.height(24.dp)) },
            bottom = { PrimaryButton("시작하기", { step = 1 }) },
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) { BrandSeal(104.dp) }
            Text(Brand.NAME, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineLarge, color = c.primary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("매장 염도 QC", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = c.ink2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text("본사 기준 간을 모든 매장에서 똑같이. 염도계로 한 그릇을 재면 기준에 맞는지 바로 알려 주고, 결과는 본사로 보내져요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
            SaltCard {
                listOf(
                    "메뉴별 기준 염도와 허용 범위는 본사에서 정해요. 매장에서는 고를 필요가 없어요.",
                    "본사 전용 그릇을 표시선까지 담아 쓰기 때문에 국물 양은 재지 않아요.",
                    "기준을 벗어나면 전용 소금 스푼이나 국자로 맞추는 방법을 알려 드려요.",
                ).forEachIndexed { i, t ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(c.primarySoft), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.primary)
                        }
                        Text(t, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        1 -> FlowScaffold(
            header = { com.aisalt.meter.ui.kit.StepHeader(1, 2, close = false, onNav = { step = 0 }) },
            bottom = { PrimaryButton("다음", { step = 2 }, enabled = bs.storeCode != null) },
        ) {
            Text("어느 매장인가요?", style = MaterialTheme.typography.headlineMedium)
            Text("본사에서 받은 매장 코드와 같은 매장을 골라 주세요. 측정 결과가 이 매장 이름으로 본사에 올라가요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
            RowGroup {
                Brand.stores.forEachIndexed { i, s ->
                    val sel = bs.storeCode == s.code
                    Column {
                        Row(
                            Modifier.fillMaxWidth().selectable(sel, role = Role.RadioButton) { biz.chooseStore(s.code) }.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .border(2.dp, if (sel) c.primary else c.ink3, CircleShape)
                                    .padding(5.dp).clip(CircleShape).background(if (sel) c.primary else c.surface),
                            )
                            Column(Modifier.weight(1f)) {
                                Text("${Brand.NAME} ${s.name}", style = MaterialTheme.typography.titleMedium)
                                Text("${s.region} · ${s.code}", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                            }
                        }
                        if (i < Brand.stores.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(c.line))
                    }
                }
            }
        }
        else -> {
            LaunchedEffect(access.granted, access.bluetoothOn) {
                if (access.granted && access.bluetoothOn && st.link != LinkState.READY) vm.startScan()
            }
            FlowScaffold(
                header = { com.aisalt.meter.ui.kit.StepHeader(2, 2, close = false, onNav = { step = 1 }) },
                bottom = {
                    PrimaryButton(if (st.link == LinkState.READY) "완료" else "연결 후 완료", { vm.stopScan(); biz.completeSetup() }, enabled = st.link == LinkState.READY)
                    LinkButton("나중에 연결할게요", { vm.stopScan(); biz.completeSetup() }, Modifier.align(Alignment.CenterHorizontally))
                },
            ) {
                Text("염도계를 연결해요", style = MaterialTheme.typography.headlineMedium)
                Text("주방 염도계 전원을 켜고 가까이 두세요. 한 번 연결하면 다음부터는 앱을 열 때 자동으로 연결돼요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
                when {
                    !access.granted -> PrimaryButton("블루투스 사용 허용", access.request)
                    !access.bluetoothOn -> PrimaryButton("블루투스 켜기", access.enable)
                    st.link == LinkState.READY -> SaltCard(color = c.okSoft) {
                        Text("연결됐어요", style = MaterialTheme.typography.titleMedium, color = c.ok)
                        Text(st.deviceName ?: "염도계", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
                    }
                    else -> DeviceList(st, vm)
                }
                if (st.link != LinkState.READY) VirtualMeterLink(vm)
            }
        }
    }
}

// ---------------------------------------------------------------- small sub pages

@Composable
fun SpecTableScreen(pop: () -> Unit) {
    val c = Salt.colors
    com.aisalt.meter.ui.SubPage("본사 기준표", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SaltCard(color = c.primarySoft) {
                Text(Brand.RECIPE_VERSION + " · " + Brand.RECIPE_DEPLOYED, style = MaterialTheme.typography.titleSmall, color = c.primary)
                Text("기준값은 본사에서만 바꿀 수 있어요. 새 기준표가 배포되면 앱이 자동으로 받아요.", style = MaterialTheme.typography.bodyMedium, color = c.ink2)
            }
            Brand.menus.forEach { m2 ->
                SaltCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m2.name, style = MaterialTheme.typography.titleMedium)
                            Text(m2.desc, style = MaterialTheme.typography.bodySmall, color = c.ink2)
                        }
                        Text(com.aisalt.meter.biz.QcRules.pct(m2.targetPct), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = c.primary)
                    }
                    QcGauge(null, m2, height = 18.dp, labels = false)
                    Text("적합 ${com.aisalt.meter.biz.QcRules.range(m2)} · ${m2.bowl} · 국물 ${m2.brothMl.toInt()} mL", style = MaterialTheme.typography.bodySmall, color = c.ink2)
                }
            }
            Text("판정: 기준 ±0.05%p 안은 적합, ±0.10%p 안은 주의(서빙 가능, 보정 권장), 그 밖은 부적합(보정 후 재측정)이에요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
        }
    }
}

@Composable
fun BizHelpScreen(pop: () -> Unit) {
    com.aisalt.meter.ui.SubPage("사용법", pop) { m ->
        Column(m.verticalScroll(rememberScrollState()).padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                "1. 전용 그릇에 표시선까지 담아요" to "본사 전용 뚝배기·그릇은 크기가 같아서 국물 양을 따로 재지 않아요. 표시선까지만 맞춰 주세요.",
                "2. 메뉴를 골라요" to "메뉴마다 본사 기준 염도가 정해져 있어요. 매장에서 바꿀 값은 없어요.",
                "3. 국자로 한 번 젓고 봉을 담가요" to "봉 끝 3개가 모두 1cm 이상 잠기게 하고, 4초 동안 움직이지 마세요.",
                "4. 판정대로 처리해요" to "적합이면 그대로 내가고, 주의·부적합이면 전용 소금 스푼이나 국자로 맞춘 뒤 다시 재요.",
                "5. 결과는 자동으로 본사로 가요" to "본사 QC팀이 매장별 결과를 실시간으로 보고, 필요하면 재측정을 요청해요.",
            ).forEach { (t, b) ->
                SaltCard {
                    Text(t, style = MaterialTheme.typography.titleMedium)
                    Text(b, style = MaterialTheme.typography.bodyMedium, color = Salt.colors.ink2)
                }
            }
        }
    }
}
