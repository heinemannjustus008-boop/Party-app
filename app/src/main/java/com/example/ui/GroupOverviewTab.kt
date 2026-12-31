package com.example.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Bet
import com.example.data.BingoCard
import com.example.data.Member
import com.example.data.Room
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupOverviewTab(
    room: Room,
    currentUserId: String,
    members: List<Member>,
    bingoCards: List<BingoCard>,
    bets: List<Bet>,
    userCoins: Int,
    onOpenBingoTab: () -> Unit,
    onOpenBetsTab: () -> Unit,
    onOpenLeaderboardTab: () -> Unit,
    onOpenNewBet: () -> Unit,
    onRevealAllBoards: () -> Unit,
    onRequestNewRound: () -> Unit,
    onInspectWinner: (userId: String) -> Unit
) {
    val context = LocalContext.current
    val userCard = bingoCards.find { it.userId == currentUserId }
    val gridSize = (userCard?.gridSize ?: room.gridSize).coerceIn(2, 5)
    val totalCells = gridSize * gridSize
    val filledCount = userCard?.cells?.count { it.text.isNotBlank() } ?: 0
    val checkedCount = userCard?.cells?.count { it.checked } ?: 0
    val isLocked = userCard?.locked == true

    val openBets = remember(bets) { bets.filter { it.status == "open" } }
    val totalOpenPot = remember(openBets) { openBets.sumOf { it.totalPool() } }
    val winners = remember(bingoCards) {
        bingoCards.filter { it.hasBingo && it.bingoLineCount > 0 }.sortedByDescending { it.bingoLineCount }
    }
    val sortedMembers = remember(members) {
        members.sortedWith(compareByDescending<Member> { it.bingos }.thenByDescending { it.coins })
    }
    val lockedCount = remember(bingoCards) { bingoCards.count { it.locked } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clear section heading so the user immediately knows what to tap
        Text(
            text = "SPIELE IN DIESER GRUPPE",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = TextSecondary,
            modifier = Modifier.padding(start = 4.dp)
        )

        // 1. Primary Game Card: BINGO (1 unmistakable full-width CTA!)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ObsidianCard,
            border = BorderStroke(1.2.dp, NeonMint.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable { onOpenBingoTab() }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = NeonMintContainer,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.GridOn, contentDescription = null, tint = NeonMint, modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Party-Bingo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (isLocked)
                                "${gridSize}×${gridSize} • $checkedCount/$totalCells abgehakt"
                            else
                                "${gridSize}×${gridSize} • $filledCount/$totalCells Felder ausgefüllt",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isLocked) NeonMintContainer else ElectricVioletContainer
                    ) {
                        Text(
                            text = if (isLocked) "Abgegeben" else "Offen",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (isLocked) NeonMint else ElectricViolet,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Live Progress Bar (Checked if locked, Filled if open)
                val progressFraction = if (totalCells > 0) {
                    (if (isLocked) checkedCount else filledCount).toFloat() / totalCells.toFloat()
                } else 0f
                LinearProgressIndicator(
                    progress = { progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = if (isLocked) NeonMint else ElectricViolet,
                    trackColor = ObsidianBg
                )

                if (winners.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(winners, key = { it.userId }) { w ->
                            Surface(
                                onClick = { onInspectWinner(w.userId) },
                                shape = CircleShape,
                                color = NeonMintContainer,
                                border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SolarGold, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "${if (w.userId == currentUserId) "Du" else w.userName.ifBlank { "Freund" }} (${w.bingoLineCount}×)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onOpenBingoTab,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonMint,
                        contentColor = OnNeonMint
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("overview_open_bingo")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isLocked) "Bingo weiterspielen" else "Bingo öffnen",
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 2. Primary Game Card: FREUNDE-WETTEN (1 unmistakable full-width CTA!)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ObsidianCard,
            border = BorderStroke(1.2.dp, ElectricViolet.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable { onOpenBetsTab() }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ElectricVioletContainer,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.TrendingUp, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Freunde-Wetten",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (openBets.isEmpty())
                                "Stelle eine Frage & tippt mit Spiel-Coins"
                            else
                                "${openBets.size} offene ${if (openBets.size == 1) "Wette" else "Wetten"} • Pot $totalOpenPot Coins",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (openBets.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        openBets.take(2).forEach { bet ->
                            Surface(
                                onClick = onOpenBetsTab,
                                shape = RoundedCornerShape(14.dp),
                                color = ObsidianBg,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bet.question,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Pot: ${bet.totalPool()} Coins • ${bet.resolvedOptions().joinToString(" / ") { it.label }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = if (openBets.isEmpty()) onOpenNewBet else onOpenBetsTab,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricViolet,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("overview_new_bet")
                ) {
                    Icon(
                        imageVector = if (openBets.isEmpty()) Icons.Default.Add else Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (openBets.isEmpty()) "Erste Wette starten" else "Zu den Wetten",
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 3. Compact Members Status
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mitglieder (${sortedMembers.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "$lockedCount/${sortedMembers.size.coerceAtLeast(1)} Bingo-Boards abgegeben",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    TextButton(onClick = onOpenLeaderboardTab) {
                        Text("Rangliste", color = SolarGold, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                // Live Group Readiness Progress Bar
                val readyFraction = lockedCount.toFloat() / sortedMembers.size.coerceAtLeast(1).toFloat()
                LinearProgressIndicator(
                    progress = { readyFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = NeonMint,
                    trackColor = ObsidianBg
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sortedMembers.forEach { member ->
                        val uid = member.uid.ifBlank { member.id }
                        val card = bingoCards.find { (it.userId.ifBlank { it.id }) == uid }
                        val isMe = uid == currentUserId
                        val locked = card?.locked == true
                        val canPeek = card != null && (room.boardsRevealed || card.hasBingo)
                        Surface(
                            onClick = {
                                if (canPeek) onInspectWinner(uid)
                                else onOpenLeaderboardTab()
                            },
                            shape = CircleShape,
                            color = if (isMe) ElectricVioletContainer else ObsidianBg,
                            border = BorderStroke(
                                1.dp,
                                when {
                                    room.boardsRevealed -> SolarGold.copy(alpha = 0.55f)
                                    locked -> NeonMint.copy(alpha = 0.5f)
                                    else -> ObsidianBorder
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = member.name.ifBlank { "Spieler" } + if (isMe) " (Du)" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    maxLines = 1
                                )
                                if (locked) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Abgegeben",
                                        tint = NeonMint,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                if (canPeek) {
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = "Board ansehen",
                                        tint = if (room.boardsRevealed) SolarGold else NeonMint,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Quiet Secondary Round Actions (clearly separated so primary game buttons stand out)
        Text(
            text = "RUNDEN-OPTIONEN",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = TextMuted,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onRevealAllBoards,
                shape = RoundedCornerShape(14.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = SolarGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Reveal", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, softWrap = false)
                }
            }
            Surface(
                onClick = onRequestNewRound,
                shape = RoundedCornerShape(14.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Neu", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, softWrap = false)
                }
            }
            Surface(
                onClick = {
                    val inviteUrl = "https://heinemannjustus008-boop.github.io/Party-app/play/?join=${room.code}"
                    val shareText = "Komm in unsere Gruppe \"${room.name}\" bei PartyBingo & Bet!\nDirekt beitreten: $inviteUrl\n(Code: #${room.code})"
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        putExtra(Intent.EXTRA_TEXT, shareText)
                        type = "text/plain"
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Freunde einladen"))
                },
                shape = RoundedCornerShape(14.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("overview_share_invite")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = NeonMint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Einladen", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
