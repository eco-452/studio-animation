package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CharacterAction
import com.example.model.CharacterId
import com.example.model.CharacterState
import com.example.model.FaceExpression
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.ThirdMint

@Composable
fun HoldActionButton(
    label: String,
    accent: Color,
    tag: String,
    contentDesc: String,
    onHoldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    minSizeDp: Int = 36
) {
    var pressed by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "btn_scale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .minimumInteractiveComponentSize()
            .height(minSizeDp.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(
                if (pressed) Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.78f)))
                else Brush.verticalGradient(listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.14f)))
            )
            .border(
                width = if (pressed) 1.5.dp else 1.dp,
                color = if (pressed) Color.White else accent.copy(alpha = 0.72f),
                shape = RoundedCornerShape(11.dp)
            )
            .testTag(tag)
            .semantics { contentDescription = contentDesc }
            .pointerInput(tag) {
                awaitPointerEventScope {
                    var activePointerId: Long? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val downChange = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                        if (activePointerId == null && downChange != null) {
                            activePointerId = downChange.id.value
                            pressed = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onHoldChange(true)
                            downChange.consume()
                        } else if (activePointerId != null) {
                            val tracked = event.changes.firstOrNull { it.id.value == activePointerId }
                            if (tracked == null || !tracked.pressed) {
                                activePointerId = null
                                pressed = false
                                onHoldChange(false)
                            } else {
                                tracked.consume()
                            }
                        }
                    }
                }
            }
            .padding(horizontal = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (pressed) Color.White else TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
fun CharacterGameController(
    state: CharacterState,
    accent: Color,
    onActionHeld: (CharacterId, CharacterAction, Boolean) -> Unit,
    onExpression: (CharacterId, FaceExpression) -> Unit,
    onToggleExit: (CharacterId) -> Unit,
    onToggleVisible: (CharacterId) -> Unit,
    modifier: Modifier = Modifier
) {
    val prefix = state.id.name.lowercase()
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(Color(0xD2151C34), Color(0xC60D1224))))
            .border(1.3.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Header badge + active dot + 10 Face Emoji pills
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (state.combinedActions.isNotEmpty()) Color(0xFF4BFFAE) else accent.copy(alpha = 0.6f))
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = state.id.labelBn,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 4.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FaceExpression.entries.forEach { expr ->
                    val selected = state.expression == expr
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (selected) accent else StudioSurfaceHigh.copy(alpha = 0.85f))
                            .border(if (selected) 1.dp else 0.dp, if (selected) Color.White else Color.Transparent, CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExpression(state.id, expr)
                            }
                            .testTag("${prefix}_face_${expr.name.lowercase()}")
                            .semantics { contentDescription = "${state.id.labelBn} ${expr.labelBn}" }
                    ) {
                        Text(text = expr.emoji, fontSize = 14.sp)
                    }
                }
            }
        }

        // D-pad row
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
            HoldActionButton("◀", accent, "${prefix}_left", "বামে হাঁটা", { onActionHeld(state.id, CharacterAction.WALK_LEFT, it) }, Modifier.weight(1f), 34)
            HoldActionButton("⬆", accent, "${prefix}_near", "কাছে আসা", { onActionHeld(state.id, CharacterAction.MOVE_NEAR, it) }, Modifier.weight(1f), 34)
            HoldActionButton("⬇", accent, "${prefix}_far", "দূরে যাওয়া", { onActionHeld(state.id, CharacterAction.MOVE_FAR, it) }, Modifier.weight(1f), 34)
            HoldActionButton("▶", accent, "${prefix}_right", "ডানে হাঁটা", { onActionHeld(state.id, CharacterAction.WALK_RIGHT, it) }, Modifier.weight(1f), 34)
        }

        // Arms & Legs row
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
            HoldActionButton("👋বা", accent, "${prefix}_wave_l", "বাম হাত নাড়া", { onActionHeld(state.id, CharacterAction.WAVE_LEFT, it) }, Modifier.weight(1f), 34)
            HoldActionButton("👋ডা", accent, "${prefix}_wave_r", "ডান হাত নাড়া", { onActionHeld(state.id, CharacterAction.WAVE_RIGHT, it) }, Modifier.weight(1f), 34)
            HoldActionButton("🙌", accent, "${prefix}_wave_b", "দুই হাত নাড়া", { onActionHeld(state.id, CharacterAction.WAVE_BOTH, it) }, Modifier.weight(1f), 34)
            HoldActionButton("🦵বা", accent, "${prefix}_kick_l", "বাম পা লাথি", { onActionHeld(state.id, CharacterAction.KICK_LEFT, it) }, Modifier.weight(1f), 34)
            HoldActionButton("🦵ডা", accent, "${prefix}_kick_r", "ডান পা লাথি", { onActionHeld(state.id, CharacterAction.KICK_RIGHT, it) }, Modifier.weight(1f), 34)
        }

        // Dance, Talk, Exit/Enter, Hide/Show
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
            HoldActionButton("💃", accent, "${prefix}_dance", "নাচ", { onActionHeld(state.id, CharacterAction.DANCE, it) }, Modifier.weight(1f), 34)
            HoldActionButton("💬", accent, "${prefix}_talk", "মুখ নাড়া", { onActionHeld(state.id, CharacterAction.TALK, it) }, Modifier.weight(1f), 34)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (state.exited) accent else StudioSurfaceHigh)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleExit(state.id)
                    }
                    .testTag("${prefix}_exit")
                    .semantics { contentDescription = "বেরিয়ে যাওয়া বা ঢোকা" }
            ) { Text("🚪", fontSize = 14.sp) }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (!state.visible) Color(0xFF4A2842) else StudioSurfaceHigh)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleVisible(state.id)
                    }
                    .testTag("${prefix}_hide")
                    .semantics { contentDescription = "লুকানো বা দেখানো" }
            ) { Text(if (state.visible) "👁" else "🙈", fontSize = 14.sp) }
        }
    }
}

@Composable
fun ThirdMiniController(
    state: CharacterState,
    onActionHeld: (CharacterId, CharacterAction, Boolean) -> Unit,
    onExpression: (CharacterId, FaceExpression) -> Unit,
    onToggleVisible: (CharacterId) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xCE0F222A), Color(0xCE142A33))))
            .border(1.2.dp, ThirdMint.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(state.thirdType.emoji, fontSize = 15.sp)
        Spacer(Modifier.width(2.dp))
        HoldActionButton("◀", ThirdMint, "third_left", "বামে", { onActionHeld(CharacterId.THIRD, CharacterAction.WALK_LEFT, it) }, Modifier.width(34.dp), 30)
        HoldActionButton("▶", ThirdMint, "third_right", "ডানে", { onActionHeld(CharacterId.THIRD, CharacterAction.WALK_RIGHT, it) }, Modifier.width(34.dp), 30)
        HoldActionButton("⬆", ThirdMint, "third_near", "কাছে", { onActionHeld(CharacterId.THIRD, CharacterAction.MOVE_NEAR, it) }, Modifier.width(34.dp), 30)
        HoldActionButton("⬇", ThirdMint, "third_far", "দূরে", { onActionHeld(CharacterId.THIRD, CharacterAction.MOVE_FAR, it) }, Modifier.width(34.dp), 30)
        HoldActionButton("💃", ThirdMint, "third_dance", "নাচ", { onActionHeld(CharacterId.THIRD, CharacterAction.DANCE, it) }, Modifier.width(34.dp), 30)
        HoldActionButton("💬", ThirdMint, "third_talk", "মুখ", { onActionHeld(CharacterId.THIRD, CharacterAction.TALK, it) }, Modifier.width(34.dp), 30)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(30.dp)
                .clip(CircleShape)
                .background(StudioSurfaceHigh)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val next = FaceExpression.entries[(state.expression.ordinal + 1) % FaceExpression.entries.size]
                    onExpression(CharacterId.THIRD, next)
                }
        ) { Text(state.expression.emoji, fontSize = 14.sp) }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(30.dp)
                .clip(CircleShape)
                .background(if (!state.visible) Color(0xFF4A2842) else StudioSurfaceHigh)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleVisible(CharacterId.THIRD)
                }
        ) { Text(if (state.visible) "👁" else "🙈", fontSize = 13.sp) }
    }
}
