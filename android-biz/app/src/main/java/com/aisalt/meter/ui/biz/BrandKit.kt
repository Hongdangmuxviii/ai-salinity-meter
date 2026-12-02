package com.aisalt.meter.ui.biz

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aisalt.meter.biz.Brand
import com.aisalt.meter.biz.MenuSpec
import com.aisalt.meter.biz.QcRules
import com.aisalt.meter.biz.Verdict
import com.aisalt.meter.ui.theme.Salt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Fixed brand colours (the same in light and dark themes, like a printed logo). */
object BrandColors {
    val Gamasot = Color(0xFF8E2B1C)
    val Cream = Color(0xFFFFF4E2)
    val Gold = Color(0xFFE0A64A)
}

/** 창업국밥 seal: a ttukbaegi bowl with three wisps of steam on the brand red-brown. */
@Composable
fun BrandSeal(size: Dp = 48.dp) {
    Canvas(Modifier.size(size).semantics { contentDescription = "${Brand.NAME} 로고" }) {
        val w = this.size.width
        drawRoundRect(BrandColors.Gamasot, cornerRadius = CornerRadius(w * 0.26f, w * 0.26f))
        // Artwork is authored on the 108-unit launcher grid; show its 26..82 × 30..84 area.
        val s = w / 70f
        fun p(x: Float, y: Float) = Offset((x - 54f) * s + w / 2f, (y - 57f) * s + w / 2f)
        val steam = Stroke(3.2f * s, cap = StrokeCap.Round)
        listOf(44f to 35f, 54f to 32f, 64f to 35f).forEach { (x, top) ->
            val path = Path().apply {
                val a = p(x, 47f)
                moveTo(a.x, a.y)
                val c1 = p(x - 4f, 43f); val c2 = p(x + 4f, 40f); val e = p(x, top)
                cubicTo(c1.x, c1.y, c2.x, c2.y, e.x, e.y)
            }
            drawPath(path, BrandColors.Cream, style = steam)
        }
        val bowl = Path().apply {
            val a = p(30f, 56f); moveTo(a.x, a.y)
            val b = p(78f, 56f); lineTo(b.x, b.y)
            val c1 = p(78f, 70f); val c2 = p(69f, 79f); val e = p(54f, 79f)
            cubicTo(c1.x, c1.y, c2.x, c2.y, e.x, e.y)
            val d1 = p(39f, 79f); val d2 = p(30f, 70f); val f = p(30f, 56f)
            cubicTo(d1.x, d1.y, d2.x, d2.y, f.x, f.y)
            close()
        }
        drawPath(bowl, BrandColors.Cream)
        val foot = Path().apply {
            val a = p(44f, 78f); moveTo(a.x, a.y)
            listOf(p(64f, 78f), p(62f, 83f), p(46f, 83f)).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(foot, BrandColors.Cream)
        drawLine(BrandColors.Gamasot, p(34f, 64f), p(74f, 64f), 2f * s, StrokeCap.Round)
        val r0 = p(26f, 51f)
        drawRoundRect(BrandColors.Gold, r0, Size(56f * s, 6f * s), CornerRadius(2f * s, 2f * s))
    }
}

/** Seal + wordmark used in headers. */
@Composable
fun BrandWordmark(sealSize: Dp = 40.dp, sub: String = "염도 QC") {
    val c = Salt.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BrandSeal(sealSize)
        Column {
            Text(Brand.NAME, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp), color = c.primary)
            Text(sub, style = MaterialTheme.typography.labelMedium, color = c.ink2)
        }
    }
}

// ---------------------------------------------------------------- verdict colours

fun verdictColor(v: Verdict, c: com.aisalt.meter.ui.theme.SaltColors): Color = when (v) {
    Verdict.PASS -> c.ok
    Verdict.CAUTION -> c.warn
    Verdict.FAIL -> c.high
}

fun verdictSoft(v: Verdict, c: com.aisalt.meter.ui.theme.SaltColors): Color = when (v) {
    Verdict.PASS -> c.okSoft
    Verdict.CAUTION -> c.warnSoft
    Verdict.FAIL -> c.highSoft
}

@Composable
fun VerdictPill(v: Verdict, modifier: Modifier = Modifier, text: String = v.label) {
    val c = Salt.colors
    Box(modifier.clip(RoundedCornerShape(999.dp)).background(verdictSoft(v, c)).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = verdictColor(v, c))
    }
}

/** Spec gauge: fail | caution | pass | caution | fail around the head-office target. */
@Composable
fun QcGauge(pct: Double?, spec: MenuSpec, modifier: Modifier = Modifier, height: Dp = 30.dp, labels: Boolean = true) {
    val c = Salt.colors
    val span = spec.tolPct * 4
    val lo = spec.targetPct - span
    val hi = spec.targetPct + span
    fun frac(v: Double) = ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val h = (height.toPx() * 0.36f)
            val y = size.height / 2 - h / 2
            val zones = listOf(
                lo to spec.targetPct - 2 * spec.tolPct to c.high.copy(alpha = 0.30f),
                spec.targetPct - 2 * spec.tolPct to spec.targetPct - spec.tolPct to c.warn.copy(alpha = 0.45f),
                spec.targetPct - spec.tolPct to spec.targetPct + spec.tolPct to c.ok,
                spec.targetPct + spec.tolPct to spec.targetPct + 2 * spec.tolPct to c.warn.copy(alpha = 0.45f),
                spec.targetPct + 2 * spec.tolPct to hi to c.high.copy(alpha = 0.30f),
            )
            zones.forEach { (range, col) ->
                val x0 = size.width * frac(range.first)
                val x1 = size.width * frac(range.second)
                drawRect(col, Offset(x0, y), Size(x1 - x0, h))
            }
            if (pct != null) {
                val x = size.width * frac(pct)
                drawLine(Color.White, Offset(x, 2f), Offset(x, size.height - 2f), strokeWidth = 8.dp.toPx(), cap = StrokeCap.Round)
                drawLine(c.ink, Offset(x, 4f), Offset(x, size.height - 4f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        if (labels) Row(Modifier.fillMaxWidth()) {
            Text("싱거움", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.ink2)
            Text("기준 ${QcRules.pct(spec.targetPct)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.ok, textAlign = TextAlign.Center)
            Text("짬", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.ink2, textAlign = TextAlign.End)
        }
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, color: Color = Salt.colors.ink) {
    val c = Salt.colors
    Column(modifier.heightIn(min = 76.dp).clip(RoundedCornerShape(16.dp)).background(c.surface).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.ink2, maxLines = 1)
    }
}

/** Small drawing of the brand bowl filled to the serving line. */
@Composable
fun BowlGlyph(color: Color, size: Dp = 28.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val st = Stroke(w * 0.08f, cap = StrokeCap.Round)
        val p = Path().apply {
            moveTo(w * 0.1f, w * 0.42f); lineTo(w * 0.9f, w * 0.42f)
            cubicTo(w * 0.9f, w * 0.7f, w * 0.72f, w * 0.86f, w * 0.5f, w * 0.86f)
            cubicTo(w * 0.28f, w * 0.86f, w * 0.1f, w * 0.7f, w * 0.1f, w * 0.42f)
            close()
        }
        drawPath(p, color, style = st)
        // serving line
        drawLine(color, Offset(w * 0.2f, w * 0.55f), Offset(w * 0.8f, w * 0.55f), w * 0.05f, StrokeCap.Round, alpha = 0.6f)
        drawLine(color, Offset(w * 0.38f, w * 0.3f), Offset(w * 0.38f, w * 0.14f), w * 0.06f, StrokeCap.Round)
        drawLine(color, Offset(w * 0.62f, w * 0.3f), Offset(w * 0.62f, w * 0.14f), w * 0.06f, StrokeCap.Round)
    }
}

fun hhmm(t: Long): String = SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(t))
fun hhmmss(t: Long): String = SimpleDateFormat("HH:mm:ss", Locale.KOREA).format(Date(t))

fun ago(t: Long, now: Long = System.currentTimeMillis()): String {
    val m = ((now - t) / 60_000L).toInt()
    return when {
        t <= 0L -> "기록 없음"
        m < 1 -> "방금"
        m < 60 -> "${m}분 전"
        else -> "${m / 60}시간 전"
    }
}
