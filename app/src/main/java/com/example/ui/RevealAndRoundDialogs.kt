package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BingoCard
import com.example.data.NewRoundMode
import com.example.data.Room
import com.example.data.SmartBoardBuilder
import com.example.ui.theme.*

/**
 * Group-wide Reveal Gallery showing every player's Bingo board side-by-side
 * so everyone can compare, verify Bingos, and either keep playing or start a new round.
 */
@Composable
fun GroupRevealDialog(
    room: Room,
    bingoCards: List<BingoCard>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onRequestNewRound: () -> Unit
) {
    val sortedCards = bingoCards.sortedWith(
        compareByDescending<BingoCard> { it.bingoLineCount }
            .thenByDescending { card -> card.cells.count { it.checked } }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        shape = RoundedCornerShape(26.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SolarGoldContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = null,
                            tint = SolarGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Boards aufgedeckt!",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Runde ${room.roundNumber.coerceAtLeast(1)} • ${sortedCards.size} Spieler",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        },
        text = {
            if (sortedCards.isEmpty()) {
                Text(
                    text = "Noch keine Bingo-Boards vorhanden.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(sortedCards, key = { it.userId.ifBlank { it.id } }) { card ->
                        val n = card.gridSize.coerceIn(2, 5)
                        val checkedCount = card.cells.count { it.checked }
                        val totalCount = (n * n).coerceAtLeast(1)
                        val isFullHouse = checkedCount >= totalCount && card.cells.all { it.text.isNotBlank() }
                        val isMe = card.userId == currentUserId

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(
                                width = if (card.hasBingo) 1.5.dp else 1.dp,
                                color = if (card.hasBingo) NeonMint.copy(alpha = 0.7f) else ObsidianBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val lockPrefix = if (card.locked) "🔒 " else ""
                                    Text(
                                        text = if (isMe) "$lockPrefix${card.userName.ifBlank { "Du" }} (Du)" else "$lockPrefix${card.userName.ifBlank { "Spieler" }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = when {
                                            isFullHouse -> SolarGoldContainer
                                            card.hasBingo -> NeonMintContainer
                                            else -> ObsidianCardElevated
                                        }
                                    ) {
                                        Text(
                                            text = when {
                                                isFullHouse -> "FULL HOUSE!"
                                                card.hasBingo -> "${card.bingoLineCount}× BINGO"
                                                else -> "$checkedCount/$totalCount"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                isFullHouse -> SolarGold
                                                card.hasBingo -> NeonMint
                                                else -> TextSecondary
                                            },
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // Mini Grid
                                val winningIndices = remember(card) { SmartBoardBuilder.winningCellIndices(card) }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (r in 0 until n) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            for (c in 0 until n) {
                                                val idx = r * n + c
                                                val cell = card.cells.getOrNull(idx)
                                                val checked = cell?.checked == true
                                                val isWinningCell = idx in winningIndices
                                                Surface(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = when {
                                                        isWinningCell -> NeonMintContainer
                                                        checked -> NeonMintContainer.copy(alpha = 0.65f)
                                                        else -> ObsidianCard
                                                    },
                                                    border = BorderStroke(
                                                        width = if (isWinningCell) 1.5.dp else 1.dp,
                                                        color = when {
                                                            isWinningCell -> SolarGold
                                                            checked -> NeonMint
                                                            else -> ObsidianBorder
                                                        }
                                                    )
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(3.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = cell?.text?.ifBlank { "—" } ?: "—",
                                                            fontSize = when (n) {
                                                                2 -> 12.sp
                                                                3 -> 10.sp
                                                                else -> 8.sp
                                                            },
                                                            lineHeight = when (n) {
                                                                2 -> 14.sp
                                                                3 -> 12.sp
                                                                else -> 9.sp
                                                            },
                                                            textAlign = TextAlign.Center,
                                                            maxLines = 3,
                                                            overflow = TextOverflow.Ellipsis,
                                                            color = if (checked) NeonMint else TextSecondary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onRequestNewRound()
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("reveal_start_new_round_button")
            ) {
                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Neue Runde", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Weiter spielen", fontWeight = FontWeight.Bold)
            }
        }
    )
}

/**
 * Live Bingo Verification Dialog:
 * Immediately reveals ONLY the completed Bingo line(s) so the group can verify
 * whether the Bingo is legit, while keeping all remaining cells frosted/blurred
 * until the group confirms a full Reveal.
 */
@Composable
fun WinnerBingoVerifyDialog(
    room: Room,
    card: BingoCard,
    currentUserId: String,
    onDismiss: () -> Unit,
    onRequestFullReveal: () -> Unit
) {
    val n = card.gridSize.coerceIn(2, 5)
    val winningIndices = remember(card) { SmartBoardBuilder.winningCellIndices(card) }
    val showFullBoard = room.boardsRevealed || card.userId == currentUserId
    val checkedCount = card.cells.count { it.checked }
    val isFullHouse = checkedCount >= n * n && card.cells.all { it.text.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        shape = RoundedCornerShape(26.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = NeonMintContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = SolarGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = if (isFullHouse) {
                            "${card.userName.ifBlank { "Spieler" }} • FULL HOUSE!"
                        } else {
                            "${card.userName.ifBlank { "Spieler" }} hat BINGO!"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "${card.bingoLineCount}× Bingo-Reihe • Runde ${room.roundNumber.coerceAtLeast(1)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonMint,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (showFullBoard) NeonMintContainer else SolarGoldContainer,
                    border = BorderStroke(
                        1.dp,
                        if (showFullBoard) NeonMint.copy(alpha = 0.45f) else SolarGold.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (showFullBoard) Icons.Default.Visibility else Icons.Default.Verified,
                            contentDescription = null,
                            tint = if (showFullBoard) NeonMint else SolarGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (showFullBoard) {
                                "Komplettes Board sichtbar."
                            } else {
                                "Bingo-Reihe zum Prüfen aufgedeckt — der Rest bleibt geblurrt!"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0 until n) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (c in 0 until n) {
                                val idx = r * n + c
                                val cell = card.cells.getOrNull(idx)
                                val checked = cell?.checked == true
                                val isWinningCell = idx in winningIndices
                                val isVisibleCell = showFullBoard || isWinningCell

                                if (isVisibleCell) {
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f),
                                        shape = RoundedCornerShape(11.dp),
                                        color = when {
                                            isWinningCell -> NeonMintContainer
                                            checked -> NeonMintContainer.copy(alpha = 0.65f)
                                            else -> ObsidianSurface
                                        },
                                        border = BorderStroke(
                                            width = if (isWinningCell) 2.dp else 1.dp,
                                            color = when {
                                                isWinningCell -> SolarGold
                                                checked -> NeonMint
                                                else -> ObsidianBorder
                                            }
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = cell?.text?.ifBlank { "—" } ?: "—",
                                                fontSize = when (n) {
                                                    2 -> 13.sp
                                                    3 -> 11.sp
                                                    else -> 9.sp
                                                },
                                                lineHeight = when (n) {
                                                    2 -> 16.sp
                                                    3 -> 13.sp
                                                    else -> 11.sp
                                                },
                                                fontWeight = if (isWinningCell) FontWeight.Bold else FontWeight.Medium,
                                                textAlign = TextAlign.Center,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                color = if (isWinningCell || checked) NeonMint else TextSecondary
                                            )
                                        }
                                    }
                                } else {
                                    // Frosted & blurred secret cell (works securely across all Android versions)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f),
                                        shape = RoundedCornerShape(11.dp),
                                        color = ObsidianSurface.copy(alpha = 0.85f),
                                        border = BorderStroke(1.dp, ObsidianBorder.copy(alpha = 0.55f))
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            // Blurred abstract placeholder bars (never leaks secret cell text)
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(8.dp)
                                                    .blur(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.75f)
                                                        .height(6.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (checked) NeonMint.copy(alpha = 0.35f)
                                                            else TextMuted.copy(alpha = 0.35f)
                                                        )
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.55f)
                                                        .height(6.dp)
                                                        .clip(CircleShape)
                                                        .background(TextMuted.copy(alpha = 0.25f))
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.VisibilityOff,
                                                contentDescription = "Verdecktes Feld",
                                                tint = TextMuted.copy(alpha = 0.7f),
                                                modifier = Modifier.size(if (n >= 4) 13.dp else 16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonMint,
                    contentColor = Color.Black
                ),
                modifier = Modifier.testTag("verify_bingo_continue_button")
            ) {
                Text("Weiter spielen", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            if (!room.boardsRevealed) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onRequestFullReveal()
                    }
                ) {
                    Text("Alles aufdecken", color = SolarGold, fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}

/**
 * Safety confirmation before revealing all Bingo boards to the whole group.
 */
@Composable
fun RevealConfirmDialog(
    room: Room,
    playerCount: Int,
    onDismiss: () -> Unit,
    onConfirmReveal: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        shape = RoundedCornerShape(26.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SolarGoldContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = null,
                            tint = SolarGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = "Boards aufdecken?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Bist du dir wirklich sicher, dass du jetzt alle Bingo-Bretter in \"${room.name}\" aufdecken möchtest?",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Alle $playerCount Spieler sehen danach die Bretter der anderen und erhalten eine Live-Meldung. Ihr könnt danach trotzdem einfach weiterspielen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmReveal()
                    onDismiss()
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SolarGold,
                    contentColor = Color.Black
                ),
                modifier = Modifier.testTag("confirm_reveal_boards_button")
            ) {
                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ja, aufdecken", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
}

/**
 * Clean 3-option picker with a mandatory "Bist du wirklich sicher?" confirmation step
 * before resetting boards or coins for the entire group.
 */
@Composable
fun NewRoundDialog(
    room: Room,
    onDismiss: () -> Unit,
    onStartNewRound: (NewRoundMode) -> Unit
) {
    val nextRound = room.roundNumber.coerceAtLeast(1) + 1
    var pendingMode by remember { mutableStateOf<NewRoundMode?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = if (pendingMode == null) "Runde $nextRound starten" else "Wirklich sicher?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary
            )
        },
        text = {
            val selected = pendingMode
            if (selected == null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Wähle, wie eure nächste Runde in \"${room.name}\" aussehen soll:",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    NewRoundOptionCard(
                        title = "Neu mischen & weiter",
                        subtitle = if (room.customPool.isNotEmpty())
                            "Alle bekommen frisch gemischte Bretter aus dem Pool • Coins bleiben!"
                        else
                            "Alle Haken werden zurückgesetzt • Coins bleiben erhalten!",
                        icon = Icons.Default.Shuffle,
                        accent = NeonMint,
                        onClick = { pendingMode = NewRoundMode.SHUFFLE_POOL },
                        testTagName = "new_round_shuffle_option"
                    )

                    NewRoundOptionCard(
                        title = "Leere Bretter (Neu füllen)",
                        subtitle = "Alle Bretter werden geleert für komplett neue Insider • Coins bleiben!",
                        icon = Icons.Default.EditNote,
                        accent = ElectricViolet,
                        onClick = { pendingMode = NewRoundMode.FRESH_EMPTY },
                        testTagName = "new_round_empty_option"
                    )

                    NewRoundOptionCard(
                        title = "Komplett-Reset (+ Coins)",
                        subtitle = "Neue Bretter UND alle starten wieder mit ${room.startingCoins} Coins.",
                        icon = Icons.Default.RestartAlt,
                        accent = SolarGold,
                        onClick = { pendingMode = NewRoundMode.FULL_RESET_COINS },
                        testTagName = "new_round_full_reset_option"
                    )
                }
            } else {
                val (modeTitle, modeWarning, accent) = when (selected) {
                    NewRoundMode.SHUFFLE_POOL -> Triple(
                        "Neu mischen & weiter",
                        "Alle aktuellen Bingo-Fortschritte in Runde ${room.roundNumber.coerceAtLeast(1)} werden für die gesamte Gruppe zurückgesetzt und neu gemischt. Eure Coins bleiben erhalten.",
                        NeonMint
                    )
                    NewRoundMode.FRESH_EMPTY -> Triple(
                        "Leere Bretter (Neu füllen)",
                        "Alle Bingo-Felder aller Spieler werden komplett geleert, damit ihr neue Begriffe eintragen könnt. Eure Coins bleiben erhalten.",
                        ElectricViolet
                    )
                    NewRoundMode.FULL_RESET_COINS -> Triple(
                        "Komplett-Reset (+ Coins)",
                        "Achtung: Alle Bingo-Bretter werden zurückgesetzt UND die Coins aller Spieler werden wieder auf ${room.startingCoins} Coins zurückgestellt!",
                        CoralRed
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Du startest gleich Runde $nextRound für alle Spieler in \"${room.name}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = modeTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = accent
                            )
                            Text(
                                text = modeWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Text(
                        text = "Das lässt sich für diese Runde nicht rückgängig machen.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralRed
                    )
                }
            }
        },
        confirmButton = {
            val selected = pendingMode
            if (selected != null) {
                Button(
                    onClick = {
                        onStartNewRound(selected)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected == NewRoundMode.FULL_RESET_COINS) CoralRed else ElectricViolet,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_new_round_button")
                ) {
                    Text("Ja, wirklich starten", fontWeight = FontWeight.ExtraBold)
                }
            }
        },
        dismissButton = {
            if (pendingMode != null) {
                TextButton(onClick = { pendingMode = null }) {
                    Text("Zurück")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Abbrechen")
                }
            }
        }
    )
}

@Composable
private fun NewRoundOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTagName: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}
