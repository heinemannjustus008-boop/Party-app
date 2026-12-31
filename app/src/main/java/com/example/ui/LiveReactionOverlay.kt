package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PartyReaction
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

val PARTY_REACTION_EMOJIS = listOf("🔥", "😂", "🍻", "🎉", "💀", "🏆")

private data class FloatingEmojiBurst(
    val id: String,
    val emoji: String,
    val senderName: String,
    val startXFraction: Float,
    val driftAmp: Float,
    val sizeSp: Float,
    val delayMs: Int
)

/**
 * Full-screen non-blocking floating live party reaction overlay.
 * Triggers smooth rising emoji bursts whenever any friend in the room sends a reaction.
 */
@Composable
fun LiveReactionOverlay(
    latestReaction: PartyReaction?,
    modifier: Modifier = Modifier
) {
    val activeBursts = remember { mutableStateListOf<FloatingEmojiBurst>() }
    var lastHandledNonce by remember { mutableStateOf("") }
    var activeToast by remember { mutableStateOf<PartyReaction?>(null) }

    LaunchedEffect(latestReaction?.nonce) {
        val r = latestReaction ?: return@LaunchedEffect
        if (r.nonce.isBlank() || r.nonce == lastHandledNonce || r.emoji.isBlank()) return@LaunchedEffect
        val ageMs = System.currentTimeMillis() - r.sentAt
        // Ignore stale reactions from older sessions (> 20s old)
        if (r.sentAt > 0L && ageMs > 20_000L) {
            lastHandledNonce = r.nonce
            return@LaunchedEffect
        }
        lastHandledNonce = r.nonce
        activeToast = r

        val count = 7
        val spawned = (0 until count).map { idx ->
            FloatingEmojiBurst(
                id = "${r.nonce}_$idx",
                emoji = r.emoji,
                senderName = r.senderName,
                startXFraction = 0.14f + Random.nextFloat() * 0.72f,
                driftAmp = (Random.nextFloat() - 0.5f) * 64f,
                sizeSp = 28f + Random.nextFloat() * 14f,
                delayMs = idx * 75
            )
        }
        activeBursts.addAll(spawned)
        // Auto-cleanup after flight finishes
        launch {
            delay(2600L)
            activeBursts.removeAll(spawned.toSet())
        }
        launch {
            delay(2100L)
            if (activeToast?.nonce == r.nonce) {
                activeToast = null
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        activeBursts.forEach { burst ->
            key(burst.id) {
                RisingEmojiItem(
                    burst = burst,
                    containerWidthPx = widthPx,
                    containerHeightPx = heightPx
                )
            }
        }

        // Sleek floating sender badge at top-center
        AnimatedVisibility(
            visible = activeToast != null,
            enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.85f),
            exit = fadeOut(tween(260)) + scaleOut(tween(220), targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        ) {
            val toast = activeToast
            if (toast != null) {
                Surface(
                    shape = CircleShape,
                    color = GlassNavSurface,
                    border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.45f)),
                    shadowElevation = 12.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = toast.emoji, fontSize = 18.sp)
                        Text(
                            text = toast.senderName.ifBlank { "Freund" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RisingEmojiItem(
    burst: FloatingEmojiBurst,
    containerWidthPx: Float,
    containerHeightPx: Float
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(burst.id) {
        if (burst.delayMs > 0) delay(burst.delayMs.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1950, easing = LinearEasing)
        )
    }

    val p = progress.value
    if (p > 0f && p < 1f) {
        val eased = FastOutSlowInEasing.transform(p)
        val startY = containerHeightPx * 0.86f
        val endY = containerHeightPx * 0.14f
        val y = startY + (endY - startY) * eased
        val sway = sin(p * Math.PI * 2.5).toFloat() * burst.driftAmp
        val x = (containerWidthPx * burst.startXFraction + sway).coerceIn(24f, containerWidthPx - 90f)
        val alpha = when {
            p < 0.12f -> p / 0.12f
            p > 0.72f -> (1f - p) / 0.28f
            else -> 1f
        }.coerceIn(0f, 1f)
        val scale = if (p < 0.18f) 0.55f + (p / 0.18f) * 0.55f else 1.1f - (p * 0.15f)

        Text(
            text = burst.emoji,
            fontSize = burst.sizeSp.sp,
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .scale(scale)
                .alpha(alpha)
        )
    }
}

/**
 * Compact OLED Live Reaction Dock paired seamlessly with the floating bottom nav bar.
 */
@Composable
fun LiveReactionTriggerAndTray(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSendReaction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.85f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.88f)
        ) {
            Surface(
                shape = CircleShape,
                color = GlassNavSurface,
                border = BorderStroke(1.dp, ObsidianBorderBright),
                shadowElevation = 20.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PARTY_REACTION_EMOJIS.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(ObsidianCardElevated.copy(alpha = 0.65f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSendReaction(emoji)
                                }
                                .testTag("reaction_emoji_$emoji"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingRoomBottomDock(
    items: List<FloatingNavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    onSendReaction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var reactionTrayOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Expandable 1-tap Party Reaction Bar directly above the dock
        AnimatedVisibility(
            visible = reactionTrayOpen,
            enter = fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.88f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.9f)
        ) {
            Surface(
                shape = CircleShape,
                color = GlassNavSurface,
                border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.45f)),
                shadowElevation = 20.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PARTY_REACTION_EMOJIS.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(ObsidianCardElevated.copy(alpha = 0.7f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSendReaction(emoji)
                                    reactionTrayOpen = false
                                }
                                .testTag("reaction_emoji_$emoji"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }
        }

        // Main Floating Row: 3-Tab Pill Bar + Circular Fire Reaction Trigger
        Row(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = GlassNavSurface,
                shadowElevation = 22.dp,
                border = BorderStroke(1.dp, ObsidianBorderBright.copy(alpha = 0.85f)),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val isSelected = index == selectedIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) item.accent.copy(alpha = 0.22f) else Color.Transparent
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onItemSelected(index)
                                    }
                                }
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = if (isSelected) item.accent else TextSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isSelected) item.accent else TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Dedicated 58dp Live Party Reaction Trigger
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    reactionTrayOpen = !reactionTrayOpen
                },
                shape = CircleShape,
                color = if (reactionTrayOpen) SolarGold else GlassNavSurface,
                border = BorderStroke(
                    1.dp,
                    if (reactionTrayOpen) SolarGold else SolarGold.copy(alpha = 0.55f)
                ),
                shadowElevation = 22.dp,
                modifier = Modifier
                    .size(62.dp)
                    .testTag("open_live_reaction_tray_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (reactionTrayOpen) Icons.Default.Close else Icons.Default.LocalFireDepartment,
                        contentDescription = if (reactionTrayOpen) "Reaktionen schließen" else "Live-Reaktion senden",
                        tint = if (reactionTrayOpen) OnSolarGold else SolarGold,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}
