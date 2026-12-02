package com.aisalt.meter.data

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aisalt.meter.analysis.AdditionKind
import com.aisalt.meter.analysis.AdditionRecord
import com.aisalt.meter.analysis.AdjustSession
import com.aisalt.meter.analysis.BackCalc
import com.aisalt.meter.analysis.BrothEstimate
import com.aisalt.meter.analysis.BrothEstimator
import com.aisalt.meter.analysis.BrothInputs
import com.aisalt.meter.analysis.CalPoint
import com.aisalt.meter.analysis.ColorSolidsSegmenter
import com.aisalt.meter.analysis.Container
import com.aisalt.meter.analysis.ContainerLearning
import com.aisalt.meter.analysis.ContainerProfile
import com.aisalt.meter.analysis.DepthFusion
import com.aisalt.meter.analysis.DepthSolidsResult
import com.aisalt.meter.analysis.DisplacementLedger
import com.aisalt.meter.analysis.Estimate
import com.aisalt.meter.analysis.FoodCorrection
import com.aisalt.meter.analysis.Fusion
import com.aisalt.meter.analysis.Guide
import com.aisalt.meter.analysis.GuideKind
import com.aisalt.meter.analysis.RelativeDepth
import com.aisalt.meter.analysis.RgbImage
import com.aisalt.meter.analysis.SaltGuide
import com.aisalt.meter.analysis.Segmentation
import com.aisalt.meter.analysis.SolidsAddition
import com.aisalt.meter.analysis.VolumePlan
import com.aisalt.meter.analysis.VolumePlanner
import com.aisalt.meter.ble.FoundDevice
import com.aisalt.meter.ble.LinkState
import com.aisalt.meter.ble.MeterBleManager
import com.aisalt.meter.ble.MeterScanner
import com.aisalt.meter.protocol.Commands
import com.aisalt.meter.protocol.DeviceEvent
import com.aisalt.meter.protocol.ImageAssembler
import kotlinx.coroutines.Dispatchers
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class ImageInfo(
    val bitmap: Bitmap,
    val id: Int,
    val bytes: Int,
    val width: Int?,
    val height: Int?,
    val crcOk: Boolean,
    val transferMs: Long,
)

data class AnalysisResult(
    val segmentation: Segmentation?,
    /** Overlay for the downscaled analysis image (red = solid, blue = glare). */
    val overlay: Bitmap?,
    val estimate: BrothEstimate?,
    val depth: DepthSolidsResult?,
    val depthNote: String?,
    val plan: VolumePlan?,
)

data class SessionInfo(val rounds: Int = 0, val reached: Boolean = false, val adviseManual: Boolean = false)

/** Method A in progress. */
data class LearningUi(
    val floorMm: Double,
    val depthMm: Double,
    val points: List<CalPoint>,
    val message: String?,
    val equivalentDiameterMm: Double?,
)

/** Cooking session: methods B and D. */
data class CookUi(
    val foodName: String = "기본",
    val initialLiquidMl: Double? = null,
    val solids: List<SolidsAddition> = emptyList(),
    val waitingForAfter: Boolean = false,
    val additions: List<AdditionRecord> = emptyList(),
    val lastBackCalc: Estimate? = null,
    val backCalc: Estimate? = null,
    val correction: FoodCorrection? = null,
    val message: String? = null,
)

enum class Capture { NONE, LEARN_FLOOR, LEARN_STEP, SOLIDS_BEFORE, SOLIDS_AFTER, ADDITION }

data class MeterUiState(
    val link: LinkState = LinkState.DISCONNECTED,
    val linkNote: String? = null,
    val deviceName: String? = null,
    val scanning: Boolean = false,
    val found: List<FoundDevice> = emptyList(),
    val hello: DeviceEvent.Hello? = null,
    val salinity: DeviceEvent.Salinity? = null,
    val tof: DeviceEvent.Tof? = null,
    val deviceGuide: DeviceEvent.DeviceGuide? = null,
    val deviceSettings: DeviceEvent.Settings? = null,
    val image: ImageInfo? = null,
    val imageProgress: ImageAssembler.Progress? = null,
    val analysis: AnalysisResult? = null,
    val analyzing: Boolean = false,
    /** Guide for the full remaining amount, using the planned broth volume. */
    val guide: Guide = SaltGuide.compute(null, 0.8, null),
    /** Amount to add now (split addition until a back-calculation exists). */
    val stepAmount: Double? = null,
    val session: SessionInfo = SessionInfo(),
    val settings: AppSettings = AppSettings(),
    val profiles: List<ContainerProfile> = emptyList(),
    val activeProfile: String? = null,
    val learning: LearningUi? = null,
    val cook: CookUi = CookUi(),
    val capture: Capture = Capture.NONE,
    val depthModel: String? = null,
    val lastError: String? = null,
    val log: List<String> = emptyList(),
    // ---- consumer app (design v1)
    val prefs: UserPrefs = UserPrefs(),
    val history: List<CookRecord> = emptyList(),
    val flow: FlowUi? = null,
    /** Problem to show as a sheet in the consumer UI (plain words). */
    val problem: FriendlyError? = null,
    val reconnecting: Boolean = false,
    val users: List<UserProfile> = emptyList(),
) {
    /** The person using the app now (first profile if the saved one was deleted). */
    val activeUser: UserProfile? get() = users.firstOrNull { it.id == prefs.activeUserId } ?: users.firstOrNull()
}

enum class FlowStep { FOOD, VOLUME, MEASURE, RESULT, DONE }

/** The guided "간 맞추기" session (design §4). */
data class FlowUi(
    val step: FlowStep,
    val quick: Boolean = false,
    val food: String,
    val targetPct: Double,
    val solidsPending: Boolean = false,
    val solidsAdded: Boolean = false,
    val manualBrothMl: Double? = null,
    val skippedVolume: Boolean = false,
    val volumeRequested: Boolean = false,
    val volumeScanned: Boolean = false,
    val measuring: Boolean = false,
    val measureStartedAt: Long = 0,
    val measurements: Int = 0,
    val saltAddedG: Double = 0.0,
    val waterAddedMl: Double = 0.0,
    /** Addition announced with "넣고 저었어요", sent with the next measurement. */
    val pendingKind: String? = null,
    val pendingAmount: Double? = null,
    /** Who will eat this pot (user ids). */
    val eaters: List<String> = emptyList(),
    val startedAt: Long = System.currentTimeMillis(),
    val recordId: Long = System.currentTimeMillis(),
    val savedRecord: CookRecord? = null,
)

/** Depth model packed in the APK (Depth Anything V2 Small, Apache-2.0). */
private const val BUNDLED_DEPTH_MODEL = "depth/model.onnx"

class MeterViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val cookStore = CookStore(app)
    private val userStore = UserStore(app)
    private val _state = MutableStateFlow(
        MeterUiState(
            settings = store.load(),
            profiles = cookStore.profiles(),
            activeProfile = cookStore.activeProfile(),
            cook = CookUi(foodName = cookStore.foodName()),
            prefs = userStore.load(),
            history = userStore.history(),
            users = userStore.users(),
        ),
    )
    private val adapter = (app.getSystemService(android.content.Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter
    private var connectingAddress: String? = null
    private var connectingName: String? = null
    private var userDisconnected = false
    private var reconnectJob: Job? = null
    /** Debug builds only: simulated meter for emulator testing. */
    private var virtual: VirtualMeter? = null
    private var measureTimeoutJob: Job? = null
    val state: StateFlow<MeterUiState> = _state.asStateFlow()

    private val assembler = ImageAssembler()
    private var imageStartedAt = 0L
    private var resendAttempts = 0
    private var finishedImageId = -1
    private var pendingRecheck = false
    private val session = AdjustSession(maxRounds = 3)
    private var analysisJob: Job? = null
    private var segmentation: Segmentation? = null
    private var overlay: Bitmap? = null
    private var analysisSource: Bitmap? = null
    private var relativeDepth: RelativeDepth? = null
    private var depthSource: Bitmap? = null
    private var depthEstimator: DepthEstimator? = null

    // Pending capture routing.
    private var learning: ContainerLearning? = null
    private var learnPourMl = 0.0
    private val ledger = DisplacementLedger()
    private var afterLabel = ""
    private var afterNeedsImageNewerThan = -1
    private var afterTofSeen = false
    private var pendingAddition: Pair<AdditionKind, Double>? = null
    private var additionBeforePct = 0.0
    private var lastSentBroth: Pair<Double, Double>? = null
    /** Set by a salinity event; consumed by the analysis run that completes after it. */
    private var salinityJudgementPending = false

    private val manager = MeterBleManager(
        app,
        onLine = ::onLine,
        onImagePacket = ::onImagePacket,
        onState = { s, note -> onLinkState(s, note) },
    )

    private val scanner = MeterScanner(app) { found ->
        _state.update { st ->
            val others = st.found.filterNot { it.device.address == found.device.address }
            st.copy(found = (others + found).sortedByDescending { it.rssi })
        }
    }

    init {
        _state.update { it.copy(cook = it.cook.copy(correction = correctionFor(it.cook.foodName))) }
        // The APK bundles Depth Anything V2 Small (assets/depth/model.onnx). On first launch it is
        // copied to files/depth/model.onnx, the same place "깊이 모델 가져오기" writes to, so an
        // imported model still replaces it.
        viewModelScope.launch {
            withContext(Dispatchers.IO) { installBundledDepthModel() }
            loadDepthModel()
        }
    }

    private fun installBundledDepthModel() {
        val app = getApplication<Application>()
        val target = DepthEstimator.modelFile(app.filesDir)
        if (target.exists() && target.length() > 0) return
        // Builds made with -PskipDepthModel carry no model: fall back quietly to the ToF method.
        if (runCatching { app.assets.list("depth")?.contains("model.onnx") == true }.getOrDefault(false).not()) return
        runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "model.onnx.part")
            app.assets.open(BUNDLED_DEPTH_MODEL).use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 20) } }
            if (!tmp.renameTo(target)) error("rename failed")
        }.onFailure { e -> _state.update { it.copy(lastError = "내장 깊이 모델 설치 실패: ${e.message}") } }
    }

    // ------------------------------------------------------------ connection

    fun startScan() {
        _state.update { it.copy(found = emptyList()) }
        val ok = scanner.start()
        _state.update { it.copy(scanning = ok, lastError = if (ok) null else "Bluetooth off or unavailable") }
    }

    fun stopScan() {
        scanner.stop()
        _state.update { it.copy(scanning = false) }
    }

    fun connect(device: FoundDevice) {
        stopScan()
        connectDevice(device.device, device.name)
    }

    private fun connectDevice(device: android.bluetooth.BluetoothDevice, name: String?) {
        userDisconnected = false
        connectingAddress = device.address
        connectingName = name
        _state.update { it.copy(deviceName = name, link = LinkState.CONNECTING) }
        viewModelScope.launch {
            runCatching { manager.connectTo(device) }
                .onFailure { e -> _state.update { it.copy(link = LinkState.FAILED, lastError = "connect: ${e.message}") } }
        }
    }

    /** Debug builds: run the whole app against [VirtualMeter] (no Bluetooth needed). */
    fun connectVirtual() {
        stopScan()
        reconnectJob?.cancel()
        userDisconnected = false
        connectingAddress = null
        virtual = VirtualMeter(viewModelScope, ::onLine, ::onImagePacket)
        _state.update { it.copy(deviceName = "가상 염도계 (DEMO)") }
        onLinkState(LinkState.READY, "virtual")
        virtual?.hello()
    }

    val isVirtual: Boolean get() = virtual != null

    /** Debug: lift the virtual probe out of the soup to see the NO_CONTACT sheet. */
    fun toggleVirtualProbe(): Boolean {
        val v = virtual ?: return false
        v.probeInLiquid = !v.probeInLiquid
        return v.probeInLiquid
    }

    fun disconnect() {
        if (virtual != null) {
            virtual = null
            onLinkState(LinkState.DISCONNECTED, "virtual")
            return
        }
        userDisconnected = true
        reconnectJob?.cancel()
        _state.update { it.copy(reconnecting = false) }
        viewModelScope.launch { runCatching { manager.disconnectNow() } }
    }

    /** Called by the UI once Bluetooth permissions are granted: reconnects to the last meter. */
    fun onPermissionsGranted() {
        val st = _state.value
        val address = st.prefs.lastDeviceAddress ?: return
        if (virtual != null) return
        if (st.link == LinkState.READY || st.link == LinkState.CONNECTING || userDisconnected) return
        reconnectTo(address)
    }

    private fun reconnectTo(address: String) {
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull() ?: return
        if (adapter?.isEnabled != true) return
        connectDevice(device, _state.value.prefs.lastDeviceName)
    }

    /** "다른 기기 연결": forget the saved meter and search again. */
    fun forgetDevice() {
        disconnect()
        updatePrefs { it.copy(lastDeviceAddress = null, lastDeviceName = null) }
        startScan()
    }

    private fun onLinkState(s: LinkState, note: String?) {
        _state.update { it.copy(link = s, linkNote = note) }
        when (s) {
            LinkState.READY -> {
                reconnectJob?.cancel()
                _state.update { it.copy(reconnecting = false, problem = it.problem?.takeIf { p -> p.code != "BLE_DISCONNECTED" }) }
                val address = connectingAddress
                if (address != null) {
                    updatePrefs { it.copy(lastDeviceAddress = address, lastDeviceName = connectingName ?: it.lastDeviceName) }
                }
                if (_state.value.flow != null) applyToDevice()
            }
            LinkState.DISCONNECTED, LinkState.FAILED -> {
                pendingRecheck = false
                setCapture(Capture.NONE)
                measureTimeoutJob?.cancel()
                val flow = _state.value.flow
                if (flow != null && (flow.measuring || flow.volumeRequested)) {
                    _state.update { it.copy(flow = flow.copy(measuring = false, volumeRequested = false), problem = Wording.disconnected()) }
                }
                scheduleReconnect()
            }
            else -> Unit
        }
    }

    private fun scheduleReconnect() {
        val address = _state.value.prefs.lastDeviceAddress ?: return
        if (userDisconnected || reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            _state.update { it.copy(reconnecting = true) }
            var delayMs = 2_000L
            while (_state.value.link != LinkState.READY && !userDisconnected) {
                kotlinx.coroutines.delay(delayMs)
                if (_state.value.link == LinkState.DISCONNECTED || _state.value.link == LinkState.FAILED) reconnectTo(address)
                delayMs = (delayMs * 2).coerceAtMost(15_000L)
                kotlinx.coroutines.delay(8_000L)
            }
            _state.update { it.copy(reconnecting = false) }
        }
    }

    // ------------------------------------------------------------ everyday preferences & history

    fun updatePrefs(transform: (UserPrefs) -> UserPrefs) {
        val next = transform(_state.value.prefs)
        userStore.save(next)
        _state.update { it.copy(prefs = next) }
    }

    fun completeOnboarding() = updatePrefs { it.copy(onboardingDone = true) }

    fun setExpertMode(on: Boolean) = updatePrefs { it.copy(expertMode = on) }

    fun dismissProblem() = _state.update { it.copy(problem = null) }

    fun clearHistory() {
        userStore.clearHistory()
        _state.update { it.copy(history = emptyList()) }
    }

    fun myTargetFor(food: String): Double? {
        val uid = _state.value.activeUser?.id
        return UserStore.myTarget(_state.value.history.filter { it.food == food && (uid == null || it.userId == uid) })
    }

    private fun baseTarget(): Double = _state.value.activeUser?.defaultTargetPct ?: _state.value.prefs.defaultTargetPct

    // ------------------------------------------------------------ people (salt profiles)

    fun addUser(name: String, colorIndex: Int, targetPct: Double): String {
        val id = "u" + System.currentTimeMillis().toString(36)
        val first = _state.value.users.isEmpty()
        val list = _state.value.users + UserProfile(id, name.trim().ifEmpty { "나" }, colorIndex, targetPct, System.currentTimeMillis())
        userStore.saveUsers(list)
        val history = if (first) userStore.adoptOrphans(id) else _state.value.history
        _state.update { it.copy(users = list, history = history) }
        selectUser(id)
        return id
    }

    fun updateUser(profile: UserProfile) {
        val list = _state.value.users.map { if (it.id == profile.id) profile else it }
        userStore.saveUsers(list)
        _state.update { it.copy(users = list) }
    }

    fun deleteUser(id: String) {
        if (_state.value.users.size <= 1) return
        val list = _state.value.users.filterNot { it.id == id }
        userStore.saveUsers(list)
        _state.update { it.copy(users = list) }
        if (_state.value.prefs.activeUserId == id) selectUser(list.first().id)
    }

    fun selectUser(id: String) = updatePrefs { it.copy(activeUserId = id) }

    fun setAskUserOnLaunch(on: Boolean) = updatePrefs { it.copy(askUserOnLaunch = on) }

    // ------------------------------------------------------------ guided flow (design §4)

    fun startFlow() {
        val food = _state.value.cook.foodName.takeIf { it != "기본" } ?: Wording.foods.first()
        newCookSession()
        val target = myTargetFor(food) ?: baseTarget()
        setFoodName(food)
        updateSettings { it.copy(targetPct = target) }
        val me = listOfNotNull(_state.value.activeUser?.id)
        _state.update { it.copy(flow = FlowUi(step = FlowStep.FOOD, food = food, targetPct = target, eaters = me), problem = null) }
    }

    /** "염도만 빠르게 재기": measure straight away with the current target. */
    fun startQuickMeasure() {
        val target = baseTarget()
        updateSettings { it.copy(targetPct = target) }
        _state.update {
            it.copy(flow = FlowUi(step = FlowStep.MEASURE, quick = true, food = it.cook.foodName, targetPct = target, skippedVolume = true, eaters = listOfNotNull(it.activeUser?.id)), problem = null)
        }
    }

    /** From a quick result into the full guided flow, keeping the measured salinity. */
    fun quickToFull() {
        val f = _state.value.flow ?: return
        _state.update { it.copy(flow = f.copy(quick = false, step = FlowStep.FOOD)) }
    }

    fun flowChooseFood(food: String) {
        val name = food.trim().ifEmpty { return }
        setFoodName(name)
        val target = myTargetFor(name) ?: baseTarget()
        flowChooseTarget(target)
        _state.update { st -> st.copy(flow = st.flow?.copy(food = name, targetPct = target)) }
    }

    fun flowChooseTarget(pct: Double) {
        updateSettings { it.copy(targetPct = pct) }
        _state.update { st -> st.copy(flow = st.flow?.copy(targetPct = pct)) }
        if (_state.value.link == LinkState.READY) send(Commands.target(pct))
    }

    fun flowGoTo(step: FlowStep) {
        _state.update { st -> st.copy(flow = st.flow?.copy(step = step)) }
    }

    /** ① → ②: push target/container to the device; the scan starts when the user holds the meter in place. */
    fun flowStartVolume() {
        if (_state.value.flow?.quick == true) quickToFull()
        if (_state.value.link == LinkState.READY) applyToDevice()
        _state.update { st ->
            st.copy(flow = st.flow?.copy(step = FlowStep.VOLUME, skippedVolume = false, manualBrothMl = null, volumeScanned = false))
        }
    }

    fun flowScanVolume() {
        if (_state.value.link != LinkState.READY) return
        _state.update { st -> st.copy(flow = st.flow?.copy(volumeRequested = true), problem = null) }
        scan()
    }

    fun flowSetManualBroth(ml: Double?) {
        _state.update { st -> st.copy(flow = st.flow?.copy(manualBrothMl = ml?.takeIf { it > 0 }, skippedVolume = false)) }
        reanalyze(resegment = false)
    }

    fun flowSetSolidsPending(pending: Boolean) {
        _state.update { st -> st.copy(flow = st.flow?.copy(solidsPending = pending)) }
    }

    /** ② → ③. Skipping the volume makes the guide per litre. */
    fun flowConfirmVolume(skip: Boolean = false) {
        val f = _state.value.flow ?: return
        if (skip) _state.update { it.copy(flow = f.copy(skippedVolume = true, manualBrothMl = null)) }
        if (!skip && f.solidsPending && f.manualBrothMl == null) solidsBefore()
        val salinityKnown = _state.value.salinity?.pct != null && f.measurements > 0
        if (salinityKnown) {
            flowGoTo(FlowStep.RESULT)
            reanalyze(resegment = false)
        } else {
            _state.update { st -> st.copy(flow = st.flow?.copy(step = FlowStep.MEASURE, measuring = false)) }
        }
    }

    /**
     * ③: measure now (the user has dipped the probe). After "넣고 저었어요" the pending
     * addition is sent with the re-measurement so the broth volume can be back-calculated.
     */
    fun flowMeasure() {
        val st = _state.value
        val f = st.flow ?: return
        if (st.link != LinkState.READY) {
            _state.update { it.copy(problem = Wording.disconnected()) }
            return
        }
        val kind = f.pendingKind?.let { runCatching { AdditionKind.valueOf(it) }.getOrNull() }
        val amount = f.pendingAmount
        when {
            kind != null && amount != null && amount > 0 && st.salinity?.pct != null -> {
                _state.update {
                    it.copy(
                        flow = f.copy(
                            pendingKind = null, pendingAmount = null,
                            saltAddedG = f.saltAddedG + if (kind == AdditionKind.SALT) amount else 0.0,
                            waterAddedMl = f.waterAddedMl + if (kind == AdditionKind.WATER) amount else 0.0,
                        ),
                    )
                }
                markMeasuring()
                recordAddition(kind, amount)
            }
            f.measurements > 0 -> {
                markMeasuring()
                recheck()
            }
            else -> {
                markMeasuring()
                measure()
            }
        }
    }

    /** ④ → ③: the user added the suggested (or a corrected) amount and is mixing. */
    fun flowAdded(amountOverride: Double? = null) {
        val st = _state.value
        val f = st.flow ?: return
        val kind = when (st.guide.kind) {
            GuideKind.ADD_SALT -> AdditionKind.SALT
            GuideKind.ADD_WATER -> AdditionKind.WATER
            else -> null
        }
        val amount = amountOverride ?: st.stepAmount
        val usable = kind != null && amount != null && amount > 0 && !st.guide.perLiter
        _state.update {
            it.copy(
                flow = f.copy(
                    step = FlowStep.MEASURE, measuring = false,
                    pendingKind = if (usable) kind!!.name else null,
                    pendingAmount = if (usable) amount else null,
                ),
            )
        }
    }

    /** "건더기 넣었어요": B after-measurement (ToF + photo) during the session. */
    fun flowSolidsAdded() {
        if (!ledger.waitingForAfter) return
        solidsAfter("건더기")
        _state.update { st -> st.copy(flow = st.flow?.copy(solidsPending = false, solidsAdded = true)) }
    }

    fun flowFinish() {
        val st = _state.value
        val f = st.flow ?: return
        val record = CookRecord(
            id = f.recordId,
            food = f.food,
            epochMs = System.currentTimeMillis(),
            finalPct = st.salinity?.pct,
            targetPct = f.targetPct,
            saltAddedG = f.saltAddedG,
            waterAddedMl = f.waterAddedMl,
            brothMl = f.manualBrothMl ?: st.analysis?.plan?.final?.valueMl,
            rounds = f.measurements,
            measureOnly = f.quick,
            durationMs = System.currentTimeMillis() - f.startedAt,
            userId = st.activeUser?.id,
            eaters = f.eaters,
        )
        val list = userStore.upsert(record)
        _state.update { it.copy(history = list, flow = f.copy(step = FlowStep.DONE, savedRecord = record)) }
    }

    fun flowRate(rating: Int) {
        val st = _state.value
        val record = st.flow?.savedRecord ?: return
        val updated = record.copy(rating = rating)
        val list = userStore.upsert(updated)
        _state.update { it.copy(history = list, flow = it.flow?.copy(savedRecord = updated)) }
    }

    /** Quick measurement saved as a meal someone ate (e.g. soup eaten out). */
    fun flowQuickSave(food: String) {
        val f = _state.value.flow ?: return
        _state.update { it.copy(flow = f.copy(food = food.trim().ifEmpty { "국물" })) }
        flowFinish()
    }

    /** Done screen: who ate this pot (updates the saved record). */
    fun flowSetEaters(ids: List<String>) {
        val st = _state.value
        val f = st.flow ?: return
        val record = f.savedRecord?.copy(eaters = ids)
        val list = record?.let { userStore.upsert(it) } ?: st.history
        _state.update { it.copy(history = list, flow = f.copy(eaters = ids, savedRecord = record ?: f.savedRecord)) }
    }

    fun flowClose() {
        measureTimeoutJob?.cancel()
        _state.update { it.copy(flow = null, problem = null) }
    }

    private fun markMeasuring() {
        _state.update { st ->
            st.copy(
                flow = st.flow?.copy(step = FlowStep.MEASURE, measuring = true, measureStartedAt = System.currentTimeMillis()),
                problem = null,
            )
        }
        measureTimeoutJob?.cancel()
        measureTimeoutJob = viewModelScope.launch {
            kotlinx.coroutines.delay(20_000L)
            val f = _state.value.flow
            if (f != null && f.measuring) {
                _state.update {
                    it.copy(
                        flow = f.copy(measuring = false),
                        problem = FriendlyError(
                            "기기가 응답하지 않아요",
                            "기기 화면이 켜져 있는지 확인하고 다시 재 주세요. 기기 버튼으로 잰 값도 앱에 함께 들어와요.",
                            "다시 재기", "TIMEOUT",
                        ),
                    )
                }
            }
        }
    }

    /** Routes a salinity event into the guided flow. */
    private fun flowOnSalinity(e: DeviceEvent.Salinity) {
        val f = _state.value.flow ?: return
        measureTimeoutJob?.cancel()
        val problem = Wording.salinityProblem(e.span, e.pct, e.unstable)
        if (problem != null) {
            _state.update { it.copy(flow = f.copy(measuring = false), problem = problem) }
            return
        }
        _state.update {
            it.copy(flow = f.copy(measuring = false, measurements = f.measurements + 1, step = if (f.step == FlowStep.DONE) FlowStep.DONE else FlowStep.RESULT))
        }
    }

    // ------------------------------------------------------------ commands

    fun send(command: String) {
        if (command.isBlank()) return
        appendLog("> $command")
        virtual?.let { it.handle(command); return }
        viewModelScope.launch {
            runCatching { manager.send(command) }
                .onFailure { e -> _state.update { it.copy(lastError = "send '$command': ${e.message}") } }
        }
    }

    /** S100/S300: salinity only; starts a new adjustment round count. */
    fun measure() {
        pendingRecheck = false
        session.reset()
        send(Commands.MEASURE)
    }

    /** S200: ToF depth map + photo. */
    fun scan() = send(Commands.scan(_state.value.settings.photoSize))

    fun tofOnly() = send(Commands.TOF)

    /** S700 without recording an amount. Prefer [recordAddition]. */
    fun recheck() {
        pendingRecheck = true
        send(Commands.TOF)
        send(Commands.RECHECK)
    }

    /** Empty container in place: device stores Dfloor from its ToF. */
    fun captureFloorOnDevice() = send(Commands.FLOOR_FROM_TOF)

    /** Pushes target, container and the planned broth volume so the OLED guide matches the app. */
    fun applyToDevice() {
        val st = _state.value
        val s = st.settings
        send(Commands.target(s.targetPct))
        if (st.activeProfile == null) {
            Commands.bowl(s.container)?.let(::send)
            s.floorMm?.let { send(Commands.floor(it)) }
        }
        lastSentBroth = null
        syncBrothToDevice(force = true)
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value.settings)
        store.save(next)
        _state.update { it.copy(settings = next) }
        reanalyze(resegment = true)
    }

    fun clearError() = _state.update { it.copy(lastError = null) }

    // ------------------------------------------------------------ A: container learning

    fun startContainerLearning() {
        learning = null
        _state.update { it.copy(learning = null) }
        setCapture(Capture.LEARN_FLOOR)
        send(Commands.TOF)
    }

    fun learnPour(ml: Double) {
        if (learning == null || ml <= 0) return
        learnPourMl = ml
        setCapture(Capture.LEARN_STEP)
        send(Commands.TOF)
    }

    fun learnUndo() {
        learning?.undo()
        publishLearning(null)
    }

    fun saveLearnedContainer(name: String) {
        val profile = learning?.profile(name.trim().ifEmpty { "용기" }) ?: return
        cookStore.saveProfile(profile)
        cookStore.setActiveProfile(profile.name)
        learning = null
        _state.update {
            it.copy(learning = null, profiles = cookStore.profiles(), activeProfile = profile.name)
        }
        reanalyze(resegment = false)
    }

    fun cancelLearning() {
        learning = null
        setCapture(Capture.NONE)
        _state.update { it.copy(learning = null) }
    }

    fun setActiveProfile(name: String?) {
        cookStore.setActiveProfile(name)
        _state.update { it.copy(activeProfile = name) }
        reanalyze(resegment = false)
    }

    fun deleteProfile(name: String) {
        cookStore.deleteProfile(name)
        _state.update { it.copy(profiles = cookStore.profiles(), activeProfile = cookStore.activeProfile()) }
        reanalyze(resegment = false)
    }

    private fun publishLearning(message: String?) {
        val l = learning
        _state.update {
            it.copy(
                learning = l?.let { x ->
                    LearningUi(x.floorMm, x.depthMm, x.points.toList(), message, x.lastEquivalentDiameterMm())
                },
            )
        }
    }

    // ------------------------------------------------------------ B + D: cooking session

    fun newCookSession() {
        ledger.clear()
        session.reset()
        pendingAddition = null
        pendingRecheck = false
        lastSentBroth = null
        setCapture(Capture.NONE)
        _state.update { it.copy(cook = CookUi(foodName = it.cook.foodName, correction = it.cook.correction)) }
        send(Commands.BROTH_CLEAR)
        reanalyze(resegment = false)
    }

    fun setFoodName(name: String) {
        val food = name.trim().ifEmpty { "기본" }
        cookStore.setFoodName(food)
        _state.update { it.copy(cook = it.cook.copy(foodName = food, correction = correctionFor(food))) }
        reanalyze(resegment = false)
    }

    /** B: surface before adding solids (also records the pre-cooking liquid the first time). */
    fun solidsBefore() {
        setCapture(Capture.SOLIDS_BEFORE)
        send(Commands.TOF)
    }

    /** B: surface (and photo) right after adding solids. */
    fun solidsAfter(label: String) {
        if (!ledger.waitingForAfter) return
        afterLabel = label.trim().ifEmpty { "건더기" }
        afterTofSeen = false
        afterNeedsImageNewerThan = if (_state.value.hello?.camera == true) (_state.value.image?.id ?: -1) else Int.MAX_VALUE
        setCapture(Capture.SOLIDS_AFTER)
        if (afterNeedsImageNewerThan == Int.MAX_VALUE) send(Commands.TOF)
        else send(Commands.scan(_state.value.settings.photoSize))
    }

    /** D: the user added [amount] (g salt / mL water) and mixed; re-measure and back-calculate. */
    fun recordAddition(kind: AdditionKind, amount: Double) {
        val before = _state.value.salinity?.pct
        if (before == null || amount <= 0) {
            _state.update { it.copy(lastError = "염도를 먼저 측정하고 투입량을 입력하세요") }
            return
        }
        pendingAddition = kind to amount
        additionBeforePct = before
        virtual?.applyAddition(kind.name, amount)
        pendingRecheck = true
        setCapture(Capture.ADDITION)
        send(Commands.TOF)
        send(Commands.RECHECK)
    }

    // ------------------------------------------------------------ C: depth model

    fun importDepthModel(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val target = DepthEstimator.modelFile(getApplication<Application>().filesDir)
                    target.parentFile?.mkdirs()
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
                        target.outputStream().use { input.copyTo(it) }
                    }
                }.isSuccess
            }
            if (!ok) _state.update { it.copy(lastError = "모델 파일을 복사하지 못했습니다") }
            loadDepthModel()
            relativeDepth = null
            reanalyze(resegment = true)
        }
    }

    private fun loadDepthModel() {
        depthEstimator?.close()
        depthEstimator = null
        val file = DepthEstimator.modelFile(getApplication<Application>().filesDir)
        if (file.exists()) {
            depthEstimator = runCatching { DepthEstimator(file) }
                .onFailure { e -> _state.update { it.copy(lastError = "깊이 모델 로드 실패: ${e.message}") } }
                .getOrNull()
        }
        _state.update { it.copy(depthModel = depthEstimator?.description) }
    }

    // ------------------------------------------------------------ device events

    private fun onLine(line: String) {
        appendLog(line)
        when (val e = DeviceEvent.parse(line)) {
            is DeviceEvent.Hello -> {
                _state.update { it.copy(hello = e) }
                if (!e.timeSet) send(Commands.time(System.currentTimeMillis() / 1000))
            }
            is DeviceEvent.Salinity -> onSalinity(e)
            is DeviceEvent.Tof -> {
                _state.update { it.copy(tof = e) }
                onTofCapture(e)
                _state.value.flow?.let { f ->
                    if (f.volumeRequested) _state.update { it.copy(flow = f.copy(volumeRequested = false, volumeScanned = true)) }
                }
                reanalyze(resegment = false)
            }
            is DeviceEvent.DeviceGuide -> _state.update { it.copy(deviceGuide = e) }
            is DeviceEvent.Settings -> {
                _state.update { it.copy(deviceSettings = e) }
                val deviceFloor = e.double("floorMm")
                if (deviceFloor != null && _state.value.settings.floorMm != deviceFloor) {
                    updateSettings { it.copy(floorMm = deviceFloor) }
                }
            }
            is DeviceEvent.ImageBegin -> {
                assembler.begin(e)
                imageStartedAt = System.currentTimeMillis()
                resendAttempts = 0
                _state.update { it.copy(imageProgress = assembler.progress()) }
                tryFinishImage()
            }
            is DeviceEvent.ImageEnd -> {
                if (!tryFinishImage()) requestMissingChunks()
            }
            is DeviceEvent.Error -> {
                _state.update { it.copy(lastError = "${e.op}: ${e.code} ${e.msg ?: ""}") }
                val f = _state.value.flow
                if (f != null && e.op != "photo" && (f.measuring || f.volumeRequested)) {
                    measureTimeoutJob?.cancel()
                    _state.update {
                        it.copy(flow = f.copy(measuring = false, volumeRequested = false), problem = Wording.deviceError(e.op, e.code))
                    }
                }
                // A failed photo must not leave the "after" capture waiting forever.
                if (_state.value.capture == Capture.SOLIDS_AFTER && e.op == "photo") afterNeedsImageNewerThan = Int.MAX_VALUE
            }
            else -> Unit
        }
    }

    private fun onSalinity(e: DeviceEvent.Salinity) {
        _state.update { it.copy(salinity = e) }
        val addition = pendingAddition
        if (addition != null && e.pct != null) {
            pendingAddition = null
            applyBackCalculation(AdditionRecord(addition.first.name, addition.second, additionBeforePct, e.pct, System.currentTimeMillis()))
        }
        if (_state.value.capture == Capture.ADDITION) setCapture(Capture.NONE)
        salinityJudgementPending = true
        flowOnSalinity(e)
        reanalyze(resegment = false)
    }

    /** D: back-calculate, carry the previous estimate forward, fuse, and learn. */
    private fun applyBackCalculation(record: AdditionRecord) {
        val cook = _state.value.cook
        val st = _state.value
        val estimate = BackCalc.brothAfter(record, st.settings.saltK)
        val carried = cook.backCalc?.let { prev ->
            if (record.additionKind == AdditionKind.WATER) {
                val v = prev.valueMl + record.amount
                Estimate(v, prev.sigmaMl / v, prev.source)
            } else prev
        }
        var correction = cook.correction
        val message: String
        val fused: Estimate?
        if (estimate != null) {
            fused = Fusion.combine(listOfNotNull(carried, estimate))
            val raw = st.analysis?.plan?.cameraTofRaw
            if (raw != null) {
                correction = (correction ?: FoodCorrection(cook.foodName)).observe(estimate, raw)
                cookStore.saveCorrection(correction)
            }
            message = "역산 국물량 %.0f mL (±%.0f%%)".format(estimate.valueMl, estimate.relSigma * 100)
        } else {
            fused = carried
            message = "염도 변화가 작아 역산하지 않았습니다 (투입량을 늘리면 정확해집니다)"
        }
        _state.update {
            it.copy(
                cook = it.cook.copy(
                    additions = it.cook.additions + record,
                    lastBackCalc = estimate ?: it.cook.lastBackCalc,
                    backCalc = fused,
                    correction = correction,
                    message = message,
                ),
            )
        }
    }

    /** Routes a ToF frame to the capture the user started. */
    private fun onTofCapture(e: DeviceEvent.Tof) {
        val grid = e.grid
        if (grid.size != 64) return
        val center = BrothEstimator.estimate(
            BrothInputs(grid, null, Container.Rect(1.0, 1.0, 1.0), null),
        ).surfaceMm
        when (_state.value.capture) {
            Capture.LEARN_FLOOR -> {
                setCapture(Capture.NONE)
                if (center == null) return publishLearning("ToF 유효 영역이 부족합니다")
                learning = ContainerLearning(center, _state.value.settings.depthMm)
                publishLearning("바닥 거리 %.1f mm 저장. 계량한 물을 붓고 '물 부음'을 누르세요".format(center))
            }
            Capture.LEARN_STEP -> {
                setCapture(Capture.NONE)
                val l = learning ?: return
                if (center == null) return publishLearning("ToF 유효 영역이 부족합니다")
                when (val r = l.addStep(learnPourMl, center)) {
                    is ContainerLearning.StepResult.Added ->
                        publishLearning("높이 %.1f mm, 누적 %.0f mL".format(r.point.heightMm, r.point.volumeMl))
                    is ContainerLearning.StepResult.Rejected -> publishLearning("거부: ${r.reason}")
                }
            }
            Capture.SOLIDS_BEFORE -> {
                setCapture(Capture.NONE)
                val (container, floor) = activeContainer()
                if (center == null || floor == null) {
                    cookMessage("바닥 기준거리 또는 ToF 값이 없습니다")
                    return
                }
                ledger.markBefore(container, floor - center)
                publishLedger("넣기 전 수면 높이 %.1f mm. 건더기를 넣고 '넣은 후 측정'을 누르세요".format(floor - center))
            }
            Capture.SOLIDS_AFTER -> afterTofSeen = true
            else -> Unit
        }
    }

    /** Finishes B once both the ToF and (if a camera exists) the new photo are analysed. */
    private fun maybeFinishSolidsAfter(estimate: BrothEstimate?, seg: Segmentation?) {
        if (_state.value.capture != Capture.SOLIDS_AFTER || !afterTofSeen) return
        val imageReady = afterNeedsImageNewerThan == Int.MAX_VALUE ||
            (_state.value.image?.id ?: -1) > afterNeedsImageNewerThan
        if (!imageReady || estimate?.fillMm == null) return
        setCapture(Capture.NONE)
        val (container, _) = activeContainer()
        val entry = ledger.markAfter(container, estimate.fillMm, afterLabel, seg?.alpha, System.currentTimeMillis())
        publishLedger(entry?.let { "'${it.label}' 변위 %.0f mL".format(it.displacedMl) } ?: "넣기 전 측정이 없습니다")
        reanalyze(resegment = false)
    }

    private fun publishLedger(message: String) {
        _state.update {
            it.copy(
                cook = it.cook.copy(
                    initialLiquidMl = ledger.initialLiquidMl,
                    solids = ledger.additions.toList(),
                    waitingForAfter = ledger.waitingForAfter,
                    message = message,
                ),
            )
        }
    }

    private fun cookMessage(message: String) = _state.update { it.copy(cook = it.cook.copy(message = message)) }

    private fun setCapture(c: Capture) = _state.update { it.copy(capture = c) }

    private fun correctionFor(food: String) = cookStore.corrections().firstOrNull { it.food == food }

    private fun activeContainer(): Pair<Container, Double?> {
        val st = _state.value
        val profile = st.profiles.firstOrNull { it.name == st.activeProfile }
        return if (profile != null) profile.container() to profile.floorMm
        else st.settings.container to (st.settings.floorMm ?: st.tof?.floorMm)
    }

    // ------------------------------------------------------------ image transfer

    private fun onImagePacket(packet: ByteArray) {
        if (!assembler.accept(packet)) return
        val p = assembler.progress() ?: return
        val step = maxOf(1, p.total / 20)
        if (p.received % step == 0 || p.received == p.total) _state.update { it.copy(imageProgress = p) }
        tryFinishImage()
    }

    private fun requestMissingChunks() {
        val meta = assembler.current ?: return
        val missing = assembler.missing()
        if (missing.isEmpty()) return
        if (resendAttempts >= 3 || missing.size > 200) {
            _state.update { it.copy(lastError = "image ${meta.id}: ${missing.size} chunks missing") }
            return
        }
        resendAttempts++
        Commands.resendChunks(meta.id, missing).forEach(::send)
    }

    private fun tryFinishImage(): Boolean {
        val meta = assembler.current ?: return false
        if (!assembler.isComplete) return false
        if (finishedImageId == meta.id) return true
        finishedImageId = meta.id
        val crcOk = assembler.crcMatches() == true
        val bytes = assembler.result()
        val elapsed = System.currentTimeMillis() - imageStartedAt
        if (bytes == null) {
            _state.update { it.copy(lastError = "image ${meta.id}: CRC mismatch") }
            return true
        }
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
            if (bitmap == null) {
                _state.update { it.copy(lastError = "image ${meta.id}: JPEG decode failed") }
                return@launch
            }
            _state.update {
                it.copy(image = ImageInfo(bitmap, meta.id, bytes.size, meta.width, meta.height, crcOk, elapsed))
            }
            reanalyze(resegment = true)
        }
        return true
    }

    // ------------------------------------------------------------ analysis (S400 - S600, A-D)

    private fun reanalyze(resegment: Boolean) {
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            val st = _state.value
            val s = st.settings
            _state.update { it.copy(analyzing = true) }
            val bitmap = st.image?.bitmap
            withContext(Dispatchers.Default) {
                if (bitmap != null && (resegment || segmentation == null || analysisSource !== bitmap)) {
                    val small = scaleForAnalysis(bitmap)
                    val pixels = IntArray(small.width * small.height)
                    small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
                    val seg = ColorSolidsSegmenter(deltaEThreshold = s.deltaEThreshold)
                        .segment(RgbImage(small.width, small.height, pixels), s.bowl)
                    segmentation = seg
                    overlay = overlayBitmap(seg)
                    analysisSource = bitmap
                }
                // C: relative depth once per photo.
                val estimator = depthEstimator
                if (bitmap != null && estimator != null && depthSource !== bitmap) {
                    relativeDepth = runCatching { estimator.estimate(bitmap) }.getOrNull()
                    depthSource = bitmap
                }
            }
            val (container, floor) = activeContainer()
            val grid = st.tof?.grid
            var depthResult: DepthSolidsResult? = null
            var depthNote: String? = null
            val estimate = if (grid != null && grid.size == 64) {
                withContext(Dispatchers.Default) {
                    val seg = segmentation
                    val rel = relativeDepth
                    if (rel != null && seg != null) {
                        val fit = DepthFusion.fit(rel, grid, s.registration)
                        if (fit == null) depthNote = "깊이 지도 스케일 맞춤 실패 (유효 ToF 존 부족 또는 깊이 변화 없음)"
                        else depthResult = DepthFusion.solidsAboveSurface(rel, fit, seg, s.registration)
                    } else if (depthEstimator == null) {
                        depthNote = "깊이 모델 없음: 8×8 ToF 돌출식 사용"
                    }
                    BrothEstimator.estimate(
                        BrothInputs(
                            tofGrid = grid,
                            floorMm = floor,
                            container = container,
                            segmentation = seg,
                            registration = s.registration,
                            solids = s.solids,
                        ),
                    )
                }
            } else null

            val cook = _state.value.cook
            val plan = VolumePlanner.plan(
                total = estimate?.totalMl,
                calibratedContainer = container is Container.Calibrated,
                displacementMl = if (ledger.additions.isNotEmpty()) ledger.totalSolidsMl else null,
                depthSolidsMl = depthResult?.let { it.aboveSurfaceMl * s.solids.gammaProtrusion },
                areaSolidsMl = estimate?.solidsAreaMl,
                tofSolidsMl = estimate?.solidsProtrusionMl,
                correction = cook.correction?.takeIf { it.count > 0 },
                backCalc = cook.backCalc,
            )
            val flow = _state.value.flow
            val broth = when {
                flow?.manualBrothMl != null -> flow.manualBrothMl
                flow?.skippedVolume == true && cook.backCalc == null -> null
                else -> plan.final?.valueMl ?: estimate?.brothMl
            }
            val pct = _state.value.salinity?.pct
            val guide = SaltGuide.compute(pct, s.targetPct, broth, s.saltK)
            val step = when {
                guide.amount == null || guide.kind == GuideKind.ON_TARGET -> guide.amount
                cook.backCalc == null -> guide.amount * plan.firstStepRatio
                else -> guide.amount
            }
            val judged = salinityJudgementPending && pct != null
            if (judged) {
                salinityJudgementPending = false
                if (pendingRecheck) {
                    session.onRemeasured(guide)
                    pendingRecheck = false
                } else if (session.rounds == 0) {
                    session.onFirstMeasurement(guide)
                }
            }
            _state.update {
                it.copy(
                    analysis = AnalysisResult(segmentation, overlay, estimate, depthResult, depthNote, plan),
                    guide = guide,
                    stepAmount = step,
                    session = SessionInfo(session.rounds, session.reached, session.adviseManual),
                    analyzing = false,
                )
            }
            maybeFinishSolidsAfter(estimate, segmentation)
            if (judged) syncBrothToDevice(force = false)
        }
    }

    /** Keeps the device OLED guide on the app's broth volume and split ratio. */
    private fun syncBrothToDevice(force: Boolean) {
        if (_state.value.link != LinkState.READY) return
        val plan = _state.value.analysis?.plan ?: return
        val broth = plan.final?.valueMl ?: return
        val ratio = if (_state.value.cook.backCalc == null) plan.firstStepRatio else 1.0
        val last = lastSentBroth
        if (!force && last != null && abs(last.first - broth) < broth * 0.01 && abs(last.second - ratio) < 0.01) return
        lastSentBroth = broth to ratio
        send(Commands.broth(broth, ratio))
    }

    private fun scaleForAnalysis(src: Bitmap): Bitmap {
        val maxSide = 240
        val scale = maxSide.toDouble() / maxOf(src.width, src.height)
        if (scale >= 1.0) return src
        return Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true)
    }

    private fun overlayBitmap(seg: Segmentation): Bitmap {
        val colors = IntArray(seg.width * seg.height) { i ->
            when (seg.labels[i]) {
                Segmentation.SOLID -> Color.argb(150, 255, 40, 40)
                Segmentation.GLARE -> Color.argb(150, 40, 120, 255)
                Segmentation.OUTSIDE -> Color.argb(110, 0, 0, 0)
                else -> Color.TRANSPARENT
            }
        }
        return Bitmap.createBitmap(colors, seg.width, seg.height, Bitmap.Config.ARGB_8888)
    }

    // ------------------------------------------------------------ log

    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun appendLog(line: String) {
        val stamped = "${clock.format(Date())} $line"
        _state.update { it.copy(log = (it.log + stamped).takeLast(300)) }
    }

    override fun onCleared() {
        scanner.stop()
        manager.close()
        depthEstimator?.close()
        super.onCleared()
    }
}
