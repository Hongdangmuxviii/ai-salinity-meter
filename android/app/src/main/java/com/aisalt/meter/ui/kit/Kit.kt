package com.aisalt.meter.ui.kit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aisalt.meter.data.FriendlyError
import com.aisalt.meter.data.Wording
import com.aisalt.meter.ui.theme.Salt

// ---------------------------------------------------------------- buttons

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val c = Salt.colors
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = c.primary, contentColor = c.onPrimary,
            disabledContainerColor = c.disabled, disabledContentColor = c.ink2,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = c.ink2, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Salt.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, c.line),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = c.surface, contentColor = c.ink),
    ) { Text(text, style = MaterialTheme.typography.titleSmall) }
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Salt.colors.primary) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

// ---------------------------------------------------------------- surfaces

@Composable
fun SaltCard(
    modifier: Modifier = Modifier,
    color: Color = Salt.colors.surface,
    radius: Dp = 20.dp,
    padding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).background(color)
    Column(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Salt.colors.ink2)
}

/** A card holding rows separated by hairlines. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Salt.colors.surface), content = content)
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color = Salt.colors.ink2,
    divider: Boolean = true,
    chevron: Boolean = false,
    titleColor: Color = Salt.colors.ink,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = Salt.colors
    Column {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.ink2) }
            }
            value?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = valueColor, textAlign = TextAlign.End) }
            trailing?.invoke(this)
            if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.ink3)
        }
        if (divider) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(c.line))
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, divider: Boolean = true) {
    val c = Salt.colors
    Column {
        Row(
            Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
                .heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.ink2) }
            }
            Switch(checked, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = c.primary))
        }
        if (divider) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(c.line))
    }
}

@Composable
fun Pill(text: String, fg: Color, bg: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.clip(RoundedCornerShape(999.dp)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = fg,
    )
}

/** Selectable chip (food names). */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, dashed: Boolean = false) {
    val c = Salt.colors
    Box(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp))
            .background(if (selected) c.primarySoft else if (dashed) Color.Transparent else c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else if (dashed) c.ink3 else c.line, RoundedCornerShape(22.dp))
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = if (selected) c.primary else if (dashed) c.ink2 else c.ink,
        )
    }
}

/** Large two-line tile (target presets). */
@Composable
fun ChoiceTile(title: String, sub: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Salt.colors
    Column(
        modifier.heightIn(min = 76.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) c.primarySoft else c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.line, RoundedCornerShape(16.dp))
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (selected) c.primary else c.ink)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = if (selected) c.primary else c.ink2)
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = Salt.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.disabled).padding(4.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (on) c.surface else Color.Transparent)
                    .selectable(on, role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal), color = if (on) c.ink else c.ink2)
            }
        }
    }
}

// ---------------------------------------------------------------- flow layout

/** Progress bars + back/close icon used by every guided step. */
@Composable
fun StepHeader(step: Int, total: Int, close: Boolean, onNav: () -> Unit, title: String? = null) {
    val c = Salt.colors
    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onNav, modifier = Modifier.size(48.dp)) {
            Icon(
                if (close) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = if (close) "닫기" else "이전 단계",
                tint = c.ink,
            )
        }
        if (title != null) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        } else {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(total) { i ->
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i < step) c.primary else c.line))
                }
            }
        }
        if (total > 0) Text("$step / $total", Modifier.padding(start = 10.dp, end = 8.dp), style = MaterialTheme.typography.titleSmall, color = c.ink2)
    }
}

/**
 * Full-screen step layout: respects the status bar, camera cutout and gesture bar
 * (the cause of the old "menu under the camera" bug), scrolls its body and pins the
 * actions to the bottom (thumb zone).
 */
@Composable
fun FlowScaffold(
    header: @Composable () -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Salt.colors
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { header() }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = bottom)
    }
}

// ---------------------------------------------------------------- data display

/** Horizontal gauge: bland | just right | salty, with a marker for the current value. */
@Composable
fun SaltGauge(currentPct: Double, targetPct: Double, modifier: Modifier = Modifier) {
    val c = Salt.colors
    val lo = (targetPct - 0.4).coerceAtLeast(0.0)
    val hi = targetPct + 0.4
    fun frac(v: Double) = ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
    val okStart = frac(targetPct - 0.05)
    val okEnd = frac(targetPct + 0.05)
    val marker = frac(currentPct)
    Column(modifier.fillMaxWidth().semantics { contentDescription = "현재 ${Wording.pct(currentPct)}, 목표 ${Wording.pct(targetPct)}" }) {
        Canvas(Modifier.fillMaxWidth().height(30.dp)) {
            val y = size.height / 2
            val h = 10.dp.toPx()
            val r = CornerRadius(h / 2, h / 2)
            drawRoundRect(c.low.copy(alpha = 0.35f), Offset(0f, y - h / 2), Size(size.width * okStart, h), r)
            drawRect(c.ok, Offset(size.width * okStart, y - h / 2), Size(size.width * (okEnd - okStart), h))
            drawRoundRect(c.high.copy(alpha = 0.35f), Offset(size.width * okEnd, y - h / 2), Size(size.width * (1 - okEnd), h), r)
            val x = size.width * marker
            drawLine(Color.White, Offset(x, 2f), Offset(x, size.height - 2f), strokeWidth = 8.dp.toPx(), cap = StrokeCap.Round)
            drawLine(c.ink, Offset(x, 4f), Offset(x, size.height - 4f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth()) {
            Text("싱거움", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.ink2)
            Text("딱 좋음", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.ok)
            Text("짬", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.ink2, textAlign = TextAlign.End)
        }
    }
}

/** Circular countdown used while the probe measures. */
@Composable
fun ProgressRing(progress: Float, centerBig: String, centerSmall: String, modifier: Modifier = Modifier) {
    val c = Salt.colors
    Box(modifier.size(232.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 16.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(c.primarySoft, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(c.primary, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerBig, style = MaterialTheme.typography.displayLarge)
            Text(centerSmall, style = MaterialTheme.typography.bodyMedium, color = c.ink2)
        }
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).clip(CircleShape).background(color))
}

@Composable
fun IconTile(bg: Color, size: Dp = 44.dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) { content() }
}

// ---------------------------------------------------------------- problems

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProblemSheet(problem: FriendlyError, expert: Boolean, onAction: () -> Unit, onDismiss: () -> Unit) {
    val c = Salt.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(c.warnSoft, 56.dp) { WarningGlyph(c.warn) }
            Text(problem.title, style = MaterialTheme.typography.headlineSmall)
            Text(problem.body, style = MaterialTheme.typography.bodyLarge, color = c.ink2)
            if (expert && problem.code != null) Text("전문가 모드: ${problem.code}", style = MaterialTheme.typography.labelSmall, color = c.ink3)
            PrimaryButton(problem.action, onAction)
        }
    }
}

@Composable
fun WarningGlyph(color: Color) {
    Canvas(Modifier.size(30.dp)) {
        val w = size.width
        val s = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(w / 2, w * 0.12f); lineTo(w * 0.94f, w * 0.86f); lineTo(w * 0.06f, w * 0.86f); close()
        }
        drawPath(p, color, style = s)
        drawLine(color, Offset(w / 2, w * 0.4f), Offset(w / 2, w * 0.6f), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(color, 1.6.dp.toPx(), Offset(w / 2, w * 0.72f))
    }
}

@Composable
fun CheckGlyph(color: Color, size: Dp = 60.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.2f, w * 0.52f); lineTo(w * 0.4f, w * 0.71f); lineTo(w * 0.8f, w * 0.31f)
        }
        drawPath(p, color, style = Stroke(w * 0.1f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** Integer stepper with big touch targets (pouring amounts). */
@Composable
fun Stepper(value: Int, step: Int, min: Int, max: Int, unit: String, onChange: (Int) -> Unit) {
    val c = Salt.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton("−", { onChange((value - step).coerceAtLeast(min)) }, Modifier.size(56.dp))
        Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp)).background(c.surface), contentAlignment = Alignment.Center) {
            Text("$value $unit", style = MaterialTheme.typography.headlineSmall)
        }
        SecondaryButton("+", { onChange((value + step).coerceAtMost(max)) }, Modifier.size(56.dp))
    }
}
