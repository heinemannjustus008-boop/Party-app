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
        // 1. Bingo Live Card (tap card to open Bingo directly — zero header duplication)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable { onOpenBingoTab() }
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = NeonMintContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.GridOn, contentDescription = null, tint = NeonMint, modifier = Modifier.size(21.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bingo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "${gridSize}×${gridSize} • $checkedCount/$totalCells abgehakt",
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
                            text = if (isLocked) "Abgegeben" else "$filledCount/$totalCells",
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenBingoTab,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonMint,
                            contentColor = OnNeonMint
                        ),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                            .testTag("overview_open_bingo")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Spielen",
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Surface(
                        onClick = onRevealAllBoards,
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Reveal",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = SolarGold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Surface(
                        onClick = onRequestNewRound,
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(0.85f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Neu",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ElectricViolet,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // 2. Freunde-Wetten Live Card (tap card to open Wetten directly)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable { onOpenBetsTab() }
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ElectricVioletContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.TrendingUp, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(21.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Freunde-Wetten",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (openBets.isEmpty()) "Noch keine offene Wette" else "${openBets.size} offen • Pot $totalOpenPot Coins",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        onClick = onOpenNewBet,
                        shape = RoundedCornerShape(12.dp),
                        color = ElectricViolet,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("overview_new_bet")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Wette",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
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
            }
        }

        // 3. Compact Player Status (distinct from full Leaderboard tab — shows who's ready/locked + quick invite)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mitglieder",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "$lockedCount/${sortedMembers.size.coerceAtLeast(1)} Boards abgegeben",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    TextButton(onClick = onOpenLeaderboardTab) {
                        Text("Rangliste", color = SolarGold, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sortedMembers.forEach { member ->
                        val card = bingoCards.find { it.userId == member.uid || it.userId == member.id }
                        val isMe = member.uid == currentUserId || member.id == currentUserId
                        val locked = card?.locked == true
                        Surface(
                            shape = CircleShape,
                            color = if (isMe) ElectricVioletContainer else ObsidianBg,
                            border = BorderStroke(1.dp, if (locked) NeonMint.copy(alpha = 0.5f) else ObsidianBorder)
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
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        val shareText = "Komm in unsere Gruppe \"${room.name}\" bei PartyBingo & Bet! Code: #${room.code}"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_TEXT, shareText)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Freunde einladen"))
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianBorderBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("overview_share_invite")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Freunde einladen (#${room.code})", fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
