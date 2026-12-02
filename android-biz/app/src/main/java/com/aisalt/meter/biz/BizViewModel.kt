package com.aisalt.meter.biz

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aisalt.meter.data.FriendlyError
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.data.Wording
import com.aisalt.meter.protocol.DeviceEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import kotlin.random.Random

/** One bowl being checked in the store. */
data class QcSession(
    val menuId: String,
    val measuring: Boolean = false,
    val measureStartedAt: Long = 0,
    val measurements: List<Double> = emptyList(),
    val fixes: List<String> = emptyList(),
    val first: QcJudgement? = null,
    val judgement: QcJudgement? = null,
    val done: QcRecord? = null,
    val startedAt: Long = System.currentTimeMillis(),
) {
    val spec: MenuSpec get() = Brand.menu(menuId)
}

// ---------------------------------------------------------------- head-office mock

data class HqStoreStat(
    val store: StoreInfo,
    val today: Int,
    val passed: Int,
    val lastPct: Double?,
    val lastMenuId: String?,
    val lastVerdict: Verdict?,
    val lastTime: Long,
    val online: Boolean = true,
    val requested: Boolean = false,
    val failStreak: Int = 0,
    val mine: Boolean = false,
) {
    val passRate: Double get() = if (today == 0) 1.0 else passed.toDouble() / today
    val status: Verdict get() = when {
        failStreak >= 2 || passRate < 0.8 -> Verdict.FAIL
        failStreak == 1 || passRate < 0.85 -> Verdict.CAUTION
        else -> Verdict.PASS
    }
}

data class HqEvent(
    val id: Long,
    val time: Long,
    val storeCode: String,
    val menuId: String,
    val pct: Double,
    val verdict: Verdict,
    val fixed: Boolean = false,
)

/** A request from head office shown on the store's home screen. */
data class HqRequest(val id: Long, val time: Long, val menuId: String, val from: String, val note: String, val done: Boolean = false)

data class BizState(
    val storeCode: String? = null,
    val setupDone: Boolean = false,
    val records: List<QcRecord> = emptyList(),
    val session: QcSession? = null,
    val problem: FriendlyError? = null,
    val hqStores: List<HqStoreStat> = emptyList(),
    val hqFeed: List<HqEvent> = emptyList(),
    val requests: List<HqRequest> = emptyList(),
    val toast: String? = null,
) {
    val store: StoreInfo? get() = Brand.store(storeCode)
    val today: List<QcRecord> get() = records.filter { isToday(it.time) }
    val openRequests: List<HqRequest> get() = requests.filterNot { it.done }
}

fun isToday(t: Long): Boolean {
    val a = Calendar.getInstance()
    val b = Calendar.getInstance().apply { timeInMillis = t }
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

class BizViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("changup_qc", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val rnd = Random(20261202)
    private val _state = MutableStateFlow(
        BizState(
            storeCode = prefs.getString("store", null),
            setupDone = prefs.getBoolean("setup", false),
            records = runCatching { json.decodeFromString<List<QcRecord>>(prefs.getString("records", "[]")!!) }.getOrDefault(emptyList()),
        ),
    )
    val state: StateFlow<BizState> = _state.asStateFlow()
    private var timeoutJob: Job? = null
    private var demoBowl = 0

    init {
        seedHeadOffice()
        viewModelScope.launch {
            while (true) {
                delay(3_500L + rnd.nextLong(3_000L))
                tickHeadOffice()
            }
        }
    }

    // ------------------------------------------------------------ setup

    fun chooseStore(code: String) {
        prefs.edit().putString("store", code).apply()
        _state.update { it.copy(storeCode = code) }
        seedHeadOffice()
    }

    fun completeSetup() {
        prefs.edit().putBoolean("setup", true).apply()
        _state.update { it.copy(setupDone = true) }
    }

    fun resetSetup() {
        prefs.edit().putBoolean("setup", false).apply()
        _state.update { it.copy(setupDone = false) }
    }

    fun clearToast() = _state.update { it.copy(toast = null) }
    fun dismissProblem() = _state.update { it.copy(problem = null) }

    fun clearRecords() {
        prefs.edit().putString("records", "[]").apply()
        _state.update { it.copy(records = emptyList()) }
        seedHeadOffice()
    }

    // ------------------------------------------------------------ store QC flow

    fun startSession(menuId: String, meter: MeterViewModel) {
        val spec = Brand.menu(menuId)
        if (meter.isVirtual) {
            // Demo bowls cycle through bland / in spec / salty so every screen can be seen.
            val offsets = listOf(-0.14, 0.02, 0.13, -0.07, 0.04, 0.08)
            meter.virtualPrepare(spec.brothMl, spec.targetPct + offsets[demoBowl % offsets.size])
            demoBowl++
        }
        _state.update { it.copy(session = QcSession(menuId), problem = null) }
    }

    fun measure(meter: MeterViewModel) {
        val s = _state.value.session ?: return
        _state.update { it.copy(session = s.copy(measuring = true, measureStartedAt = System.currentTimeMillis()), problem = null) }
        meter.measure()
        timeoutJob?.cancel()
        timeoutJob = viewModelScope.launch {
            delay(20_000L)
            val cur = _state.value.session
            if (cur != null && cur.measuring) {
                _state.update {
                    it.copy(
                        session = cur.copy(measuring = false),
                        problem = FriendlyError(
                            "염도계가 응답하지 않아요",
                            "염도계 화면이 켜져 있는지 확인하고 다시 재 주세요. 기기 버튼으로 잰 값도 앱에 함께 들어와요.",
                            "다시 재기", "TIMEOUT",
                        ),
                    )
                }
            }
        }
    }

    /** Fed from the device engine's latest salinity event. */
    fun onSalinity(e: DeviceEvent.Salinity) {
        val s = _state.value.session ?: return
        if (!s.measuring) return
        timeoutJob?.cancel()
        val problem = Wording.salinityProblem(e.span, e.pct, e.unstable)
        if (problem != null || e.pct == null) {
            _state.update { it.copy(session = s.copy(measuring = false), problem = problem) }
            return
        }
        val j = QcRules.judge(e.pct, s.spec)
        _state.update {
            it.copy(session = s.copy(measuring = false, measurements = s.measurements + e.pct, first = s.first ?: j, judgement = j))
        }
    }

    /** The cook made the suggested correction: note it and measure again. */
    fun applyFix(meter: MeterViewModel) {
        val s = _state.value.session ?: return
        val fix = s.judgement?.fix ?: return
        when (fix) {
            is Fix.AddSalt -> meter.virtualApply("SALT", fix.spoons * Brand.SPOON_G)
            is Fix.Replace -> meter.virtualApply("REPLACE", fix.ml)
        }
        _state.update { it.copy(session = s.copy(fixes = s.fixes + QcRules.fixShort(fix))) }
        measure(meter)
    }

    fun finish(discard: Boolean = false) {
        val s = _state.value.session ?: return
        val first = s.first ?: return
        val last = s.judgement ?: return
        val rec = QcRecord(
            id = System.currentTimeMillis(),
            time = System.currentTimeMillis(),
            menuId = s.menuId,
            firstPct = first.pct,
            finalPct = last.pct,
            firstVerdict = first.verdict.name,
            verdict = last.verdict.name,
            measurements = s.measurements,
            fixes = s.fixes,
            discarded = discard,
        )
        saveRecords(listOf(rec) + _state.value.records)
        val reqs = _state.value.requests.map { r ->
            if (!r.done && r.menuId == s.menuId && rec.time >= r.time) r.copy(done = true) else r
        }
        _state.update { it.copy(session = s.copy(done = rec), requests = reqs) }
        // Mock upload to head office.
        viewModelScope.launch {
            delay(1_200L)
            val synced = rec.copy(synced = true)
            saveRecords(_state.value.records.map { if (it.id == rec.id) synced else it })
            _state.update { st -> st.copy(session = st.session?.let { if (it.done?.id == rec.id) it.copy(done = synced) else it }) }
            st().storeCode?.let { code ->
                pushEvent(HqEvent(rec.id, rec.time, code, rec.menuId, rec.finalPct, Verdict.valueOf(rec.verdict), fixed = rec.fixes.isNotEmpty()))
            }
        }
    }

    fun closeSession() {
        timeoutJob?.cancel()
        _state.update { it.copy(session = null, problem = null) }
    }

    private fun saveRecords(list: List<QcRecord>) {
        val trimmed = list.take(500)
        prefs.edit().putString("records", json.encodeToString(trimmed)).apply()
        _state.update { it.copy(records = trimmed) }
    }

    private fun st() = _state.value

    // ------------------------------------------------------------ head-office mock

    /** Store bias (%p) so the dashboard has a story: one store runs salty, one bland, one offline. */
    private fun bias(code: String) = when (code) {
        "CU-0302" -> 0.10 // 대구동성로점: 육수 희석 부족
        "CU-0702" -> -0.07 // 제주연동점
        "CU-0215" -> 0.03
        else -> 0.0
    }

    private fun seedHeadOffice() {
        val mine = st().storeCode
        val now = System.currentTimeMillis()
        val myToday = st().today
        val stats = Brand.stores.map { s ->
            if (s.code == mine) {
                val last = myToday.firstOrNull()
                HqStoreStat(
                    s, myToday.size, myToday.count { it.verdict == "PASS" }, last?.finalPct, last?.menuId,
                    last?.let { Verdict.valueOf(it.verdict) }, last?.time ?: 0L, mine = true,
                )
            } else {
                val n = 8 + rnd.nextInt(14)
                val failRate = when (s.code) { "CU-0302" -> 0.45; "CU-0702" -> 0.25; else -> 0.0 }
                val passed = (n * (1 - failRate)).toInt() - (if (failRate == 0.0) rnd.nextInt(2) else 0)
                val m = Brand.menus[rnd.nextInt(Brand.menus.size)]
                val pct = m.targetPct + bias(s.code) + rnd.nextDouble(-0.03, 0.03)
                HqStoreStat(
                    s, n, passed, pct, m.id, QcRules.judge(pct, m).verdict,
                    now - rnd.nextLong(25 * 60_000L), online = s.code != "CU-0533",
                    failStreak = if (s.code == "CU-0302") 2 else 0,
                )
            }
        }
        val feed = (0 until 14).map { i ->
            val s = stats.filter { !it.mine && it.store.code != "CU-0533" }.random(rnd)
            val m = Brand.menus.random(rnd)
            val pct = m.targetPct + bias(s.store.code) + rnd.nextDouble(-0.045, 0.045)
            HqEvent(now - i * 150_000L - rnd.nextLong(60_000L), now - i * 150_000L, s.store.code, m.id, pct, QcRules.judge(pct, m).verdict)
        }
        val reqs = if (st().requests.isEmpty() && mine != null) {
            // The day's standing request is sent at 10:30; a bowl already measured today answers it.
            val sent = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 10); set(Calendar.MINUTE, 30); set(Calendar.SECOND, 0)
            }.timeInMillis.coerceAtMost(now - 20 * 60_000L)
            val answered = myToday.any { it.menuId == "pork" && it.time >= sent }
            listOf(HqRequest(1, sent, "pork", "본사 QC팀", "점심 피크 전 돼지국밥 1그릇 측정해 주세요.", done = answered))
        } else st().requests
        _state.update { it.copy(hqStores = stats, hqFeed = feed, requests = reqs) }
    }

    private fun tickHeadOffice() {
        val candidates = st().hqStores.filter { !it.mine && it.online }
        if (candidates.isEmpty()) return
        // A store that was asked to re-check answers first, and fixes its bowl.
        val asked = candidates.firstOrNull { it.requested }
        val s = asked ?: candidates.random(rnd)
        val m = Brand.menus.random(rnd)
        val pct = if (asked != null) m.targetPct + rnd.nextDouble(-0.03, 0.03) else m.targetPct + bias(s.store.code) + rnd.nextDouble(-0.045, 0.045)
        pushEvent(HqEvent(System.currentTimeMillis(), System.currentTimeMillis(), s.store.code, m.id, pct, QcRules.judge(pct, m).verdict, fixed = asked != null))
        if (asked != null) _state.update { it.copy(toast = "${asked.store.name}에서 재측정 결과를 보냈어요") }
    }

    private fun pushEvent(e: HqEvent) {
        _state.update { st ->
            val stats = st.hqStores.map { s ->
                if (s.store.code != e.storeCode) s else s.copy(
                    today = s.today + 1,
                    passed = s.passed + if (e.verdict == Verdict.PASS) 1 else 0,
                    lastPct = e.pct, lastMenuId = e.menuId, lastVerdict = e.verdict, lastTime = e.time,
                    requested = false,
                    failStreak = if (e.verdict == Verdict.FAIL) s.failStreak + 1 else 0,
                )
            }
            st.copy(hqStores = stats, hqFeed = (listOf(e) + st.hqFeed).take(40))
        }
    }

    /** Head office asks a store to measure again (for this store it shows up on the home screen). */
    fun requestRecheck(code: String, menuId: String? = null) {
        val st = st()
        if (code == st.storeCode) {
            val m = menuId ?: st.hqStores.firstOrNull { it.store.code == code }?.lastMenuId ?: "pork"
            val r = HqRequest(System.currentTimeMillis(), System.currentTimeMillis(), m, "본사 QC팀", "${Brand.menu(m).name} 재측정을 요청했어요.")
            _state.update { it.copy(requests = listOf(r) + it.requests, toast = "이 매장 홈 화면에 요청이 표시돼요") }
        } else {
            val name = Brand.store(code)?.name ?: code
            _state.update { s -> s.copy(hqStores = s.hqStores.map { if (it.store.code == code) it.copy(requested = true) else it }, toast = "${name}에 재측정을 요청했어요") }
        }
    }
}
