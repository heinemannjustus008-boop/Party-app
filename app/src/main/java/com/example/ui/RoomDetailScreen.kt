package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.*
import com.example.ui.theme.*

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
    savedIdeas: UserSavedIdeas = UserSavedIdeas(),
    isAiLoading: Boolean,
    initialTab: Int = 0,
    onBack: () -> Unit,
    onRenameGroup: (newName: String) -> Unit,
    onRefillMyCoins: () -> Unit,
    onRefillAllCoins: () -> Unit,
    onLeaveGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onOpenQuickBetsForThisGroup: () -> Unit,
    onCellClicked: (cardId: String, cellIndex: Int, newChecked: Boolean) -> Unit,
    onEditSingleCell: (cardId: String, cellIndex: Int, newText: String) -> Unit,
    onResizeBingoGrid: (newGridSize: Int) -> Unit,
    onSaveFullCustomCard: (gridSize: Int, prompts: List<String>, alsoAddToPool: Boolean) -> Unit,
    onAddPoolItem: (String) -> Unit,
    onRemovePoolItem: (String) -> Unit,
    onShuffleFromPool: () -> Unit,
    onGenerateAiBingo: (count: Int) -> Unit,
    onGenerateAiBets: () -> Unit,
    onCreateCustomBet: (question: String, category: String, options: List<String>) -> Unit,
    onDeleteBet: (betId: String) -> Unit,
    onPlaceWager: (betId: String, optionId: String, optionLabel: String, amount: Int) -> Unit,
    onResolveBet: (betId: String, winningOptionId: String, winningOptionLabel: String) -> Unit,
    onCancelAndRefundBet: (betId: String) -> Unit,
    onBroadcastRevealBoards: () -> Unit,
    onStartNewRound: (NewRoundMode) -> Unit,
    onLockBingoBoard: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var selectedTab by rememberSaveable(room.id, initialTab) { mutableIntStateOf(initialTab) }
    var showNewBetDialog by remember { mutableStateOf(false) }
    var showGroupSettingsDialog by remember { mutableStateOf(false) }
    var showDeleteRoomConfirm by remember { mutableStateOf(false) }
    var showGroupRevealDialog by remember { mutableStateOf(false) }
    var showRevealConfirmDialog by remember { mutableStateOf(false) }
    var showNewRoundDialog by remember { mutableStateOf(false) }
    var groupNameDraft by remember(room.name) { mutableStateOf(room.name) }
    var inspectedWinnerUserId by remember { mutableStateOf<String?>(null) }

    val userBingoCard = bingoCards.find { it.userId == currentUserId }
    val currentMember = members.find { it.uid == currentUserId || it.id == currentUserId }
    val userCoins = currentMember?.coins ?: room.startingCoins
    val isCreator = room.createdBy == currentUserId || room.createdBy.isBlank()

    // Live Group Bingo Winners & Real-Time Alert Toast when a friend hits Bingo!
    val groupBingoWinners = remember(bingoCards) {
        bingoCards
            .filter { it.hasBingo && it.bingoLineCount > 0 }
            .sortedByDescending { it.bingoLineCount }
    }
    var bingoTrackerInitialized by remember(room.id) { mutableStateOf(false) }
    val lastKnownBingos = remember(room.id) { mutableStateMapOf<String, Int>() }

    LaunchedEffect(room.id, bingoCards) {
        if (bingoCards.isEmpty()) return@LaunchedEffect
        if (!bingoTrackerInitialized) {
            bingoCards.forEach { card ->
                lastKnownBingos[card.userId] = card.bingoLineCount
            }
            bingoTrackerInitialized = true
        } else {
            bingoCards.forEach { card ->
                val previous = lastKnownBingos[card.userId] ?: 0
                if (card.bingoLineCount > previous && card.userId != currentUserId) {
                    val label = if (card.bingoLineCount > 1) "${card.bingoLineCount}× BINGO" else "BINGO"
                    Toast.makeText(
                        context,
                        "${card.userName.ifBlank { "Ein Freund" }} hat gerade $label! Reihe wird zum Prüfen angezeigt.",
                        Toast.LENGTH_LONG
                    ).show()
                    inspectedWinnerUserId = card.userId
                }
                lastKnownBingos[card.userId] = card.bingoLineCount
            }
        }
    }

    // Live toast when another player reveals all boards or starts a new round
    var prevRevealed by remember(room.id) { mutableStateOf(room.boardsRevealed) }
    LaunchedEffect(room.boardsRevealed) {
        if (room.boardsRevealed && !prevRevealed) {
            Toast.makeText(context, "Alle Bingo-Boards wurden aufgedeckt! Tippe auf Reveal.", Toast.LENGTH_LONG).show()
        }
        prevRevealed = room.boardsRevealed
    }

    var prevRound by remember(room.id) { mutableStateOf(room.roundNumber.coerceAtLeast(1)) }
    LaunchedEffect(room.roundNumber) {
        val curr = room.roundNumber.coerceAtLeast(1)
        if (curr > prevRound) {
            Toast.makeText(context, "Runde $curr wurde gestartet!", Toast.LENGTH_SHORT).show()
        }
        prevRound = curr
    }

    val navItems = remember {
        listOf(
            FloatingNavItem("Übersicht", Icons.Default.Dashboard, ElectricViolet, "nav_room_overview"),
            FloatingNavItem("Bingo", Icons.Default.GridOn, NeonMint, "nav_room_bingo"),
            FloatingNavItem("Wetten", Icons.Default.TrendingUp, SunsetOrange, "nav_room_bets"),
            FloatingNavItem("Top", Icons.Default.EmojiEvents, SolarGold, "nav_room_top")
        )
    }

    fun shareGroupInvite() {
        val inviteUrl = "https://heinemannjustus008-boop.github.io/Party-app/play/?join=${room.code}"
        val shareText = "Komm in unsere Gruppe \"${room.name}\" bei PartyBingo & Bet!\nDirekt beitreten: $inviteUrl\n(Code: #${room.code})"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "Freunde einladen"))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Scaffold(
            containerColor = ObsidianBg,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        groupNameDraft = room.name
                                        showGroupSettingsDialog = true
                                    }
                                    .padding(end = 6.dp)
                                    .testTag("room_title_edit_trigger")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = room.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Gruppennamen bearbeiten",
                                        tint = ElectricViolet,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ElectricVioletContainer,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                clipboard?.setPrimaryClip(ClipData.newPlainText("Gruppen-Code", room.code))
                                                Toast.makeText(context, "Code ${room.code} kopiert!", Toast.LENGTH_SHORT).show()
                                            }
                                            .testTag("copy_room_code_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = "Code kopieren",
                                                tint = ElectricViolet,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Runde ${room.roundNumber.coerceAtLeast(1)} • ${members.size.coerceAtLeast(bingoCards.size)} Spieler",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack, modifier = Modifier.testTag("back_to_lobby")) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Zurück",
                                    tint = TextPrimary
                                )
                            }
                        },
                        actions = {
                            Surface(
                                onClick = {
                                    groupNameDraft = room.name
                                    showGroupSettingsDialog = true
                                },
                                shape = CircleShape,
                                color = SolarGoldContainer,
                                border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MonetizationOn,
                                        contentDescription = null,
                                        tint = SolarGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "$userCoins",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = SolarGold
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    groupNameDraft = room.name
                                    showGroupSettingsDialog = true
                                },
                                modifier = Modifier.testTag("room_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Gruppen-Einstellungen",
                                    tint = TextSecondary
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = ObsidianBg,
                            titleContentColor = TextPrimary
                        )
                    )
                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f))
                    // Live Group Bingo Winners Strip (visible on every tab, tap to view friend's board!)
                    AnimatedVisibility(visible = groupBingoWinners.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            NeonMint.copy(alpha = 0.16f),
                                            SolarGold.copy(alpha = 0.12f)
                                        )
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = SolarGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "BINGO:",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = NeonMint
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(groupBingoWinners, key = { it.userId }) { winner ->
                                    val isMe = winner.userId == currentUserId
                                    val displayWinnerName = if (isMe) "Du" else winner.userName.ifBlank { "Freund" }
                                    Surface(
                                        onClick = { inspectedWinnerUserId = winner.userId },
                                        shape = CircleShape,
                                        color = ObsidianCard,
                                        border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.55f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "$displayWinnerName (${winner.bingoLineCount}×)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                            )
                                            Icon(
                                                imageVector = Icons.Default.Visibility,
                                                contentDescription = "Board ansehen",
                                                tint = NeonMint,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                when (selectedTab) {
                    0 -> GroupOverviewTab(
                        room = room,
                        currentUserId = currentUserId,
                        members = members,
                        bingoCards = bingoCards,
                        bets = bets,
                        userCoins = userCoins,
                        onOpenBingoTab = { selectedTab = 1 },
                        onOpenBetsTab = { selectedTab = 2 },
                        onOpenLeaderboardTab = { selectedTab = 3 },
                        onOpenNewBet = {
                            selectedTab = 2
                            showNewBetDialog = true
                        },
                        onRevealAllBoards = {
                            if (room.boardsRevealed) {
                                showGroupRevealDialog = true
                            } else {
                                showRevealConfirmDialog = true
                            }
                        },
                        onRequestNewRound = { showNewRoundDialog = true },
                        onInspectWinner = { uid -> inspectedWinnerUserId = uid }
                    )
                    1 -> BingoTab(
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
                                showGroupRevealDialog = true
                            } else {
                                showRevealConfirmDialog = true
                            }
                        },
                        onRequestNewRound = { showNewRoundDialog = true },
                        onLockBingoBoard = onLockBingoBoard
                    )
                    2 -> MarketsTab(
                        currentUserId = currentUserId,
                        roomCreatorId = room.createdBy,
                        userCoins = userCoins,
                        bets = bets,
                        savedBetQuestions = savedIdeas.savedBetQuestions,
                        userWagers = userWagers,
                        allWagersByBet = allWagersByBet,
                        isAiLoading = isAiLoading,
                        showNewBetDialog = showNewBetDialog,
                        onDismissNewBetDialog = { showNewBetDialog = false },
                        onOpenBatchBets = onOpenQuickBetsForThisGroup,
                        onRefillMyCoins = onRefillMyCoins,
                        onCreateCustomBet = onCreateCustomBet,
                        onDeleteBet = onDeleteBet,
                        onPlaceWager = onPlaceWager,
                        onResolveBet = onResolveBet,
                        onCancelAndRefundBet = onCancelAndRefundBet,
                        onGenerateAiBets = onGenerateAiBets
                    )
                    3 -> LeaderboardTab(
                        members = members,
                        bingoCards = bingoCards,
                        currentUserId = currentUserId,
                        boardsRevealed = room.boardsRevealed,
                        onRevealAllBoards = {
                            if (room.boardsRevealed) {
                                showGroupRevealDialog = true
                            } else {
                                showRevealConfirmDialog = true
                            }
                        }
                    )
                }
            }
        }

        // Floating "+ Neue Wette" pill positioned cleanly ABOVE the floating OLED nav bar on Wetten tab
        if (selectedTab == 2) {
            ExtendedFloatingActionButton(
                onClick = { showNewBetDialog = true },
                icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                text = { Text("Neue Wette", fontWeight = FontWeight.Bold) },
                containerColor = ElectricViolet,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 92.dp)
                    .testTag("create_bet_fab")
            )
        }

        // iPhone-style Floating OLED Glass Pill Navigation Bar
        FloatingOledNavBar(
            items = navItems,
            selectedIndex = selectedTab,
            onItemSelected = { selectedTab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Group Settings Dialog (Auto-saving Rename + Share + Refill + Clean Stacked Leave/Delete!)
    if (showGroupSettingsDialog) {
        val nameChanged = groupNameDraft.isNotBlank() && groupNameDraft.trim() != room.name
        AlertDialog(
            onDismissRequest = { showGroupSettingsDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Gruppen-Einstellungen", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Gruppenname bearbeiten",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        OutlinedTextField(
                            value = groupNameDraft,
                            onValueChange = { groupNameDraft = it },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_rename_group_input")
                        )
                        if (nameChanged) {
                            Button(
                                onClick = {
                                    onRenameGroup(groupNameDraft.trim())
                                    showGroupSettingsDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_save_rename_button")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Neuen Namen speichern", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(color = ObsidianBorder)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Freunde einladen (#${room.code})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { shareGroupInvite() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_group_invite_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Teilen", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val inviteUrl = "https://heinemannjustus008-boop.github.io/Party-app/play/?join=${room.code}"
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Einladungs-Link", inviteUrl))
                                    Toast.makeText(context, "Einladungs-Link kopiert!", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Link")
                            }
                        }
                    }

                    HorizontalDivider(color = ObsidianBorder)

                    // Coins Refill
                    if (isCreator) {
                        FilledTonalButton(
                            onClick = {
                                onRefillAllCoins()
                                showGroupSettingsDialog = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("refill_all_coins_button")
                        ) {
                            Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = SolarGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("+500 Coins für alle Spieler", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = {
                                onRefillMyCoins()
                                showGroupSettingsDialog = false
                            },
                            enabled = userCoins < 250,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = SolarGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (userCoins < 250) "+500 Coins nachladen" else "Genug Coins ($userCoins)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    HorizontalDivider(color = ObsidianBorder)

                    // Full-width stacked Leave / Delete buttons (Delete guarded by 2-step confirm!)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isCreator) {
                            Button(
                                onClick = {
                                    showGroupSettingsDialog = false
                                    showDeleteRoomConfirm = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CoralRed,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Gruppe komplett löschen", fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                showGroupSettingsDialog = false
                                onLeaveGroup()
                            },
                            border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Gruppe verlassen", color = CoralRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (nameChanged) {
                            onRenameGroup(groupNameDraft.trim())
                        }
                        showGroupSettingsDialog = false
                    }
                ) {
                    Text(if (nameChanged) "Speichern & Fertig" else "Fertig", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 2-Step Confirmation before deleting the entire group for all members
    if (showDeleteRoomConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteRoomConfirm = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Gruppe wirklich löschen?", fontWeight = FontWeight.ExtraBold, color = CoralRed)
            },
            text = {
                Text(
                    text = "Die Gruppe „${room.name}“ wird für alle Mitglieder dauerhaft entfernt. Wenn du nur rausgehen möchtest, nutze stattdessen „Gruppe verlassen“.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteRoomConfirm = false
                        onDeleteGroup()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Endgültig löschen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteRoomConfirm = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Live Winner Bingo Verification Dialog (reveals only winning Bingo line; keeps rest blurred until full Reveal)
    val inspectedCard = inspectedWinnerUserId?.let { uid -> bingoCards.find { it.userId == uid } }
    if (inspectedCard != null) {
        WinnerBingoVerifyDialog(
            room = room,
            card = inspectedCard,
            currentUserId = currentUserId,
            onDismiss = { inspectedWinnerUserId = null },
            onRequestFullReveal = {
                if (room.boardsRevealed) {
                    showGroupRevealDialog = true
                } else {
                    showRevealConfirmDialog = true
                }
            }
        )
    }

    // Confirmation Dialog before first Reveal in a round
    if (showRevealConfirmDialog) {
        RevealConfirmDialog(
            room = room,
            playerCount = members.size.coerceAtLeast(bingoCards.size).coerceAtLeast(1),
            onDismiss = { showRevealConfirmDialog = false },
            onConfirmReveal = {
                onBroadcastRevealBoards()
                showGroupRevealDialog = true
            }
        )
    }

    // Group-wide Reveal Gallery Dialog
    if (showGroupRevealDialog) {
        GroupRevealDialog(
            room = room,
            bingoCards = bingoCards,
            currentUserId = currentUserId,
            onDismiss = { showGroupRevealDialog = false },
            onRequestNewRound = { showNewRoundDialog = true }
        )
    }

    // Start New Round Dialog
    if (showNewRoundDialog) {
        NewRoundDialog(
            room = room,
            onDismiss = { showNewRoundDialog = false },
            onStartNewRound = onStartNewRound
        )
    }
}
