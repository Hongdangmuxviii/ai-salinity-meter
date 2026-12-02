package com.aisalt.meter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aisalt.meter.data.MeterUiState
import com.aisalt.meter.data.MeterViewModel
import com.aisalt.meter.data.UserProfile
import com.aisalt.meter.data.Wording
import com.aisalt.meter.ui.kit.ChoiceTile
import com.aisalt.meter.ui.kit.FlowScaffold
import com.aisalt.meter.ui.kit.LinkButton
import com.aisalt.meter.ui.kit.PrimaryButton
import com.aisalt.meter.ui.kit.StepHeader
import com.aisalt.meter.ui.theme.Salt

/** Avatar colours; white initials read on all of them in light and dark themes. */
val AvatarColors = listOf(
    Color(0xFF0F6E74), Color(0xFF2459B8), Color(0xFFB8471A),
    Color(0xFF1E7A4F), Color(0xFF6B4FB8), Color(0xFF8A5A2B),
)

@Composable
fun Avatar(user: UserProfile?, size: Dp = 44.dp, selected: Boolean = false) {
    val bg = AvatarColors[(user?.colorIndex ?: 0).mod(AvatarColors.size)]
    Box(
        Modifier.size(size).clip(CircleShape).background(bg)
            .then(if (selected) Modifier.border(3.dp, Salt.colors.ink, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            (user?.name ?: "?").trim().take(1),
            color = Color.White,
            fontSize = (size.value * 0.42f).sp,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** "누가 사용하나요?" — shown after set-up and on launch when the household has 2+ people. */
@Composable
fun ProfilePickerScreen(
    st: MeterUiState,
    vm: MeterViewModel,
    onPicked: () -> Unit,
    onAdd: () -> Unit,
    onBack: (() -> Unit)?,
    manage: ((String) -> Unit)? = null,
) {
    val c = Salt.colors
    FlowScaffold(
        header = {
            if (onBack != null) StepHeader(0, 0, close = false, onNav = onBack, title = "사용자 바꾸기") else Spacer(Modifier.height(40.dp))
        },
        bottom = {
            if (manage != null) LinkButton("이 사람 정보 고치기", { st.activeUser?.let { manage(it.id) } }, Modifier.align(Alignment.CenterHorizontally))
        },
    ) {
        Text("누가 사용하나요?", style = MaterialTheme.typography.headlineMedium)
        Text("사람마다 입맛과 먹은 음식의 염도를 따로 기억해요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
        Spacer(Modifier.height(8.dp))
        PeopleGrid(st, onPick = { vm.selectUser(it); onPicked() }, onAdd = onAdd)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeopleGrid(st: MeterUiState, onPick: (String) -> Unit, onAdd: () -> Unit) {
    val c = Salt.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp), maxItemsInEachRow = 3) {
        st.users.forEach { u ->
            val me = u.id == st.activeUser?.id
            Column(
                Modifier.width(100.dp).clip(RoundedCornerShape(20.dp))
                    .selectable(me, role = Role.Button) { onPick(u.id) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Avatar(u, 72.dp, selected = me)
                Text(u.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 1)
                Text(tasteName(u.defaultTargetPct), style = MaterialTheme.typography.bodySmall, color = c.ink2)
            }
        }
        Column(
            Modifier.width(100.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onAdd).padding(vertical = 10.dp)
                .semantics { contentDescription = "사람 추가" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(72.dp).clip(CircleShape).border(2.dp, c.ink3, CircleShape), contentAlignment = Alignment.Center) {
                Text("+", style = MaterialTheme.typography.headlineMedium, color = c.ink2)
            }
            Text("추가", style = MaterialTheme.typography.titleMedium, color = c.ink2)
        }
    }
}

fun tasteName(pct: Double): String =
    (Wording.presets.firstOrNull { kotlin.math.abs(it.pct - pct) < 0.005 }?.label ?: "직접") + " 입맛"

/** Create (first run / "+ 추가") or edit a person. */
@Composable
fun ProfileEditScreen(st: MeterUiState, vm: MeterViewModel, editId: String?, first: Boolean, onDone: () -> Unit, onBack: (() -> Unit)?) {
    val c = Salt.colors
    val existing = st.users.firstOrNull { it.id == editId }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var color by remember { mutableIntStateOf(existing?.colorIndex ?: (st.users.size % AvatarColors.size)) }
    var target by remember { mutableDoubleStateOf(existing?.defaultTargetPct ?: Wording.DEFAULT_TARGET) }
    var confirmDelete by remember { mutableStateOf(false) }
    FlowScaffold(
        header = {
            if (onBack != null) StepHeader(0, 0, close = false, onNav = onBack, title = if (existing != null) "사람 정보" else "사람 추가")
            else Spacer(Modifier.height(48.dp))
        },
        bottom = {
            PrimaryButton(if (existing != null) "저장" else if (first) "시작하기" else "추가", {
                if (existing != null) vm.updateUser(existing.copy(name = name.trim().ifEmpty { existing.name }, colorIndex = color, defaultTargetPct = target))
                else vm.addUser(name, color, target)
                onDone()
            }, enabled = name.isNotBlank())
            if (existing != null && st.users.size > 1) LinkButton("이 사람 지우기", { confirmDelete = true }, Modifier.align(Alignment.CenterHorizontally), color = c.high)
        },
    ) {
        if (first) Text("시작하기 3 / 3", style = MaterialTheme.typography.titleSmall, color = c.primary)
        Text(if (first) "누가 사용하나요?" else if (existing != null) "${existing.name}님 정보" else "함께 쓰는 사람을 추가해요", style = MaterialTheme.typography.headlineMedium)
        if (first) Text("사람마다 입맛과 먹은 음식의 염도를 따로 기억해요. 가족은 나중에 설정에서 더 추가할 수 있어요.", style = MaterialTheme.typography.bodyLarge, color = c.ink2)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
            Avatar(UserProfile("preview", name.ifBlank { "?" }, color), 88.dp)
        }
        OutlinedTextField(name, { name = it.take(10) }, Modifier.fillMaxWidth(), label = { Text("이름 또는 별명") }, placeholder = { Text("예: 엄마, 민지") }, singleLine = true)
        Text("색", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AvatarColors.forEachIndexed { i, col ->
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(col)
                        .then(if (i == color) Modifier.border(3.dp, c.ink, CircleShape) else Modifier)
                        .selectable(i == color, role = Role.RadioButton) { color = i }
                        .semantics { contentDescription = "색 ${i + 1}" },
                )
            }
        }
        Text("평소 입맛", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Wording.presets.forEach { p ->
                ChoiceTile(p.label, Wording.pct(p.pct, 1), kotlin.math.abs(target - p.pct) < 0.005, { target = p.pct }, Modifier.weight(1f))
            }
        }
        Text("처음 만드는 음식은 이 간으로 안내하고, 만들수록 음식마다 내 입맛을 배워요.", style = MaterialTheme.typography.bodySmall, color = c.ink2)
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("${existing.name}님을 지울까요?") },
            text = { Text("이 사람의 입맛 설정이 사라져요. 함께 남긴 요리 기록은 그대로 남아요.") },
            confirmButton = { TextButton(onClick = { vm.deleteUser(existing.id); confirmDelete = false; onDone() }) { Text("지우기", color = c.high) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

/** Avatar + name chip used in headers; tap to switch person. */
@Composable
fun WhoChip(st: MeterUiState, onClick: () -> Unit) {
    val c = Salt.colors
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(c.surface).clickable(onClick = onClick)
            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
            .semantics { contentDescription = "사용자 바꾸기" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avatar(st.activeUser, 32.dp)
        Text(st.activeUser?.name ?: "나", style = MaterialTheme.typography.titleSmall)
        Canvas(Modifier.size(10.dp)) {
            val w = size.width
            drawLine(c.ink3, androidx.compose.ui.geometry.Offset(w * 0.1f, w * 0.3f), androidx.compose.ui.geometry.Offset(w * 0.5f, w * 0.7f), 2.dp.toPx())
            drawLine(c.ink3, androidx.compose.ui.geometry.Offset(w * 0.5f, w * 0.7f), androidx.compose.ui.geometry.Offset(w * 0.9f, w * 0.3f), 2.dp.toPx())
        }
    }
}
