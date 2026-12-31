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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Bet
import com.example.data.BetOption
import com.example.data.Wager
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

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
    showNewBetDialog: Boolean,
    onDismissNewBetDialog: () -> Unit,
    onOpenBatchBets: () -> Unit,
    onRefillMyCoins: () -> Unit,
    onCreateCustomBet: (question: String, category: String, options: List<String>) -> Unit,
    onDeleteBet: (betId: String) -> Unit,
    onPlaceWager: (betId: String, optionId: String, optionLabel: String, amount: Int) -> Unit,
    onResolveBet: (betId: String, winningOptionId: String, winningOptionLabel: String) -> Unit,
    onCancelAndRefundBet: (betId: String) -> Unit,
    onGenerateAiBets: () -> Unit
) {
    var statusFilter by remember { mutableStateOf("all") }
    var selectedBetForWager by remember { mutableStateOf<Bet?>(null) }
    var selectedOptionForWager by remember { mutableStateOf<BetOption?>(null) }
    var wagerAmountInput by remember { mutableStateOf("100") }
    var betToResolve by remember { mutableStateOf<Bet?>(null) }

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
        // Low Coins Rescue Banner (so nobody ever gets stuck at 0 Coins!)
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
                            text = "Wenig Coins ($userCoins)? Tippe für +500 Nachschub!",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Icon(Icons.Default.AddCircle, contentDescription = "Nachladen", tint = SolarGold)
                }
            }
        }

        // Clean 3-tab Filter Bar (never squeezes on compact phones)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianCard,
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
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) ElectricViolet else TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Secondary Quick Actions (Mehrere Wetten & KI-Ideen)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onOpenBatchBets,
                shape = RoundedCornerShape(14.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("batch_bets_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mehrere Wetten", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
                }
            }

            Surface(
                onClick = { if (!isAiLoading) onGenerateAiBets() },
                enabled = !isAiLoading,
                shape = RoundedCornerShape(14.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("ai_bets_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isAiLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = NeonMint)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = NeonMint, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("KI-Ideen", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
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
                    color = ObsidianCard,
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
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.TrendingUp,
                                    contentDescription = null,
                                    tint = ElectricViolet,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Text(
                            text = "Noch keine Märkte offen",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Starte unten rechts über + Neue Wette deinen eigenen Markt mit Ja/Nein oder 2–6 eigenen Antwortoptionen.",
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 176.dp)
            ) {
                items(filteredBets, key = { it.id }) { bet ->
                    val myWager = userWagers[bet.id]
                    val betWagers = allWagersByBet[bet.id].orEmpty()
                    val canManage = bet.createdBy == currentUserId || roomCreatorId == currentUserId
                    PolymarketProCard(
                        bet = bet,
                        myWager = myWager,
                        allWagers = betWagers,
                        canManage = canManage,
                        onSelectOption = { opt ->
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

    // Custom Market Creation Dialog
    if (showNewBetDialog) {
        var question by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Eigenes") }
        var isCustomOptions by remember { mutableStateOf(false) }
        val customOptions = remember { mutableStateListOf("", "") }

        AlertDialog(
            onDismissRequest = onDismissNewBetDialog,
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Eigene Wette erstellen", fontWeight = FontWeight.Bold) },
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
                        label = { Text("Wettfrage / Ereignis") },
                        placeholder = { Text("z.B. Wer zahlt die nächste Runde?") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_bet_question_input")
                    )

                    if (savedBetQuestions.isNotEmpty()) {
                        Text(
                            text = "Aus deinem Account (gespeichert):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ElectricViolet
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            savedBetQuestions.take(6).forEach { savedQ ->
                                SuggestionChip(
                                    onClick = { question = savedQ },
                                    label = { Text(savedQ, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }

                    Text("Kategorie", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Eigenes", "Party", "Insider", "Sport", "Timing").forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }

                    Text("Antwort-Optionen", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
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
                                        placeholder = { Text(if (idx == 0) "z.B. Max" else "z.B. Lisa") },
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
                        onCreateCustomBet(question.trim(), category, finalOptions)
                        onDismissNewBetDialog()
                    },
                    enabled = question.isNotBlank() && finalOptions.size >= 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_create_bet_button")
                ) {
                    Text("Markt starten")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissNewBetDialog) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Place Wager Dialog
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
            title = { Text("Setzen: ${option.label}", fontWeight = FontWeight.Bold) },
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
                        label = { Text("Einsatz (Verfügbar: $userCoins)") },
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
                            label = { Text("All-In", color = SolarGold) }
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
                    enabled = amount in 1..userCoins,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_wager_button")
                ) {
                    Text("Wette platzieren")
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
            title = { Text("Ergebnis festlegen", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(bet.question, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Welche Option ist eingetreten? Der Pot (${bet.totalPool()} Coins) wird automatisch ausgezahlt.",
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
                            Text("${opt.label} hat gewonnen", fontWeight = FontWeight.Bold)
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
                        Text("Stornieren & Coins erstatten", color = CoralRed, fontWeight = FontWeight.Bold)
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

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianCard,
        border = BorderStroke(
            1.dp,
            if (isOpen) ObsidianBorder else NeonMint.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Meta Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ObsidianCardElevated
                    ) {
                        Text(
                            text = bet.category.ifBlank { "Eigenes" }.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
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

            // Question
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = bet.question,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "Erstellt von ${bet.createdByName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            // Polymarket Pro Inline Probability Fill Bars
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
                            .clickable(enabled = isOpen) { onSelectOption(opt) }
                    ) {
                        // Subtle translucent probability fill background
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animatedProb.coerceAtLeast(0.03f))
                                    .background(accentColor.copy(alpha = if (isWinner) 0.28f else 0.16f))
                            )
                        }

                        // Border overlay & content
                        Surface(
                            color = Color.Transparent,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (isWinner || isMyPick) 1.5.dp else 1.dp,
                                color = when {
                                    isWinner -> NeonMint
                                    isMyPick -> ElectricViolet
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
                                        color = TextPrimary,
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
                                        color = accentColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Friend Picks Ticker (See who bet on what!)
            if (allWagers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Tipps in der Gruppe (${allWagers.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allWagers.forEach { w ->
                            val pickLabel = w.optionLabel.ifBlank { w.option }
                            Surface(
                                shape = CircleShape,
                                color = ObsidianCardElevated,
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) {
                                Text(
                                    text = "${w.userName.ifBlank { "Spieler" }} • ${w.amount} auf $pickLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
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
                        isOpen -> "Dein Einsatz: ${myWager.amount} Coins auf \"$label\""
                        refunded -> "Storniert: ${myWager.amount} Coins zurückerstattet"
                        won -> "Gewonnen! +${myWager.payoutAmount} Coins ausgezahlt"
                        else -> "Gesetzt: ${myWager.amount} Coins auf \"$label\" (Verloren)"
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
                        border = BorderStroke(1.dp, ObsidianBorderBright)
                    ) {
                        Icon(Icons.Default.Gavel, contentDescription = null, tint = SolarGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auswerten", color = TextPrimary)
                    }
                }
            }
        }
    }
}
