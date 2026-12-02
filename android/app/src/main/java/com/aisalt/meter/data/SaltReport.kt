package com.aisalt.meter.data

/** Per-person summary of the salinity of food they ate ("내 염도" tab). Pure Kotlin for tests. */
data class FoodEaten(val food: String, val count: Int, val avgPct: Double, val lastEpochMs: Long)

data class SaltReport(
    val days: Int,
    val meals: List<CookRecord>,
    val avgPct: Double?,
    val previousAvgPct: Double?,
    val byFood: List<FoodEaten>,
    val saltiest: CookRecord?,
    val blandest: CookRecord?,
) {
    /** Salt in one 250 mL bowl of broth at the average salinity (density ≈ 1 g/mL). */
    val saltPerBowlG: Double? get() = avgPct?.let { it / 100.0 * BOWL_ML }

    /** Share of the WHO adult guideline (< 5 g salt a day) in one bowl. */
    val bowlShareOfDailyLimit: Double? get() = saltPerBowlG?.let { it / WHO_SALT_G_PER_DAY }

    val trendPct: Double? get() = if (avgPct != null && previousAvgPct != null) avgPct - previousAvgPct else null

    companion object {
        const val BOWL_ML = 250.0
        const val WHO_SALT_G_PER_DAY = 5.0
        private const val DAY_MS = 86_400_000L

        fun build(records: List<CookRecord>, userId: String, nowMs: Long, days: Int): SaltReport {
            val from = nowMs - days * DAY_MS
            val prevFrom = from - days * DAY_MS
            val mine = records.filter { it.finalPct != null && it.eatenBy(userId) }
            val meals = mine.filter { it.epochMs in from..nowMs }.sortedByDescending { it.epochMs }
            val previous = mine.filter { it.epochMs in prevFrom until from }
            val byFood = meals.groupBy { it.food }.map { (food, list) ->
                FoodEaten(food, list.size, list.map { it.finalPct!! }.average(), list.maxOf { it.epochMs })
            }.sortedWith(compareByDescending<FoodEaten> { it.count }.thenByDescending { it.lastEpochMs })
            return SaltReport(
                days = days,
                meals = meals,
                avgPct = meals.map { it.finalPct!! }.takeIf { it.isNotEmpty() }?.average(),
                previousAvgPct = previous.map { it.finalPct!! }.takeIf { it.isNotEmpty() }?.average(),
                byFood = byFood,
                saltiest = meals.maxByOrNull { it.finalPct!! },
                blandest = meals.minByOrNull { it.finalPct!! },
            )
        }
    }
}
