package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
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
    val resolvedBets = remember(bets) { bets.filter { it.status == "resolved" } }
    val totalOpenPot = remember(openBets) { openBets.sumOf { it.totalPool() } }
    val winners = remember(bingoCards) {
        bingoCards.filter { it.hasBingo && it.bingoLineCount > 0 }.sortedByDescending { it.bingoLineCount }
    }
    val sortedMembers = remember(members) {
        members.sortedWith(compareByDescending<Member> { it.bingos }.thenByDescending { it.coins })
    }
    val playerCount = members.size.coerceAtLeast(bingoCards.size).coerceAtLeast(room.memberUids.size)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Group Hero Summary Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(listOf(HeroStart, HeroMid, HeroEnd))
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GRUPPEN-ÜBERSICHT",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.8f),
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = room.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.3f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = "Runde ${room.roundNumber.coerceAtLeast(1)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Quick Stats Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GroupStatBadge(
                            label = "Spieler",
                            value = "$playerCount",
                            accent = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        GroupStatBadge(
                            label = "Offene Wetten",
                            value = "${openBets.size}",
                            accent = SolarGold,
                            modifier = Modifier.weight(1f)
                        )
                        GroupStatBadge(
                            label = "Deine Coins",
                            value = "$userCoins",
                            accent = NeonMint,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Invite & Copy Code Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Gruppen-Code", room.code))
                                Toast.makeText(context, "Code ${room.code} kopiert!", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.3f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("overview_copy_code")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("#${room.code}", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }

                        Surface(
                            onClick = {
                                val shareText = "Komm in unsere Gruppe \"${room.name}\" bei PartyBingo & Bet! Code: #${room.code}"
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Freunde einladen"))
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.3f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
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
                                Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Einladen", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // 2. Bingo Game Overview Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.35f)),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                        Column {
                            Text("Bingo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                            Text(
                                text = "${gridSize}×${gridSize} Board • $checkedCount/$totalCells abgehakt • ${room.customPool.size} Pool-Ideen",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (winners.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Bingo-Gewinner in Runde ${room.roundNumber.coerceAtLeast(1)}:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SolarGold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(winners, key = { it.userId }) { w ->
                                Surface(
                                    onClick = { onInspectWinner(w.userId) },
                                    shape = CircleShape,
                                    color = NeonMintContainer,
                                    border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.6f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SolarGold, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "${if (w.userId == currentUserId) "Du" else w.userName.ifBlank { "Freund" }} (${w.bingoLineCount}×)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                    }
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonMint,
                            contentColor = OnNeonMint
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("overview_open_bingo")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Bingo öffnen", fontWeight = FontWeight.ExtraBold)
                    }
                    Surface(
                        onClick = onRevealAllBoards,
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(0.85f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Reveal", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = SolarGold)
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
                            Text("Neu", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ElectricViolet)
                        }
                    }
                }
            }
        }

        // 3. Freunde-Wetten Overview Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.35f)),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                        Column {
                            Text("Freunde-Wetten", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                            Text(
                                text = "${openBets.size} offen • ${resolvedBets.size} beendet • Pot $totalOpenPot Coins",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                if (openBets.isEmpty()) {
                    Text(
                        text = "Noch keine offene Wette in dieser Gruppe. Starte die erste Frage für eure Runde!",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenBetsTab,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricViolet,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("overview_open_bets")
                    ) {
                        Text("Alle Wetten (${bets.size})", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenNewBet,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("overview_new_bet")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Neue Wette", color = ElectricViolet, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. Spieler & Rangliste Overview Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.3f)),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SolarGoldContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SolarGold, modifier = Modifier.size(21.dp))
                            }
                        }
                        Column {
                            Text("Spieler & Rangliste", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                            Text(
                                text = "$playerCount Mitglieder in dieser Gruppe",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    TextButton(onClick = onOpenLeaderboardTab) {
                        Text("Alle", color = SolarGold, fontWeight = FontWeight.Bold)
                    }
                }

                sortedMembers.take(5).forEachIndexed { idx, member ->
                    val card = bingoCards.find { it.userId == member.uid || it.userId == member.id }
                    val isMe = member.uid == currentUserId || member.id == currentUserId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, if (isMe) ElectricViolet.copy(alpha = 0.5f) else ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (idx == 0) SolarGold else TextSecondary
                                )
                                Text(
                                    text = member.name.ifBlank { "Spieler" } + if (isMe) " (Du)" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (card?.locked == true) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Board abgegeben",
                                        tint = NeonMint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (member.bingos > 0) {
                                    Text(
                                        text = "${member.bingos}× Bingo",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = NeonMint
                                    )
                                }
                                Text(
                                    text = "${member.coins} 🪙",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = SolarGold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupStatBadge(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
