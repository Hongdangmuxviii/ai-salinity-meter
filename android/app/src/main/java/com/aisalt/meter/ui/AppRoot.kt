package com.aisalt.meter.ui

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.ui.flow.FlowHost
import com.aisalt.meter.ui.kit.ProblemSheet
import com.aisalt.meter.ui.kit.StepHeader
import com.aisalt.meter.ui.theme.Salt

/** Navigation for everything outside the guided flow. Routes are joined by '|' so they survive recreation. */
private class Nav(initial: String) {
    var encoded by mutableStateOf(initial)
    val stack: List<String> get() = encoded.split('|').filter { it.isNotEmpty() }
    val top: String? get() = stack.lastOrNull()
    fun push(route: String) { encoded = (stack + route).joinToString("|") }
    fun pop() { encoded = stack.dropLast(1).joinToString("|") }
    fun clear() { encoded = "" }
}

fun bluetoothEnabled(context: Context): Boolean =
    (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true

@Composable
fun AppRoot(vm: MeterViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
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

    val navSaved = rememberSaveable { mutableStateOf("") }
    val nav = remember { Nav(navSaved.value) }
    LaunchedEffect(nav.encoded) { navSaved.value = nav.encoded }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // Surface supplies the content colour for every Text without an explicit colour. Without it
    // the default LocalContentColor is black, which was unreadable on the dark theme.
    androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = Salt.colors.ground, contentColor = Salt.colors.ink) {
    var pickedThisLaunch by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        when {
            !st.prefs.onboardingDone -> OnboardingScreen(st, vm, access)
            // Set-up finished: who is this? (first profile is created here)
            st.users.isEmpty() -> ProfileEditScreen(st, vm, editId = null, first = true, onDone = { pickedThisLaunch = true }, onBack = null)
            !pickedThisLaunch && st.users.size > 1 && st.prefs.askUserOnLaunch ->
                ProfilePickerScreen(st, vm, onPicked = { pickedThisLaunch = true }, onAdd = { pickedThisLaunch = true; nav.push("profileNew") }, onBack = null)
            st.flow != null -> FlowHost(st, vm, onOpenPot = { vm.flowClose(); nav.push("pots"); tab = 3 })
            nav.top != null -> {
                BackHandler { nav.pop() }
                SubRoute(nav.top!!, st, vm, access, push = nav::push, pop = nav::pop)
            }
            else -> MainTabs(tab, { tab = it }, st, vm, access, push = nav::push)
        }
        st.problem?.let { p ->
            ProblemSheet(
                problem = p,
                expert = st.prefs.expertMode,
                onAction = { vm.dismissProblem(); retryAfterProblem(vm, st) },
                onDismiss = vm::dismissProblem,
            )
        }
    }
    }
}

data class BleAccess(val granted: Boolean, val bluetoothOn: Boolean, val request: () -> Unit, val enable: () -> Unit)

/** The problem sheet's main button repeats whatever was interrupted. */
private fun retryAfterProblem(vm: MeterViewModel, st: com.aisalt.meter.data.MeterUiState) {
    val f = st.flow ?: return
    val code = st.problem?.code
    when {
        code == "BLE_DISCONNECTED" -> Unit
        f.step == com.aisalt.meter.data.FlowStep.VOLUME -> vm.flowScanVolume()
        f.step == com.aisalt.meter.data.FlowStep.MEASURE -> vm.flowMeasure()
        else -> Unit
    }
}

@Composable
private fun MainTabs(tab: Int, setTab: (Int) -> Unit, st: com.aisalt.meter.data.MeterUiState, vm: MeterViewModel, access: BleAccess, push: (String) -> Unit) {
    val c = Salt.colors
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(st.lastError, st.prefs.expertMode) {
        val err = st.lastError
        if (st.prefs.expertMode && err != null) {
            snack.showSnackbar(err)
            vm.clearError()
        }
    }
    Scaffold(
        containerColor = c.ground,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = c.surface, tonalElevation = 0.dp) {
                val items = listOf(
                    Triple("홈", Icons.Filled.Home, 0),
                    Triple("내 염도", Icons.Filled.Person, 1),
                    Triple("기록", Icons.AutoMirrored.Filled.List, 2),
                    Triple("설정", Icons.Filled.Settings, 3),
                )
                items.forEach { (label, icon, i) ->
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
            0 -> HomeScreen(st, vm, access, m, openHistory = { setTab(2) }, push = push)
            1 -> ReportScreen(st, vm, m, push)
            2 -> HistoryScreen(st, m)
            else -> SettingsScreen(st, vm, m, push)
        }
    }
}

/** Screens pushed on top of the tabs (pots, device, expert pages). */
@Composable
private fun SubRoute(route: String, st: com.aisalt.meter.data.MeterUiState, vm: MeterViewModel, access: BleAccess, push: (String) -> Unit, pop: () -> Unit) {
    when (route) {
        "profiles" -> ProfilePickerScreen(st, vm, onPicked = pop, onAdd = { push("profileNew") }, onBack = pop, manage = { id -> push("profileEdit:$id") })
        "profileNew" -> ProfileEditScreen(st, vm, editId = null, first = false, onDone = pop, onBack = pop)
        "pots" -> PotsScreen(st, vm, pop, push)
        "potRegister" -> PotRegisterScreen(st, vm, pop)
        "potDims" -> PotDimensionsScreen(st, vm, pop)
        "device" -> DeviceScreen(st, vm, access, pop)
        "taste" -> TasteSettingsScreen(st, vm, pop)
        "help" -> HelpScreen(pop)
        "about" -> AboutScreen(st, pop)
        "expert" -> ExpertScreen(st, vm, pop, push)
        "expert/measure" -> SubPage("측정 · 부피 상세", pop) { MeasureScreen(st, vm, it) }
        "expert/cook" -> SubPage("부피 계산 A–D", pop) { CookScreen(st, vm, it) }
        "expert/params" -> SubPage("보정값 · 정합", pop) { SetupScreen(st, vm, it) }
        "expert/connect" -> SubPage("기기 · 센서 상태", pop) { ConnectScreen(st, vm, access.granted, access.request, it) }
        "expert/log" -> SubPage("통신 로그 · 명령", pop) { LogScreen(st, vm, it) }
        else -> if (route.startsWith("profileEdit:")) {
            ProfileEditScreen(st, vm, editId = route.removePrefix("profileEdit:"), first = false, onDone = pop, onBack = pop)
        } else pop()
    }
}

/** Plain page with a back header, edge-to-edge safe. */
@Composable
fun SubPage(title: String, onBack: () -> Unit, content: @Composable (Modifier) -> Unit) {
    val c = Salt.colors
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { StepHeader(0, 0, close = false, onNav = onBack, title = title) }
        content(Modifier.weight(1f).padding(horizontal = 16.dp))
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.headlineSmall)
}
