package com.aisalt.meter.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Everyday preferences (not the engineering parameters in [AppSettings]). */
data class UserPrefs(
    val onboardingDone: Boolean = false,
    val lastDeviceAddress: String? = null,
    val lastDeviceName: String? = null,
    val expertMode: Boolean = false,
    val defaultTargetPct: Double = Wording.DEFAULT_TARGET,
    val saltName: String = Wording.saltKinds.first().first,
    val gramsPerTsp: Double = Wording.saltKinds.first().second,
    val activeUserId: String? = null,
    /** Show "누가 사용하나요?" each time the app opens (only when there are 2+ people). */
    val askUserOnLaunch: Boolean = true,
)

/** One person in the household; each keeps their own taste and salt record. */
@Serializable
data class UserProfile(
    val id: String,
    val name: String,
    val colorIndex: Int = 0,
    /** Taste for foods this person has not finished yet (싱겁게 0.6 · 보통 0.8 · 짭짤하게 1.0). */
    val defaultTargetPct: Double = Wording.DEFAULT_TARGET,
    val createdAt: Long = 0,
)

/** One finished (or measure-only) cooking session, kept for the history tab and "my taste". */
@Serializable
data class CookRecord(
    val id: Long,
    val food: String,
    val epochMs: Long,
    val finalPct: Double?,
    val targetPct: Double,
    val saltAddedG: Double = 0.0,
    val waterAddedMl: Double = 0.0,
    val brothMl: Double? = null,
    val rounds: Int = 0,
    val measureOnly: Boolean = false,
    /** -1 too bland, 0 right, +1 too salty (asked on the done screen). */
    val rating: Int? = null,
    val durationMs: Long = 0,
    /** Who ran the session (their taste is learned from it). */
    val userId: String? = null,
    /** Who ate it; empty = only [userId]. */
    val eaters: List<String> = emptyList(),
) {
    fun eatenBy(id: String): Boolean = if (eaters.isEmpty()) userId == id else id in eaters
}

data class FoodStats(
    val food: String,
    val count: Int,
    val lastEpochMs: Long,
    /** Learned target for this food, null until a session is completed. */
    val myTargetPct: Double?,
    val avgSaltG: Double?,
    val avgWaterMl: Double?,
    val lastPct: Double?,
)

class UserStore(context: Context) {
    private val prefs = context.getSharedPreferences("salt_meter_user", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val listSer = ListSerializer(CookRecord.serializer())

    fun load(): UserPrefs {
        val d = UserPrefs()
        return UserPrefs(
            onboardingDone = prefs.getBoolean("onboardingDone", false),
            lastDeviceAddress = prefs.getString("lastDevice", null),
            lastDeviceName = prefs.getString("lastDeviceName", null),
            expertMode = prefs.getBoolean("expert", false),
            defaultTargetPct = prefs.getFloat("defaultTarget", d.defaultTargetPct.toFloat()).toDouble(),
            saltName = prefs.getString("saltName", d.saltName) ?: d.saltName,
            gramsPerTsp = prefs.getFloat("gramsPerTsp", d.gramsPerTsp.toFloat()).toDouble(),
            activeUserId = prefs.getString("activeUser", null),
            askUserOnLaunch = prefs.getBoolean("askUser", true),
        )
    }

    fun save(p: UserPrefs) {
        prefs.edit()
            .putBoolean("onboardingDone", p.onboardingDone)
            .apply { if (p.lastDeviceAddress == null) remove("lastDevice") else putString("lastDevice", p.lastDeviceAddress) }
            .apply { if (p.lastDeviceName == null) remove("lastDeviceName") else putString("lastDeviceName", p.lastDeviceName) }
            .putBoolean("expert", p.expertMode)
            .putFloat("defaultTarget", p.defaultTargetPct.toFloat())
            .putString("saltName", p.saltName)
            .putFloat("gramsPerTsp", p.gramsPerTsp.toFloat())
            .apply { if (p.activeUserId == null) remove("activeUser") else putString("activeUser", p.activeUserId) }
            .putBoolean("askUser", p.askUserOnLaunch)
            .apply()
    }

    private val usersSer = ListSerializer(UserProfile.serializer())

    fun users(): List<UserProfile> {
        val text = prefs.getString("users", null) ?: return emptyList()
        return runCatching { json.decodeFromString(usersSer, text) }.getOrDefault(emptyList())
    }

    fun saveUsers(list: List<UserProfile>) {
        prefs.edit().putString("users", json.encodeToString(usersSer, list)).apply()
    }

    /** Gives records made before profiles existed to [userId]. */
    fun adoptOrphans(userId: String): List<CookRecord> {
        val list = history().map { if (it.userId == null) it.copy(userId = userId) else it }
        prefs.edit().putString("history", json.encodeToString(listSer, list)).apply()
        return list
    }

    fun history(): List<CookRecord> {
        val text = prefs.getString("history", null) ?: return emptyList()
        return runCatching { json.decodeFromString(listSer, text) }.getOrDefault(emptyList())
    }

    fun upsert(record: CookRecord): List<CookRecord> {
        val list = (history().filterNot { it.id == record.id } + record).sortedByDescending { it.epochMs }.take(500)
        prefs.edit().putString("history", json.encodeToString(listSer, list)).apply()
        return list
    }

    fun clearHistory() {
        prefs.edit().remove("history").apply()
    }

    companion object {
        /**
         * "My taste" for a food: the mean final salinity of completed sessions, each nudged by
         * the rating (+0.05 %p when it tasted bland, −0.05 %p when it tasted salty).
         */
        fun myTarget(records: List<CookRecord>): Double? {
            val done = records.filter { !it.measureOnly && it.finalPct != null }
            if (done.isEmpty()) return null
            val v = done.takeLast(8).map { it.finalPct!! - 0.05 * (it.rating ?: 0) }.average()
            return (Math.round(v * 100) / 100.0).coerceIn(0.3, 3.0)
        }

        fun stats(records: List<CookRecord>): List<FoodStats> =
            records.groupBy { it.food }.map { (food, list) ->
                val sorted = list.sortedBy { it.epochMs }
                val done = sorted.filter { !it.measureOnly }
                FoodStats(
                    food = food,
                    count = list.size,
                    lastEpochMs = sorted.last().epochMs,
                    myTargetPct = myTarget(sorted),
                    avgSaltG = done.map { it.saltAddedG }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average(),
                    avgWaterMl = done.map { it.waterAddedMl }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average(),
                    lastPct = sorted.last().finalPct,
                )
            }.sortedByDescending { it.lastEpochMs }
    }
}
