package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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
    currentUserId: String,
    boardsRevealed: Boolean = false,
    onRevealAllBoards: () -> Unit = {}
) {
    var inspectedUserId by remember { mutableStateOf<String?>(null) }

    val mergedPlayers = remember(members, bingoCards) {
        val byUid = members.associateBy { it.uid.ifBlank { it.id } }.toMutableMap()
        bingoCards.forEach { card ->
            val cid = card.userId.ifBlank { card.id }
            if (cid.isNotBlank() && !byUid.containsKey(cid)) {
                byUid[cid] = Member(
                    id = cid,
                    uid = cid,
                    name = card.userName.ifBlank { "Spieler" },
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
        // Gold Banner when all Boards have been Revealed
        if (boardsRevealed) {
            item {
                Surface(
                    onClick = onRevealAllBoards,
                    shape = RoundedCornerShape(18.dp),
                    color = SolarGoldContainer,
                    border = BorderStroke(1.2.dp, SolarGold.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("leaderboard_revealed_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = SolarGold,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = OnSolarGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Alle Boards aufgedeckt!",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = SolarGold
                            )
                            Text(
                                text = "Tippe auf ein Auge oder hier für die volle Galerie.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }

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
                                    text = leader.name.ifBlank { "Spieler" },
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
                text = if (boardsRevealed)
                    "Tippe auf das Auge eines Spielers, um sein Board anzusehen"
                else
                    "Boards der anderen bleiben bis zum Reveal geheim",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        itemsIndexed(mergedPlayers, key = { _, p -> p.uid.ifBlank { p.id } }) { index, player ->
            val uid = player.uid.ifBlank { player.id }
            val card = bingoCards.find { (it.userId.ifBlank { it.id }) == uid }
            val checkedCount = card?.cells?.count { it.checked } ?: 0
            val totalCells = card?.cells?.size?.takeIf { it > 0 } ?: 9
            val isMe = uid == currentUserId
            val canInspect = card != null && (boardsRevealed || isMe || card.hasBingo)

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
                    .clickable(enabled = card != null) { inspectedUserId = uid },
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
                        .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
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
                                text = if (isMe) "${player.name.ifBlank { "Spieler" }} (Du)" else player.name.ifBlank { "Spieler" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SolarGoldContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.MonetizationOn,
                                    contentDescription = null,
                                    tint = SolarGold,
                                    modifier = Modifier.size(14.dp)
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
                            val eyeBg = when {
                                boardsRevealed -> SolarGoldContainer
                                canInspect -> NeonMintContainer
                                else -> ObsidianSurface
                            }
                            val eyeTint = when {
                                boardsRevealed -> SolarGold
                                canInspect -> NeonMint
                                else -> TextMuted
                            }
                            IconButton(
                                onClick = { inspectedUserId = uid },
                                modifier = Modifier.testTag("leaderboard_eye_$uid")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = eyeBg,
                                    border = BorderStroke(1.dp, eyeTint.copy(alpha = 0.5f)),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (canInspect) Icons.Default.Visibility else Icons.Default.Lock,
                                            contentDescription = "Board ansehen",
                                            tint = eyeTint,
                                            modifier = Modifier.size(18.dp)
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

    // Friend Bingo Card Preview Dialog (respects boardsRevealed + quick player switcher!)
    val inspectedCard = inspectedUserId?.let { uid ->
        bingoCards.find { (it.userId.ifBlank { it.id }) == uid }
    }
    if (inspectedCard != null) {
        val cid = inspectedCard.userId.ifBlank { inspectedCard.id }
        val isMe = cid == currentUserId
        val showAllCells = boardsRevealed || isMe
        val n = inspectedCard.gridSize.coerceIn(2, 5)

        AlertDialog(
            onDismissRequest = { inspectedUserId = null },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isMe) "Dein Board" else "Board von ${inspectedCard.userName.ifBlank { "Spieler" }}",
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (inspectedCard.hasBingo) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SolarGold)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (boardsRevealed && bingoCards.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(bingoCards, key = { it.userId.ifBlank { it.id } }) { other ->
                                val otherUid = other.userId.ifBlank { other.id }
                                val selected = otherUid == cid
                                FilterChip(
                                    selected = selected,
                                    onClick = { inspectedUserId = otherUid },
                                    label = {
                                        Text(
                                            text = if (otherUid == currentUserId) "Du" else other.userName.ifBlank { "Spieler" },
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (!showAllCells) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = SolarGold, modifier = Modifier.size(28.dp))
                                Text(
                                    text = "Dieses Board ist noch geheim!",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Sobald ihr auf „Reveal“ tippt, werden alle Boards der Gruppe aufgedeckt.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = {
                                        inspectedUserId = null
                                        onRevealAllBoards()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SolarGold,
                                        contentColor = OnSolarGold
                                    ),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Alle Boards aufdecken", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (r in 0 until n) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    for (c in 0 until n) {
                                        val cell = inspectedCard.cells.getOrNull(r * n + c)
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
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedUserId = null }) {
                    Text("Schließen")
                }
            }
        )
    }
}
