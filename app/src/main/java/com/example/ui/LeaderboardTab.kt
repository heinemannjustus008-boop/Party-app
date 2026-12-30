package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BingoCard
import com.example.data.Member
import com.example.ui.theme.*

@Composable
fun LeaderboardTab(
    members: List<Member>,
    bingoCards: List<BingoCard>,
    currentUserId: String
) {
    var inspectedCard by remember { mutableStateOf<BingoCard?>(null) }

    val mergedPlayers = remember(members, bingoCards) {
        val byUid = members.associateBy { it.uid.ifBlank { it.id } }.toMutableMap()
        bingoCards.forEach { card ->
            if (!byUid.containsKey(card.userId)) {
                byUid[card.userId] = Member(
                    id = card.userId,
                    uid = card.userId,
                    name = card.userName,
                    coins = 1000,
                    wins = 0,
                    bingos = card.bingoLineCount
                )
            }
        }
        byUid.values.sortedWith(
            compareByDescending<Member> { it.coins }
                .thenByDescending { it.bingos }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 116.dp)
    ) {
        // Leader Spotlight Card
        if (mergedPlayers.isNotEmpty()) {
            val leader = mergedPlayers.first()
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(listOf(SolarGold, ElectricViolet.copy(alpha = 0.6f)))
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(SolarGold.copy(alpha = 0.16f), Color.Transparent)
                                )
                            )
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = SolarGold,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEvents,
                                        contentDescription = null,
                                        tint = OnSolarGold,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "AKTUELLER #1",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = SolarGold,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = leader.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${leader.coins}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = SolarGold
                            )
                            Text(
                                text = "COINS",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Tippe auf einen Spieler, um sein Bingo-Board anzusehen",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        itemsIndexed(mergedPlayers) { index, player ->
            val uid = player.uid.ifBlank { player.id }
            val card = bingoCards.find { it.userId == uid }
            val checkedCount = card?.cells?.count { it.checked } ?: 0
            val totalCells = card?.cells?.size ?: 9
            val isMe = uid == currentUserId

            val rankColor = when (index) {
                0 -> SolarGold
                1 -> Color(0xFFD1D5DB)
                2 -> Color(0xFFFF9F0A)
                else -> TextSecondary
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = card != null) { inspectedCard = card },
                shape = RoundedCornerShape(18.dp),
                color = if (isMe) ElectricVioletContainer.copy(alpha = 0.65f) else ObsidianCard,
                border = BorderStroke(
                    1.dp,
                    if (isMe) ElectricViolet.copy(alpha = 0.7f) else ObsidianBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, rankColor.copy(alpha = 0.5f)),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "#${index + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = rankColor
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isMe) "${player.name} (Du)" else player.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Bingo $checkedCount/$totalCells",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = MonoFontFamily,
                                    color = TextSecondary
                                )
                                if (card?.hasBingo == true) {
                                    Text(
                                        text = "${card.bingoLineCount.coerceAtLeast(1)}× BINGO",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = NeonMint
                                    )
                                }
                                if (player.wins > 0) {
                                    Text(
                                        text = "${player.wins}W",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = MonoFontFamily,
                                        color = ElectricViolet
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SolarGoldContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.MonetizationOn,
                                    contentDescription = null,
                                    tint = SolarGold,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "${player.coins}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = SolarGold
                                )
                            }
                        }
                        if (card != null) {
                            Icon(
                                Icons.Default.Visibility,
                                contentDescription = "Board ansehen",
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Friend Bingo Card Preview Dialog
    if (inspectedCard != null) {
        val card = inspectedCard!!
        val n = card.gridSize.coerceIn(2, 5)
        AlertDialog(
            onDismissRequest = { inspectedCard = null },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Board von ${card.userName}", fontWeight = FontWeight.Bold)
                    if (card.hasBingo) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SolarGold)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (r in 0 until n) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (c in 0 until n) {
                                val cell = card.cells.getOrNull(r * n + c)
                                val checked = cell?.checked == true
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (checked) NeonMintContainer else ObsidianSurface,
                                    border = BorderStroke(1.dp, if (checked) NeonMint else ObsidianBorder)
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
            },
            confirmButton = {
                TextButton(onClick = { inspectedCard = null }) {
                    Text("Schließen")
                }
            }
        )
    }
}
