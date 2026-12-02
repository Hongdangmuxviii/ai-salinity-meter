package com.aisalt.meter.biz

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 창업국밥 (a fictional franchise) — fixed recipe specs pushed by head office.
 *
 * Unlike the home app there is no learning and no volume measurement: every store serves
 * each menu in the brand's own bowl filled to the line, so the broth volume is a constant
 * of the menu and only the salinity has to be checked.
 */
data class MenuSpec(
    val id: String,
    val name: String,
    val desc: String,
    /** Head-office target, % NaCl. */
    val targetPct: Double,
    /** Pass band half-width, %p. Within 2× is "caution", beyond is "fail". */
    val tolPct: Double,
    val bowl: String,
    /** Broth in the brand bowl filled to the serving line, mL. */
    val brothMl: Double,
)

data class StoreInfo(val code: String, val name: String, val region: String)

object Brand {
    const val NAME = "창업국밥"
    const val APP = "창업국밥 QC"
    const val RECIPE_VERSION = "2026.12 기준표"
    const val RECIPE_DEPLOYED = "12월 1일 본사 배포"

    /** Brand salt spoon (전용 소금 스푼) and ladle (전용 국자). */
    const val SPOON_G = 1.0
    const val LADLE_ML = 90.0

    val menus = listOf(
        MenuSpec("pork", "돼지국밥", "뽀얀 돼지뼈 육수", 0.85, 0.05, "전용 뚝배기 (대)", 550.0),
        MenuSpec("sundae", "순대국밥", "순대·머릿고기", 0.90, 0.05, "전용 뚝배기 (대)", 550.0),
        MenuSpec("beef", "얼큰 소고기국밥", "양지·대파·고추기름", 0.95, 0.05, "전용 뚝배기 (대)", 550.0),
        MenuSpec("naejang", "내장국밥", "곱창·막창·들깨", 0.90, 0.05, "전용 뚝배기 (대)", 550.0),
        MenuSpec("kong", "콩나물국밥", "맑은 멸치 육수", 0.75, 0.05, "전용 뚝배기 (중)", 450.0),
        MenuSpec("kids", "어린이 국밥", "저염 · 맑은 육수", 0.60, 0.05, "전용 어린이 그릇", 300.0),
    )

    fun menu(id: String): MenuSpec = menus.firstOrNull { it.id == id } ?: menus.first()

    val stores = listOf(
        StoreInfo("CU-0012", "강남역점", "서울"),
        StoreInfo("CU-0027", "홍대입구점", "서울"),
        StoreInfo("CU-0031", "잠실새내점", "서울"),
        StoreInfo("CU-0104", "수원인계점", "경기"),
        StoreInfo("CU-0215", "대전둔산점", "대전"),
        StoreInfo("CU-0302", "대구동성로점", "대구"),
        StoreInfo("CU-0401", "부산서면점", "부산"),
        StoreInfo("CU-0408", "부산해운대점", "부산"),
        StoreInfo("CU-0510", "광주상무점", "광주"),
        StoreInfo("CU-0533", "울산삼산점", "울산"),
        StoreInfo("CU-0617", "전주객사점", "전북"),
        StoreInfo("CU-0702", "제주연동점", "제주"),
    )

    fun store(code: String?): StoreInfo? = stores.firstOrNull { it.code == code }
}

enum class Verdict(val label: String) { PASS("적합"), CAUTION("주의"), FAIL("부적합") }

/** What to do to one bowl to bring it to spec. */
sealed interface Fix {
    /** Too bland: add brand salt. */
    data class AddSalt(val grams: Double, val spoons: Double) : Fix
    /** Too salty: ladle broth out and top up with unsalted base to the same line. */
    data class Replace(val ml: Double, val ladles: Double) : Fix
}

data class QcJudgement(
    val pct: Double,
    val spec: MenuSpec,
    val verdict: Verdict,
    /** pct − target, %p. */
    val deltaPct: Double,
    val fix: Fix?,
) {
    val low: Boolean get() = deltaPct < 0
}

object QcRules {
    fun judge(pct: Double, spec: MenuSpec): QcJudgement {
        val d = pct - spec.targetPct
        val a = abs(d) - 1e-9
        val verdict = when {
            a <= spec.tolPct -> Verdict.PASS
            a <= spec.tolPct * 2 -> Verdict.CAUTION
            else -> Verdict.FAIL
        }
        return QcJudgement(pct, spec, verdict, d, if (verdict == Verdict.PASS) null else fix(pct, spec))
    }

    /** Amount that brings the bowl back to the target (not just into the band). */
    fun fix(pct: Double, spec: MenuSpec): Fix? = when {
        pct < spec.targetPct -> {
            val g = (spec.targetPct - pct) / 100.0 * spec.brothMl
            // Half-spoon steps; never suggest less than half a spoon.
            val spoons = max(0.5, (g / Brand.SPOON_G * 2).roundToInt() / 2.0)
            Fix.AddSalt(g, spoons)
        }
        pct > spec.targetPct -> {
            // Remove x mL and top up with unsalted base: c·(V−x)/V = target.
            val ml = spec.brothMl * (1 - spec.targetPct / pct)
            val rounded = max(10.0, ceil(ml / 10.0) * 10.0)
            Fix.Replace(rounded, (rounded / Brand.LADLE_ML * 4).roundToInt() / 4.0)
        }
        else -> null
    }

    fun pct(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.2f%%", v)
    fun pp(v: Double): String = String.format(Locale.US, "%.2f%%p", abs(v))
    fun range(spec: MenuSpec): String =
        String.format(Locale.US, "%.2f–%.2f%%", spec.targetPct - spec.tolPct, spec.targetPct + spec.tolPct)

    fun spoonText(n: Double): String = when {
        n == 0.5 -> "반 스푼"
        n % 1.0 == 0.0 -> "${n.toInt()}스푼"
        else -> "${n.toInt()}스푼 반"
    }

    fun ladleText(n: Double): String = when {
        n <= 0.25 -> "국자 1/4"
        n <= 0.5 -> "국자 반"
        n <= 0.75 -> "국자 3/4"
        n % 1.0 == 0.0 -> "국자 ${n.toInt()}번"
        else -> String.format(Locale.US, "국자 약 %.1f번", n)
    }

    fun fixTitle(f: Fix): String = when (f) {
        is Fix.AddSalt -> "전용 소금 ${spoonText(f.spoons)} 넣기"
        is Fix.Replace -> "국물 ${f.ml.roundToInt()} mL 덜고 무염 육수 채우기"
    }

    fun fixDetail(f: Fix): String = when (f) {
        is Fix.AddSalt -> String.format(Locale.US, "약 %.1f g · 넣고 국자로 3번 저은 뒤 다시 재요", f.grams)
        is Fix.Replace -> "${ladleText(f.ladles)} 분량을 덜어내고, 무염 육수로 표시선까지 다시 채운 뒤 저어요"
    }

    /** Short token stored with the record, e.g. "소금 1.5스푼" / "덜고채움 60mL". */
    fun fixShort(f: Fix): String = when (f) {
        is Fix.AddSalt -> "소금 ${spoonText(f.spoons)}"
        is Fix.Replace -> "덜고 채움 ${f.ml.roundToInt()} mL"
    }
}

@Serializable
data class QcRecord(
    val id: Long,
    val time: Long,
    val menuId: String,
    val firstPct: Double,
    val finalPct: Double,
    val firstVerdict: String,
    val verdict: String,
    val measurements: List<Double>,
    val fixes: List<String>,
    val discarded: Boolean = false,
    val synced: Boolean = false,
)
