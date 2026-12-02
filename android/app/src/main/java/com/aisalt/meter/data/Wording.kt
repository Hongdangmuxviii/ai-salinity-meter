package com.aisalt.meter.data

import com.aisalt.meter.analysis.Guide
import com.aisalt.meter.analysis.GuideKind
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** How the saltiness compares with the target, in everyday words (design §8). */
enum class Taste(val label: String) {
    BLAND("싱거워요"),
    SLIGHTLY_BLAND("조금 싱거워요"),
    JUST_RIGHT("딱 좋아요"),
    SLIGHTLY_SALTY("조금 짜요"),
    SALTY("짜요"),
    ;

    val isLow get() = this == BLAND || this == SLIGHTLY_BLAND
    val isHigh get() = this == SALTY || this == SLIGHTLY_SALTY
}

/** A firmware or link problem rephrased for people who do not know the device internals. */
data class FriendlyError(
    val title: String,
    val body: String,
    val action: String = "다시 시도",
    /** Original code, shown only in expert mode. */
    val code: String? = null,
)

data class TargetPreset(val label: String, val pct: Double)

object Wording {
    const val GRAMS_PER_PINCH = 0.5
    const val ML_PER_PAPER_CUP = 180.0
    const val DEFAULT_TARGET = 0.8

    val presets = listOf(
        TargetPreset("싱겁게", 0.6),
        TargetPreset("보통", 0.8),
        TargetPreset("짭짤하게", 1.0),
    )

    val foods = listOf("된장국", "미역국", "김치찌개", "콩나물국", "북엇국", "라면", "육수")

    /** Salt kinds and grams in one level teaspoon (5 mL). */
    val saltKinds = listOf(
        "꽃소금" to 5.0,
        "구운소금·가는 소금" to 6.0,
        "굵은 천일염" to 4.5,
    )

    fun taste(currentPct: Double, targetPct: Double): Taste {
        val d = currentPct - targetPct
        return when {
            abs(d) <= 0.05 + 1e-9 -> Taste.JUST_RIGHT
            d < -0.20 -> Taste.BLAND
            d < 0 -> Taste.SLIGHTLY_BLAND
            d > 0.20 -> Taste.SALTY
            else -> Taste.SLIGHTLY_SALTY
        }
    }

    fun pct(v: Double?, digits: Int = 2): String =
        if (v == null || v.isNaN()) "—" else String.format(Locale.US, "%.${digits}f%%", v)

    fun grams(v: Double): String =
        if (v < 10) String.format(Locale.US, "%.1f g", v) else "${v.roundToInt()} g"

    fun ml(v: Double): String = when {
        v >= 1000 -> String.format(Locale.US, "%.1f L", v / 1000.0)
        else -> "${(v / 10.0).roundToInt() * 10} mL"
    }

    /** "반 작은술", "1과 1/4 작은술", "두 꼬집" — rounded to the nearest quarter teaspoon. */
    fun spoons(grams: Double, gramsPerTsp: Double): String {
        if (grams <= 0) return "0"
        val tsp = grams / gramsPerTsp
        if (tsp < 0.2) {
            val pinches = (grams / GRAMS_PER_PINCH).roundToInt().coerceAtLeast(1)
            return when (pinches) {
                1 -> "한 꼬집"
                2 -> "두 꼬집"
                3 -> "세 꼬집"
                else -> "$pinches 꼬집"
            }
        }
        val quarters = (tsp * 4).roundToInt().coerceAtLeast(1)
        val whole = quarters / 4
        val frac = when (quarters % 4) {
            1 -> "1/4"
            2 -> "1/2"
            3 -> "3/4"
            else -> null
        }
        return when {
            whole == 0 && frac == "1/2" -> "반 작은술"
            whole == 0 -> "$frac 작은술"
            frac == null -> "$whole 작은술"
            else -> "${whole}과 $frac 작은술"
        }
    }

    /** "종이컵 1컵", "종이컵 반 컵", "종이컵 1과 1/2컵". */
    fun cups(ml: Double): String {
        val halves = (ml / ML_PER_PAPER_CUP * 2).roundToInt()
        if (halves <= 0) return "조금 (${ml(ml)})"
        val whole = halves / 2
        val half = halves % 2 == 1
        return when {
            whole == 0 -> "종이컵 반 컵"
            half -> "종이컵 ${whole}과 1/2컵"
            else -> "종이컵 ${whole}컵"
        }
    }

    /** The main instruction line on the result screen. */
    fun instruction(guide: Guide, amount: Double?, gramsPerTsp: Double): String = when (guide.kind) {
        GuideKind.ADD_SALT -> if (amount == null) "소금을 조금 더 넣으세요" else "소금 ${spoons(amount, gramsPerTsp)}"
        GuideKind.ADD_WATER -> if (amount == null) "물을 조금 더 넣으세요" else "물 ${cups(amount)}"
        GuideKind.ON_TARGET -> "그대로 드시면 돼요"
        GuideKind.NO_DATA -> "염도를 먼저 재 주세요"
    }

    fun instructionDetail(guide: Guide, amount: Double?, saltName: String): String = when (guide.kind) {
        GuideKind.ADD_SALT -> amount?.let { "${grams(it)} · $saltName 기준" + if (guide.perLiter) " · 국물 1 L당" else "" } ?: ""
        GuideKind.ADD_WATER -> amount?.let { ml(it) + if (guide.perLiter) " · 국물 1 L당" else "" } ?: ""
        else -> ""
    }

    /** Salinity results that are not a number the guide can use. */
    fun salinityProblem(span: String?, pct: Double?, unstable: Boolean): FriendlyError? = when {
        span == "NO_CONTACT" -> FriendlyError(
            "봉 끝이 국물에 잠기지 않은 것 같아요",
            "봉 끝 3개가 모두 1cm 이상 잠기게 들고 다시 재 주세요. 냄비 바닥이나 벽에는 닿지 않게 해 주세요.",
            "다시 재기", span,
        )
        span == "OUTSIDE_MODEL_DOMAIN" || pct == null -> FriendlyError(
            "측정할 수 있는 범위를 벗어났어요",
            "아주 싱겁거나 아주 짠 국물은 정확히 잴 수 없어요. 국물을 잘 저은 뒤 다시 재 보고, 계속되면 물이나 소금으로 맛을 먼저 맞춰 주세요.",
            "다시 재기", span,
        )
        else -> null
    }

    fun unstableHint(): String = "값이 조금 흔들렸어요. 잘 저은 뒤 10초 기다렸다 다시 재면 더 정확해요."

    /** Firmware `error` events (firmware README §4). */
    fun deviceError(op: String?, code: String?): FriendlyError {
        val tag = listOfNotNull(op, code).joinToString(": ")
        return when (code) {
            "TOF_MISSING", "TOF_NO_SURFACE" -> FriendlyError(
                "국물 표면을 찾지 못했어요",
                "기기를 냄비 위 15~30cm 높이에서 수평으로 들고 다시 재 주세요. 김이 많이 나면 잠깐 식힌 뒤 재세요.",
                "다시 재기", tag,
            )
            "CAMERA_MISSING", "CAPTURE_FAILED" -> FriendlyError(
                "사진을 찍지 못했어요",
                "사진 없이도 국물 양은 계산할 수 있어요. 다시 찍으면 건더기를 더 정확히 빼고 계산해요.",
                "다시 찍기", tag,
            )
            "TEMP_MISSING" -> FriendlyError(
                "온도 센서가 보이지 않아요",
                "헤드와 본체를 잇는 연결선이 끝까지 꽂혀 있는지 확인한 뒤 다시 재 주세요.",
                "다시 재기", tag,
            )
            "ADC_MISSING", "DRIVE_INVALID" -> FriendlyError(
                "측정 회로가 응답하지 않아요",
                "봉 끝이 국물에 잘 잠겼는지 확인하고 다시 재 주세요. 계속되면 기기 USB를 뺐다 꽂아 다시 켜 주세요.",
                "다시 재기", tag,
            )
            else -> FriendlyError(
                "기기에서 문제가 생겼어요",
                "잠시 후 다시 시도해 주세요. 계속되면 기기 USB를 뺐다 꽂아 다시 켜 주세요.",
                "다시 시도", tag,
            )
        }
    }

    fun disconnected(): FriendlyError = FriendlyError(
        "기기와 연결이 끊겼어요",
        "기기가 USB 전원에 꽂혀 있는지 확인해 주세요. 자동으로 다시 연결하고 있어요.",
        "확인", "BLE_DISCONNECTED",
    )

    /** Short device label from the advertised name, e.g. SaltMeter-3F2A → 3F2A. */
    fun deviceSuffix(name: String?): String? =
        name?.substringAfterLast('-', "")?.takeIf { it.isNotBlank() && it.length <= 6 }

    fun rssiLabel(rssi: Int): String = when {
        rssi >= -60 -> "가까이 있어요 · 신호 강함"
        rssi >= -75 -> "신호 보통"
        else -> "멀리 있어요"
    }

    /** Rounds a planned broth volume to 0.1 L for display, e.g. "약 1.2 L". */
    fun approxLiters(ml: Double): String =
        if (ml < 1000) "약 ${(ml / 50.0).roundToInt() * 50} mL"
        else String.format(Locale.US, "약 %.1f L", floor(ml / 100.0 + 0.5) / 10.0)
}
