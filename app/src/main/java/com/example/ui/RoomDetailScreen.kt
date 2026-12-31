package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.theme.*

/**
 * Layer 2: Focused 3-Tab Party Room (Bingo | Wetten | Crew) + Floating Live Party Reactions.
 * - Default landing tab: Bingo (immediately at the interactive board!)
 * - Tapping the Group Name in the Top Bar opens the clean Room Management Bottom Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomDetailScreen(
    room: Room,
    currentUserId: String,
    members: List<Member>,
    bingoCards: List<BingoCard>,
    bets: List<Bet>,
    userWagers: Map<String, Wager>,
    allWagersByBet: Map<String, List<Wager>>,
    savedIdeas: UserSavedIdeas,
    isAiLoading: Boolean,
    initialTab: Int = 0,
    onBack: () -> Unit,
    onRenameGroup: (String) -> Unit,
    onRefillMyCoins: () -> Unit,
    onRefillAllCoins: () -> Unit,
    onLeaveGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onSendReaction: (String) -> Unit,
    onCellClicked: (cardId: String, cellIndex: Int, newChecked: Boolean) -> Unit,
    onEditSingleCell: (cardId: String, cellIndex: Int, newText: String) -> Unit,
    onResizeBingoGrid: (newGridSize: Int) -> Unit,
    onSaveFullCustomCard: (gridSize: Int, prompts: List<String>, alsoAddToPool: Boolean) -> Unit,
    onAddPoolItem: (String) -> Unit,
    onRemovePoolItem: (String) -> Unit,
    onShuffleFromPool: () -> Unit,
    onGenerateAiBingo: (count: Int) -> Unit,
    onGenerateAiBets: () -> Unit,
    onCreateCustomBet: (question: String, category: String, options: List<String>, closesAt: Long) -> Unit,
    onDeleteBet: (betId: String) -> Unit,
    onPlaceWager: (betId: String, optionId: String, optionLabel: String, amount: Int) -> Unit,
    onResolveBet: (betId: String, winningOptionId: String, winningOptionLabel: String) -> Unit,
    onCancelAndRefundBet: (betId: String) -> Unit,
    onBroadcastRevealBoards: () -> Unit,
    onStartNewRound: (NewRoundMode) -> Unit,
    onLockBingoBoard: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by rememberSaveable(room.id) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    LaunchedEffect(room.id, initialTab) {
        selectedTab = initialTab.coerceIn(0, 2)
    }

    var showRoomMenuSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember(room.name) { mutableStateOf(room.name) }
    var showLeaveOrDeleteDialog by remember { mutableStateOf(false) }
    var showRevealDialog by remember { mutableStateOf(false) }
    var showRevealConfirmDialog by remember { mutableStateOf(false) }
    var showNewRoundDialog by remember { mutableStateOf(false) }
    var verifyBingoCard by remember { mutableStateOf<BingoCard?>(null) }

    val currentMember = members.find { it.uid == currentUserId || it.id == currentUserId }
    val userCoins = currentMember?.coins ?: room.startingCoins
    val userBingoCard = bingoCards.find { it.userId == currentUserId || it.id == currentUserId }
    val isHost = room.createdBy == currentUserId

    // Auto-open Reveal Gallery when someone triggers Reveal live
    var prevRevealed by remember(room.id) { mutableStateOf(room.boardsRevealed) }
    LaunchedEffect(room.boardsRevealed) {
        if (room.boardsRevealed && !prevRevealed) {
            showRevealDialog = true
        }
        prevRevealed = room.boardsRevealed
    }

    // Auto-show Bingo Verification Popup when a friend completes a new Bingo line
    val prevLineCounts = remember(room.id) { mutableStateMapOf<String, Int>() }
    var initializedLineCounts by remember(room.id) { mutableStateOf(false) }
    LaunchedEffect(bingoCards) {
        if (!initializedLineCounts) {
            if (bingoCards.isNotEmpty()) {
                bingoCards.forEach { card ->
                    val cid = card.userId.ifBlank { card.id }
                    prevLineCounts[cid] = card.bingoLineCount
                }
                initializedLineCounts = true
            }
        } else {
            for (card in bingoCards) {
                val cid = card.userId.ifBlank { card.id }
                val oldLines = prevLineCounts[cid] ?: 0
                if (card.bingoLineCount > oldLines && cid != currentUserId) {
                    verifyBingoCard = card
                }
                prevLineCounts[cid] = card.bingoLineCount
            }
        }
    }

    fun copyCode() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("PartyBingo Code", room.code))
        Toast.makeText(context, "Code #${room.code} kopiert!", Toast.LENGTH_SHORT).show()
    }

    fun shareInviteLink() {
        val link = buildGroupInviteLink(room.code)
        val shareText = "Komm in meine PartyBingo-Gruppe \"${room.name}\"!\nLink: $link\nOder Code: #${room.code}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Einladungs-Link teilen"))
    }

    BackHandler {
        if (selectedTab != 0) {
            selectedTab = 0
        } else {
            onBack()
        }
    }

    val navItems = remember {
        listOf(
            FloatingNavItem("Bingo", Icons.Default.GridOn, NeonMint, "room_tab_bingo"),
            FloatingNavItem("Wetten", Icons.Default.TrendingUp, ElectricViolet, "room_tab_bets"),
            FloatingNavItem("Crew", Icons.Default.Groups, SolarGold, "room_tab_crew")
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            topBar = {
                Surface(
                    color = ObsidianBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("room_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Zurück zu Home",
                                    tint = TextPrimary
                                )
                            }

                            // Tappable Group Name opens clean Room Action Sheet
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showRoomMenuSheet = true }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("room_title_menu_trigger"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = room.name.ifBlank { "Party-Gruppe" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Raum-Menü",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Compact #CODE Copy Pill
                            Surface(
                                onClick = { copyCode() },
                                shape = CircleShape,
                                color = ObsidianSurface,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .testTag("room_copy_code_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "#${room.code}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricViolet
                                    )
                                }
                            }

                            // Live Solar Gold Coin Pill
                            Surface(
                                onClick = { showRoomMenuSheet = true },
                                shape = CircleShape,
                                color = SolarGoldContainer,
                                border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .heightIn(min = 38.dp)
                                    .testTag("room_coins_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MonetizationOn,
                                        contentDescription = null,
                                        tint = SolarGold,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "$userCoins",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SolarGold
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> BingoTab(
                        room = room,
                        userBingoCard = userBingoCard,
                        savedBingoIdeas = savedIdeas.savedBingoItems,
                        isAiLoading = isAiLoading,
                        onCellClicked = onCellClicked,
                        onEditSingleCell = onEditSingleCell,
                        onResizeGrid = onResizeBingoGrid,
                        onSaveFullCustomCard = onSaveFullCustomCard,
                        onAddPoolItem = onAddPoolItem,
                        onRemovePoolItem = onRemovePoolItem,
                        onShuffleFromPool = onShuffleFromPool,
                        onGenerateAiBingo = onGenerateAiBingo,
                        onRevealAllBoards = {
                            if (room.boardsRevealed) {
                                showRevealDialog = true
                            } else {
                                showRevealConfirmDialog = true
                            }
                        },
                        onRequestNewRound = { showNewRoundDialog = true },
                        onLockBingoBoard = onLockBingoBoard
                    )

                    1 -> MarketsTab(
                        currentUserId = currentUserId,
                        roomCreatorId = room.createdBy,
                        userCoins = userCoins,
                        bets = bets,
                        savedBetQuestions = savedIdeas.savedBetQuestions,
                        userWagers = userWagers,
                        allWagersByBet = allWagersByBet,
                        isAiLoading = isAiLoading,
                        onRefillMyCoins = onRefillMyCoins,
                        onCreateCustomBet = onCreateCustomBet,
                        onDeleteBet = onDeleteBet,
                        onPlaceWager = onPlaceWager,
                        onResolveBet = onResolveBet,
                        onCancelAndRefundBet = onCancelAndRefundBet,
                        onGenerateAiBets = onGenerateAiBets
                    )

                    2 -> LeaderboardTab(
                        room = room,
                        members = members,
                        bingoCards = bingoCards,
                        bets = bets,
                        allWagersByBet = allWagersByBet,
                        currentUserId = currentUserId,
                        boardsRevealed = room.boardsRevealed,
                        onRevealAllBoards = {
                            if (room.boardsRevealed) {
                                showRevealDialog = true
                            } else {
                                showRevealConfirmDialog = true
                            }
                        }
                    )
                }
            }
        }

        // Full-Screen Floating Live Party Reactions Overlay (non-blocking!)
        LiveReactionOverlay(
            latestReaction = room.latestReaction,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 56.dp)
        )

        // Floating 3-Tab OLED Navigation Dock + Live Reaction Trigger
        FloatingRoomBottomDock(
            items = navItems,
            selectedIndex = selectedTab,
            onItemSelected = { selectedTab = it },
            onSendReaction = onSendReaction,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Room Management Bottom Sheet (keeps main screens 100% uncluttered!)
    if (showRoomMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showRoomMenuSheet = false },
            containerColor = ObsidianSurface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = room.name.ifBlank { "Party-Gruppe" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = "Code #${room.code} • Runde ${room.roundNumber.coerceAtLeast(1)} • ${members.size.coerceAtLeast(1)} Spieler",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = MonoFontFamily,
                    color = TextSecondary
                )

                Spacer(Modifier.height(4.dp))

                RoomSheetActionRow(
                    icon = Icons.Default.Share,
                    label = "Einladungs-Link teilen",
                    accent = ElectricViolet,
                    onClick = {
                        showRoomMenuSheet = false
                        shareInviteLink()
                    }
                )
                RoomSheetActionRow(
                    icon = Icons.Default.ContentCopy,
                    label = "Code #${room.code} kopieren",
                    accent = TextPrimary,
                    onClick = {
                        showRoomMenuSheet = false
                        copyCode()
                    }
                )
                RoomSheetActionRow(
                    icon = Icons.Default.Visibility,
                    label = if (room.boardsRevealed) "Board-Galerie öffnen" else "Alle Boards aufdecken",
                    accent = SolarGold,
                    onClick = {
                        showRoomMenuSheet = false
                        if (room.boardsRevealed) showRevealDialog = true else showRevealConfirmDialog = true
                    }
                )
                RoomSheetActionRow(
                    icon = Icons.Default.Replay,
                    label = "Neue Runde starten",
                    accent = NeonMint,
                    onClick = {
                        showRoomMenuSheet = false
                        showNewRoundDialog = true
                    }
                )
                RoomSheetActionRow(
                    icon = Icons.Default.MonetizationOn,
                    label = "+500 Bonus-Coins für mich",
                    accent = SolarGold,
                    onClick = {
                        showRoomMenuSheet = false
                        onRefillMyCoins()
                    }
                )
                if (isHost) {
                    RoomSheetActionRow(
                        icon = Icons.Default.Groups,
                        label = "+500 Bonus-Coins für alle",
                        accent = SolarGold,
                        onClick = {
                            showRoomMenuSheet = false
                            onRefillAllCoins()
                        }
                    )
                }
                RoomSheetActionRow(
                    icon = Icons.Default.Edit,
                    label = "Gruppe umbenennen",
                    accent = TextSecondary,
                    onClick = {
                        showRoomMenuSheet = false
                        renameInput = room.name
                        showRenameDialog = true
                    }
                )

                HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 4.dp))

                RoomSheetActionRow(
                    icon = if (isHost) Icons.Default.DeleteOutline else Icons.AutoMirrored.Filled.ExitToApp,
                    label = if (isHost) "Gruppe löschen" else "Gruppe verlassen",
                    accent = CoralRed,
                    onClick = {
                        showRoomMenuSheet = false
                        showLeaveOrDeleteDialog = true
                    }
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Gruppe umbenennen", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Neuer Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameGroup(renameInput.trim())
                        showRenameDialog = false
                    },
                    enabled = renameInput.isNotBlank(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Speichern")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    if (showLeaveOrDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveOrDeleteDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text(if (isHost) "Gruppe löschen?" else "Gruppe verlassen?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (isHost) {
                        "\"${room.name}\" wird dauerhaft für alle Mitglieder entfernt."
                    } else {
                        "Du verlässt \"${room.name}\"."
                    },
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveOrDeleteDialog = false
                        if (isHost) onDeleteGroup() else onLeaveGroup()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isHost) "Löschen" else "Verlassen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveOrDeleteDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    if (showRevealConfirmDialog) {
        RevealConfirmDialog(
            room = room,
            playerCount = members.size.coerceAtLeast(bingoCards.size).coerceAtLeast(1),
            onDismiss = { showRevealConfirmDialog = false },
            onConfirmReveal = {
                onBroadcastRevealBoards()
                showRevealDialog = true
            }
        )
    }

    if (showRevealDialog) {
        GroupRevealDialog(
            room = room,
            bingoCards = bingoCards,
            currentUserId = currentUserId,
            onDismiss = { showRevealDialog = false },
            onRequestNewRound = { showNewRoundDialog = true }
        )
    }

    if (showNewRoundDialog) {
        NewRoundDialog(
            room = room,
            onDismiss = { showNewRoundDialog = false },
            onStartNewRound = onStartNewRound
        )
    }

    val verifyTarget = verifyBingoCard
    if (verifyTarget != null) {
        WinnerBingoVerifyDialog(
            room = room,
            card = verifyTarget,
            currentUserId = currentUserId,
            onDismiss = { verifyBingoCard = null },
            onRequestFullReveal = { showRevealConfirmDialog = true }
        )
    }
}

@Composable
private fun RoomSheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (accent == CoralRed) CoralRed else TextPrimary
            )
        }
    }
}
