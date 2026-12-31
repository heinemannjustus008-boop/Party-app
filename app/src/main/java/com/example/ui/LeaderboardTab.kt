package com.example.ui

import android.content.Intent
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BingoCard
import com.example.data.Member
import com.example.data.Room
import com.example.ui.theme.*

/**
 * Unified "Crew" Tab:
 * Combines Invite Link Share, Live Readiness Progress, #1 Gold Leader Spotlight,
 * Ranked Crew Members, and Gold/Mint Board Inspection in ONE clear view.
 */
@Composable
fun LeaderboardTab(
    room: Room,
    members: List<Member>,
    bingoCards: List<BingoCard>,
    currentUserId: String,
    boardsRevealed: Boolean = false,
    onRevealAllBoards: () -> Unit = {}
) {
    val context = LocalContext.current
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
                    coins = room.startingCoins,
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

    val totalPlayers = mergedPlayers.size.coerceAtLeast(1)
    val readyPlayers = bingoCards.count { card ->
        card.locked || (card.cells.isNotEmpty() && card.cells.all { it.text.isNotBlank() })
    }
    val readyRatio = (readyPlayers.toFloat() / totalPlayers.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 124.dp)
    ) {
        // 1-Tap Invite Friends Card
        item {
            Surface(
                onClick = {
                    val link = buildGroupInviteLink(room.code)
                    val shareText = "Komm in meine PartyBingo-Gruppe \"${room.name}\"!\nLink: $link\nOder Code: #${room.code}"
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(intent, "Freunde einladen"))
                },
                shape = RoundedCornerShape(18.dp),
                color = ElectricVioletContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("crew_invite_link_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ElectricViolet,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PersonAdd,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Freunde einladen",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Einladungs-Link teilen • #${room.code}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = ElectricViolet
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Teilen",
                        tint = ElectricViolet,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Live Readiness Progress + Reveal Action
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, if (boardsRevealed) SolarGold.copy(alpha = 0.6f) else ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (boardsRevealed) "Alle Boards aufgedeckt" else "Live-Status • Runde ${room.roundNumber.coerceAtLeast(1)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (boardsRevealed) SolarGold else TextPrimary
                        )
                        Text(
                            text = "$readyPlayers/$totalPlayers bereit",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (readyPlayers >= totalPlayers) NeonMint else TextSecondary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { readyRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = if (boardsRevealed) SolarGold else NeonMint,
                        trackColor = ObsidianCardElevated
                    )
                    OutlinedButton(
                        onClick = onRevealAllBoards,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("crew_reveal_all_button")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, tint = SolarGold, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (boardsRevealed) "Board-Galerie öffnen" else "Alle Boards aufdecken",
                            color = SolarGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // Leader #1 Gold Spotlight
        if (mergedPlayers.isNotEmpty()) {
            val leader = mergedPlayers.first()
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(
                        1.2.dp,
                        Brush.linearGradient(listOf(SolarGold, ElectricViolet.copy(alpha = 0.5f)))
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(SolarGold.copy(alpha = 0.14f), Color.Transparent)
                                )
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = SolarGold,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEvents,
                                        contentDescription = null,
                                        tint = OnSolarGold,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "PLATZ #1",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = SolarGold,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = leader.name.ifBlank { "Spieler" },
                                    style = MaterialTheme.typography.titleMedium,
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
                                style = MaterialTheme.typography.headlineSmall,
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

        // Ranked Crew List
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
                color = if (isMe) ElectricVioletContainer.copy(alpha = 0.55f) else ObsidianSurface,
                border = BorderStroke(
                    1.dp,
                    if (isMe) ElectricViolet.copy(alpha = 0.65f) else ObsidianBorder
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
                            color = ObsidianBg,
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
                                    text = "$checkedCount/$totalCells",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = MonoFontFamily,
                                    color = TextSecondary
                                )
                                if (card?.locked == true && card.hasBingo.not()) {
                                    Text(
                                        text = "Bereit",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricViolet
                                    )
                                }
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
                                else -> ObsidianCard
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

    // Friend Bingo Card Preview Dialog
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
                                FilterChip(
                                    selected = otherUid == cid,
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
                                    text = "Board noch geheim",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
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
                                    Text("Alle aufdecken", fontWeight = FontWeight.Bold)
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
