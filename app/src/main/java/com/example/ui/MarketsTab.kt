package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Bet
import com.example.data.BetOption
import com.example.data.Wager
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val QUICK_BET_TEMPLATES = listOf(
    "Kommt jemand mehr als 15 Min zu spät?",
    "Geht heute noch ein Glas zu Bruch?",
    "Bestellt jemand nach 0 Uhr noch Essen?",
    "Schläft jemand vor 2 Uhr ein?"
)

private data class TimerPreset(val label: String, val minutes: Int)

private val BET_TIMER_PRESETS = listOf(
    TimerPreset("Ohne", 0),
    TimerPreset("1m", 1),
    TimerPreset("3m", 3),
    TimerPreset("5m", 5),
    TimerPreset("15m", 15),
    TimerPreset("30m", 30),
    TimerPreset("1h", 60)
)

private fun formatCountdown(remainingMs: Long): String {
    if (remainingMs <= 0L) return "00:00"
    val totalSec = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarketsTab(
    currentUserId: String,
    roomCreatorId: String,
    userCoins: Int,
    bets: List<Bet>,
    savedBetQuestions: List<String> = emptyList(),
    userWagers: Map<String, Wager>,
    allWagersByBet: Map<String, List<Wager>>,
    isAiLoading: Boolean,
    onRefillMyCoins: () -> Unit,
    onCreateCustomBet: (question: String, category: String, options: List<String>, closesAt: Long) -> Unit,
    onDeleteBet: (betId: String) -> Unit,
    onPlaceWager: (betId: String, optionId: String, optionLabel: String, amount: Int) -> Unit,
    onResolveBet: (betId: String, winningOptionId: String, winningOptionLabel: String) -> Unit,
    onCancelAndRefundBet: (betId: String) -> Unit,
    onGenerateAiBets: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var statusFilter by remember { mutableStateOf("all") }
    var showNewBetDialog by remember { mutableStateOf(false) }
    var selectedBetForWager by remember { mutableStateOf<Bet?>(null) }
    var selectedOptionForWager by remember { mutableStateOf<BetOption?>(null) }
    var wagerAmountInput by remember { mutableStateOf("100") }
    var betToResolve by remember { mutableStateOf<Bet?>(null) }

    // Efficient 1-second live clock ONLY while any open bet has an active countdown timer
    val hasActiveTimer = remember(bets) { bets.any { it.status == "open" && it.closesAt > 0L } }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(hasActiveTimer) {
        if (hasActiveTimer) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        } else {
            nowMs = System.currentTimeMillis()
        }
    }

    val filteredBets = remember(bets, statusFilter) {
        when (statusFilter) {
            "open" -> bets.filter { it.status == "open" }
            "resolved" -> bets.filter { it.status == "resolved" }
            else -> bets
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Low Coins Rescue Banner
        if (userCoins < 100) {
            Surface(
                onClick = onRefillMyCoins,
                shape = RoundedCornerShape(16.dp),
                color = SolarGoldContainer,
                border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("low_coins_refill_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = SolarGold)
                        Text(
                            text = "Wenig Coins ($userCoins) • Tippen für +500",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Icon(Icons.Default.AddCircle, contentDescription = "Nachladen", tint = SolarGold)
                }
            }
        }

        // Primary 1-Click Action Row: + Neue Wette (Primary Blue) | KI-Ideen
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { showNewBetDialog = true },
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .weight(1.35f)
                    .height(50.dp)
                    .testTag("open_new_bet_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("Neue Wette", fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }

            OutlinedButton(
                onClick = { if (!isAiLoading) onGenerateAiBets() },
                enabled = !isAiLoading,
                shape = RoundedCornerShape(15.dp),
                border = BorderStroke(1.dp, ObsidianBorderBright),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = ObsidianSurface,
                    contentColor = TextPrimary
                ),
                modifier = Modifier
                    .weight(0.65f)
                    .height(50.dp)
                    .testTag("ai_bets_button")
            ) {
                if (isAiLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NeonMint)
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = NeonMint, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("KI", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }

        // Clean 3-pill Filter Bar
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("all" to "Alle", "open" to "Offen", "resolved" to "Beendet").forEach { (key, label) ->
                    val selected = statusFilter == key
                    Surface(
                        onClick = { statusFilter = key },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) ElectricVioletContainer else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.6f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (selected) ElectricViolet else TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (filteredBets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ElectricVioletContainer,
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.TrendingUp,
                                    contentDescription = null,
                                    tint = ElectricViolet,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Text(
                            text = "Noch keine Wetten",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tippe oben auf + Neue Wette (auch mit optionalem Timer).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 128.dp)
            ) {
                items(filteredBets, key = { it.id }) { bet ->
                    val myWager = userWagers[bet.id]
                    val betWagers = allWagersByBet[bet.id].orEmpty()
                    val canManage = bet.createdBy == currentUserId || roomCreatorId == currentUserId
                    PolymarketProCard(
                        bet = bet,
                        nowMs = nowMs,
                        myWager = myWager,
                        allWagers = betWagers,
                        canManage = canManage,
                        onSelectOption = { opt ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedBetForWager = bet
                            selectedOptionForWager = opt
                            wagerAmountInput = minOf(100, userCoins.coerceAtLeast(10)).toString()
                        },
                        onRequestResolve = { betToResolve = bet },
                        onDelete = { onDeleteBet(bet.id) }
                    )
                }
            }
        }
    }

    // 1-Click Custom Bet Composer with Optional Countdown Timer
    if (showNewBetDialog) {
        var question by remember { mutableStateOf("") }
        var isCustomOptions by remember { mutableStateOf(false) }
        val customOptions = remember { mutableStateListOf("", "") }
        var selectedTimerMinutes by remember { mutableIntStateOf(0) }

        AlertDialog(
            onDismissRequest = { showNewBetDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Neue Wette", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        label = { Text("Wettfrage") },
                        placeholder = { Text("z. B. Wer zahlt die nächste Runde?") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_bet_question_input")
                    )

                    // 1-Tap Quick Templates (or saved ideas)
                    val suggestions = remember(savedBetQuestions) {
                        (savedBetQuestions.take(3) + QUICK_BET_TEMPLATES).distinct().take(4)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestions.forEach { tpl ->
                            SuggestionChip(
                                onClick = { question = tpl },
                                label = { Text(tpl, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    // Optional Countdown Timer Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Timer,
                                contentDescription = null,
                                tint = if (selectedTimerMinutes > 0) SolarGold else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (selectedTimerMinutes > 0) {
                                    "Zeitlimit: $selectedTimerMinutes Min"
                                } else {
                                    "Zeitlimit (optional)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedTimerMinutes > 0) SolarGold else TextSecondary
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BET_TIMER_PRESETS.forEach { preset ->
                                val selected = selectedTimerMinutes == preset.minutes
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedTimerMinutes = preset.minutes },
                                    label = {
                                        Text(
                                            text = preset.label,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag("bet_timer_${preset.minutes}m")
                                )
                            }
                        }
                    }

                    // Options Toggle: Ja/Nein (Default) or Custom (2-6)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isCustomOptions,
                            onClick = { isCustomOptions = false },
                            label = { Text("Ja / Nein") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = isCustomOptions,
                            onClick = { isCustomOptions = true },
                            label = { Text("Eigene (2–6)") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_options_mode_chip")
                        )
                    }

                    if (isCustomOptions) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            customOptions.forEachIndexed { idx, optText ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    OutlinedTextField(
                                        value = optText,
                                        onValueChange = { customOptions[idx] = it },
                                        label = { Text("Option ${idx + 1}") },
                                        placeholder = { Text(if (idx == 0) "z. B. Max" else "z. B. Lisa") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("custom_option_input_$idx")
                                    )
                                    if (customOptions.size > 2) {
                                        IconButton(onClick = { customOptions.removeAt(idx) }) {
                                            Icon(Icons.Default.Close, contentDescription = "Entfernen")
                                        }
                                    }
                                }
                            }
                            if (customOptions.size < 6) {
                                TextButton(
                                    onClick = { customOptions.add("") },
                                    modifier = Modifier.testTag("add_custom_option_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Weitere Option")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                val finalOptions = if (isCustomOptions) {
                    customOptions.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                } else {
                    listOf("Ja", "Nein")
                }
                Button(
                    onClick = {
                        val closesAt = if (selectedTimerMinutes > 0) {
                            System.currentTimeMillis() + selectedTimerMinutes * 60_000L
                        } else 0L
                        onCreateCustomBet(question.trim(), "Party", finalOptions, closesAt)
                        showNewBetDialog = false
                    },
                    enabled = question.isNotBlank() && finalOptions.size >= 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_create_bet_button")
                ) {
                    Text("Starten", fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewBetDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Fast Place Wager Dialog
    if (selectedBetForWager != null && selectedOptionForWager != null) {
        val bet = selectedBetForWager!!
        val option = selectedOptionForWager!!
        val amount = wagerAmountInput.toIntOrNull() ?: 0
        val projectedTotal = bet.totalPool() + amount
        val projectedOptionPool = option.totalCoins + amount
        val estimatedPayout = if (amount > 0 && projectedOptionPool > 0) {
            ((amount.toDouble() / projectedOptionPool.toDouble()) * projectedTotal.toDouble()).roundToInt()
        } else 0

        AlertDialog(
            onDismissRequest = {
                selectedBetForWager = null
                selectedOptionForWager = null
            },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Setzen: ${option.label}", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = bet.question,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = wagerAmountInput,
                        onValueChange = { input -> wagerAmountInput = input.filter { it.isDigit() } },
                        label = { Text("Einsatz (Guthaben: $userCoins)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(50, 100, 250).forEach { preset ->
                            AssistChip(
                                onClick = { wagerAmountInput = minOf(preset, userCoins).toString() },
                                label = { Text("$preset", fontFamily = MonoFontFamily) }
                            )
                        }
                        AssistChip(
                            onClick = { wagerAmountInput = userCoins.toString() },
                            label = { Text("All-In", color = SolarGold, fontWeight = FontWeight.Bold) }
                        )
                    }
                    if (amount > 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = NeonMintContainer,
                            border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Möglicher Gewinn", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Text(
                                    text = "~$estimatedPayout Coins",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = NeonMint
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPlaceWager(bet.id, option.id, option.label, amount)
                        selectedBetForWager = null
                        selectedOptionForWager = null
                    },
                    enabled = amount in 1..userCoins && bet.isBettingOpen(nowMs),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_wager_button")
                ) {
                    Text("Setzen", fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        selectedBetForWager = null
                        selectedOptionForWager = null
                    }
                ) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Resolve Market Dialog
    if (betToResolve != null) {
        val bet = betToResolve!!
        val options = bet.resolvedOptions()
        AlertDialog(
            onDismissRequest = { betToResolve = null },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Ergebnis festlegen", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(bet.question, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Pot: ${bet.totalPool()} Coins werden automatisch ausgezahlt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    options.forEach { opt ->
                        Button(
                            onClick = {
                                onResolveBet(bet.id, opt.id, opt.label)
                                betToResolve = null
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ObsidianCardElevated,
                                contentColor = NeonMint
                            ),
                            border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${opt.label} gewinnt", fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider(color = ObsidianBorder)
                    OutlinedButton(
                        onClick = {
                            onCancelAndRefundBet(bet.id)
                            betToResolve = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cancel_refund_bet_button")
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null, tint = CoralRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stornieren & erstatten", color = CoralRed, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { betToResolve = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PolymarketProCard(
    bet: Bet,
    nowMs: Long,
    myWager: Wager?,
    allWagers: List<Wager>,
    canManage: Boolean,
    onSelectOption: (BetOption) -> Unit,
    onRequestResolve: () -> Unit,
    onDelete: () -> Unit
) {
    val options = bet.resolvedOptions()
    val totalPool = bet.totalPool()
    val isOpen = bet.status == "open"
    val isExpired = isOpen && bet.isTimeExpired(nowMs)
    val canBet = isOpen && !isExpired
    val remainingMs = if (bet.closesAt > 0L) (bet.closesAt - nowMs).coerceAtLeast(0L) else 0L

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(
            1.dp,
            when {
                !isOpen -> NeonMint.copy(alpha = 0.45f)
                isExpired -> CoralRed.copy(alpha = 0.5f)
                else -> ObsidianBorder
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Meta Row: Pot + Optional Live Countdown Badge + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isOpen) SolarGoldContainer else NeonMintContainer
                    ) {
                        Text(
                            text = if (isOpen) "POT $totalPool" else "SIEGER: ${(bet.outcomeLabel ?: bet.outcome ?: "-").uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (isOpen) SolarGold else NeonMint,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Live Countdown Pill (when timer was set!)
                    if (isOpen && bet.closesAt > 0L) {
                        val timerColor = when {
                            isExpired -> CoralRed
                            remainingMs <= 15_000L -> CoralRed
                            remainingMs <= 60_000L -> SolarGold
                            else -> ElectricViolet
                        }
                        val timerBg = when {
                            isExpired || remainingMs <= 15_000L -> CoralRedContainer
                            remainingMs <= 60_000L -> SolarGoldContainer
                            else -> ElectricVioletContainer
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = timerBg,
                            border = BorderStroke(1.dp, timerColor.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isExpired) Icons.Default.LockClock else Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = timerColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isExpired) "EINSATZ ZU" else formatCountdown(remainingMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = timerColor
                                )
                            }
                        }
                    }
                }

                if (canManage && isOpen && totalPool == 0) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Wette löschen",
                            tint = CoralRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Question + Creator
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = bet.question,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = "von ${bet.createdByName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            // Animated Odds Option Bars
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { idx, opt ->
                    val rawProb = if (totalPool > 0) {
                        opt.totalCoins.toFloat() / totalPool.toFloat()
                    } else {
                        1f / options.size.coerceAtLeast(1).toFloat()
                    }
                    val animatedProb by animateFloatAsState(
                        targetValue = rawProb.coerceIn(0f, 1f),
                        label = "probFill"
                    )
                    val pct = (rawProb * 100f).roundToInt()
                    val multiplierText = if (opt.totalCoins > 0 && totalPool > 0) {
                        String.format(Locale.GERMANY, "%.2fx", totalPool.toDouble() / opt.totalCoins.toDouble())
                    } else {
                        "1,00x"
                    }
                    val isWinner = !isOpen && (bet.outcome == opt.id || bet.outcomeLabel == opt.label)
                    val isMyPick = myWager?.effectiveOptionId() == opt.id

                    val accentColor = when {
                        isWinner -> NeonMint
                        idx == 0 -> NeonMint
                        idx == 1 -> CoralRed
                        idx == 2 -> ElectricViolet
                        else -> SolarGold
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianBg)
                            .clickable(enabled = canBet) { onSelectOption(opt) }
                    ) {
                        Box(modifier = Modifier.matchParentSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animatedProb.coerceAtLeast(0.03f))
                                    .background(accentColor.copy(alpha = if (isWinner) 0.28f else if (canBet) 0.16f else 0.09f))
                            )
                        }

                        Surface(
                            color = Color.Transparent,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (isWinner || isMyPick) 1.5.dp else 1.dp,
                                color = when {
                                    isWinner -> NeonMint
                                    isMyPick -> ElectricViolet
                                    !canBet -> ObsidianBorder
                                    else -> accentColor.copy(alpha = 0.35f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isWinner) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = NeonMint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = opt.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (canBet || isWinner || isMyPick) TextPrimary else TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = multiplierText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        color = TextSecondary
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (canBet || isWinner) accentColor else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Friend Picks
            if (allWagers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allWagers.forEach { w ->
                        val pickLabel = w.optionLabel.ifBlank { w.option }
                        Surface(
                            shape = CircleShape,
                            color = ObsidianCard,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Text(
                                text = "${w.userName.ifBlank { "Spieler" }} • ${w.amount} auf $pickLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // User's active wager banner
            if (myWager != null) {
                val won = !isOpen && myWager.payoutAmount > 0 && bet.outcome != "cancelled"
                val refunded = !isOpen && bet.outcome == "cancelled"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        won -> NeonMintContainer
                        refunded -> SolarGoldContainer
                        else -> ElectricVioletContainer.copy(alpha = 0.7f)
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            won -> NeonMint.copy(alpha = 0.6f)
                            refunded -> SolarGold.copy(alpha = 0.5f)
                            else -> ElectricViolet.copy(alpha = 0.4f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val label = myWager.optionLabel.ifBlank { myWager.option }
                    val statusMsg = when {
                        isOpen -> "Dein Tipp: ${myWager.amount} Coins auf \"$label\""
                        refunded -> "Storniert: ${myWager.amount} Coins erstattet"
                        won -> "Gewonnen! +${myWager.payoutAmount} Coins"
                        else -> "Gesetzt: ${myWager.amount} Coins auf \"$label\""
                    }
                    Text(
                        text = statusMsg,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            won -> NeonMint
                            refunded -> SolarGold
                            else -> TextPrimary
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            if (canManage && isOpen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onRequestResolve,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isExpired) SolarGold else ObsidianBorderBright)
                    ) {
                        Icon(Icons.Default.Gavel, contentDescription = null, tint = SolarGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auswerten", color = if (isExpired) SolarGold else TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
