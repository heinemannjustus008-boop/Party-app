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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Room
import com.example.data.UserSavedIdeas
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LobbyScreen(
    currentUserId: String,
    displayName: String,
    userEmail: String,
    userRooms: List<Room>,
    savedIdeas: UserSavedIdeas = UserSavedIdeas(),
    defaultGridSize: Int = 3,
    onUpdateDefaultGridSize: (Int) -> Unit = {},
    onClearAllSavedIdeas: () -> Unit = {},
    onRemoveSavedBingoIdea: (String) -> Unit = {},
    onRemoveSavedBetQuestion: (String) -> Unit = {},
    onUpdateNickname: (String) -> Unit,
    onStartQuickBingo: () -> Unit,
    onStartQuickBets: () -> Unit,
    onCreateGroup: (groupName: String, startingCoins: Int) -> Unit,
    onRenameGroup: (roomId: String, newName: String) -> Unit,
    onLeaveGroup: (roomId: String) -> Unit,
    onDeleteGroup: (roomId: String) -> Unit,
    onJoinRoom: (code: String) -> Unit,
    onRoomSelected: (room: Room, initialTab: Int) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedLobbyTab by remember { mutableIntStateOf(0) } // 0 = Übersicht (Left), 1 = Spiele (Center), 2 = Gruppen (Right)
    var showJoinDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var groupToRename by remember { mutableStateOf<Room?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var groupToConfirmExit by remember { mutableStateOf<Room?>(null) }
    var roomCodeInput by remember { mutableStateOf("") }
    var newGroupName by remember { mutableStateOf("") }
    var newGroupCoins by remember { mutableStateOf("1000") }
    var nicknameInput by remember(displayName) { mutableStateOf(displayName) }

    val initialChar = displayName.firstOrNull()?.uppercase() ?: "P"
    val totalSavedIdeas = savedIdeas.savedBingoItems.size + savedIdeas.savedBetQuestions.size

    val navItems = remember {
        listOf(
            FloatingNavItem("Übersicht", Icons.Default.Dashboard, ElectricViolet, "nav_home_overview"),
            FloatingNavItem("Spiele", Icons.Default.SportsEsports, NeonMint, "nav_home_games"),
            FloatingNavItem("Gruppen", Icons.Default.Groups, SunsetOrange, "nav_home_groups")
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 116.dp)
        ) {
            // 1. Clean Top Header: Brand/Greeting on Left, Profile Avatar on Right (No standalone Logout button)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "PartyBingo & Bet",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Hi, $displayName",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        onClick = {
                            nicknameInput = displayName
                            showProfileSheet = true
                        },
                        shape = CircleShape,
                        color = ObsidianCard,
                        border = BorderStroke(1.5.dp, ElectricViolet.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_profile_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(HeroStart, IosPurple))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initialChar,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            when (selectedLobbyTab) {
                // =============================================================
                // TAB 0 (LEFT): ÜBERSICHT (Compact, calm, zero duplication)
                // =============================================================
                0 -> {
                    // Compact Glossy Hero Card (Stats + Join/Create — games live in Spiele tab)
                    item {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(HeroStart, HeroMid, HeroEnd)
                                        )
                                    )
                                    .drawBehind {
                                        drawCircle(
                                            color = Color.White.copy(alpha = 0.14f),
                                            radius = size.width * 0.34f,
                                            center = Offset(size.width * 0.94f, size.height * 0.08f)
                                        )
                                    }
                                    .padding(18.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Text(
                                        text = "Bereit für deine Runde?",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            onClick = { selectedLobbyTab = 2 },
                                            shape = RoundedCornerShape(16.dp),
                                            color = Color.Black.copy(alpha = 0.28f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = "${userRooms.size}",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = NeonMint
                                                )
                                                Text(
                                                    text = if (userRooms.size == 1) "Gruppe" else "Gruppen",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White.copy(alpha = 0.88f),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = { selectedLobbyTab = 1 },
                                            shape = RoundedCornerShape(16.dp),
                                            color = Color.Black.copy(alpha = 0.28f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = "$totalSavedIdeas",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = SolarGold
                                                )
                                                Text(
                                                    text = "Ideen",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White.copy(alpha = 0.88f),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            onClick = { selectedLobbyTab = 1 },
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color.White,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("overview_start_game_btn")
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.SportsEsports, contentDescription = null, tint = Color(0xFF111114), modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Spiel starten", fontWeight = FontWeight.ExtraBold, color = Color(0xFF111114), maxLines = 1)
                                            }
                                        }
                                        Surface(
                                            onClick = { showJoinDialog = true },
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color.Black.copy(alpha = 0.32f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("join_room_fab")
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.Tag, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(5.dp))
                                                Text("Beitreten", fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Compact "Deine aktiven Gruppen" list (tap to jump straight in — full management lives in Gruppen tab)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Schnellzugriff",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                            if (userRooms.isNotEmpty()) {
                                TextButton(onClick = { selectedLobbyTab = 2 }) {
                                    Text("Verwalten", color = ElectricViolet, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (userRooms.isEmpty()) {
                        item {
                            EmptyGroupsCard(onCreateGroupClick = { showCreateGroupDialog = true })
                        }
                    } else {
                        items(userRooms.take(4), key = { "ov_${it.id}" }) { room ->
                            CompactGroupRow(
                                room = room,
                                onClick = { onRoomSelected(room, 0) }
                            )
                        }
                    }
                }

                // =============================================================
                // TAB 1 (CENTER): SPIELE
                // =============================================================
                1 -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Spiele starten",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Wähle ein Spiel für deine Gruppe oder starte eine neue Runde",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    // Big Bingo Launch Card
                    item {
                        Surface(
                            onClick = onStartQuickBingo,
                            shape = RoundedCornerShape(24.dp),
                            color = ObsidianCard,
                            border = BorderStroke(1.2.dp, NeonMint.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("games_tab_bingo_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = NeonMintContainer,
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.GridOn, contentDescription = null, tint = NeonMint, modifier = Modifier.size(28.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Party-Bingo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                                    Text(
                                        text = "2×2 bis 5×5 Felder wählen, eigene Insider eintragen & live spielen",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = NeonMint)
                            }
                        }
                    }

                    // Big Wetten Launch Card
                    item {
                        Surface(
                            onClick = onStartQuickBets,
                            shape = RoundedCornerShape(24.dp),
                            color = ObsidianCard,
                            border = BorderStroke(1.2.dp, SunsetOrange.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_quick_bets_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = SunsetOrange.copy(alpha = 0.16f),
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.TrendingUp, contentDescription = null, tint = SunsetOrange, modifier = Modifier.size(28.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Freunde-Wetten", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                                    Text(
                                        text = "Ja/Nein oder eigene Antworten – tippt mit Spiel-Coins gegeneinander",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = SunsetOrange)
                            }
                        }
                    }

                    // Account Saved Ideas Library (persisted across all groups & future games!)
                    item {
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
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = NeonMint, modifier = Modifier.size(20.dp))
                                    Column {
                                        Text(
                                            text = "Deine gespeicherten Ideen (Account)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Wird automatisch gespeichert & in neuen Runden vorgeschlagen",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }

                                if (savedIdeas.savedBingoItems.isEmpty() && savedIdeas.savedBetQuestions.isEmpty()) {
                                    Text(
                                        text = "Noch nichts gespeichert — sobald du eigene Bingo-Felder oder Wettfragen eintippst, bleiben sie hier in deinem Account!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                } else {
                                    if (savedIdeas.savedBingoItems.isNotEmpty()) {
                                        Text(
                                            text = "Bingo-Ideen (${savedIdeas.savedBingoItems.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = NeonMint
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            savedIdeas.savedBingoItems.take(20).forEach { idea ->
                                                InputChip(
                                                    selected = false,
                                                    onClick = { onRemoveSavedBingoIdea(idea) },
                                                    label = { Text(idea, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    trailingIcon = {
                                                        Icon(Icons.Default.Close, contentDescription = "Entfernen", modifier = Modifier.size(14.dp))
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    if (savedIdeas.savedBetQuestions.isNotEmpty()) {
                                        Text(
                                            text = "Wettfragen (${savedIdeas.savedBetQuestions.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ElectricViolet
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            savedIdeas.savedBetQuestions.take(15).forEach { q ->
                                                InputChip(
                                                    selected = false,
                                                    onClick = { onRemoveSavedBetQuestion(q) },
                                                    label = { Text(q, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    trailingIcon = {
                                                        Icon(Icons.Default.Close, contentDescription = "Entfernen", modifier = Modifier.size(14.dp))
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // TAB 2 (RIGHT): GRUPPEN
                // =============================================================
                2 -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Deine Gruppen",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Alle Freundesgruppen mit Bingo & Wetten",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = ElectricVioletContainer,
                                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "${userRooms.size} aktiv",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricViolet,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { showCreateGroupDialog = true },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricViolet,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("create_group_button")
                                ) {
                                    Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Neue Gruppe", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { showJoinDialog = true },
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, ObsidianBorderBright),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                ) {
                                    Icon(Icons.Default.Tag, contentDescription = null, tint = NeonMint, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Code eingeben", color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (userRooms.isEmpty()) {
                        item {
                            EmptyGroupsCard(onCreateGroupClick = { showCreateGroupDialog = true })
                        }
                    } else {
                        items(userRooms, key = { it.id }) { room ->
                            FriendGroupCard(
                                room = room,
                                onOpenRoom = { tab -> onRoomSelected(room, tab) },
                                onRequestRename = {
                                    groupToRename = room
                                    renameInput = room.name
                                },
                                onCopyCode = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Gruppen-Code", room.code))
                                    Toast.makeText(context, "Code ${room.code} kopiert!", Toast.LENGTH_SHORT).show()
                                },
                                onShareInvite = {
                                    val shareText = "Komm in unsere Gruppe \"${room.name}\" bei PartyBingo & Bet! Gib einfach den Code #${room.code} ein."
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Freunde einladen"))
                                },
                                onRequestExit = {
                                    groupToConfirmExit = room
                                }
                            )
                        }
                    }
                }
            }
        }

        // iPhone-style Floating OLED Glass Pill Navigation Bar (Übersicht Left • Spiele Center • Gruppen Right)
        FloatingOledNavBar(
            items = navItems,
            selectedIndex = selectedLobbyTab,
            onItemSelected = { idx -> selectedLobbyTab = idx },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Rename Group Dialog
    if (groupToRename != null) {
        val target = groupToRename!!
        AlertDialog(
            onDismissRequest = { groupToRename = null },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Gruppenname bearbeiten", fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Neuer Gruppenname") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_group_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameInput.isNotBlank()) {
                            onRenameGroup(target.id, renameInput.trim())
                            groupToRename = null
                        }
                    },
                    enabled = renameInput.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_rename_group_button")
                ) {
                    Text("Speichern", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { groupToRename = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Leave or Delete Group Dialog (Clean Full-Width Stacked Buttons — Never Clipped!)
    if (groupToConfirmExit != null) {
        val target = groupToConfirmExit!!
        val isCreator = target.createdBy == currentUserId || target.createdBy.isBlank()
        AlertDialog(
            onDismissRequest = { groupToConfirmExit = null },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "\"${target.name}\"",
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isCreator)
                            "Möchtest du die Gruppe nur verlassen oder komplett für alle löschen?"
                        else
                            "Möchtest du diese Gruppe verlassen? Du kannst später mit #${target.code} wieder beitreten.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    if (isCreator) {
                        Button(
                            onClick = {
                                onDeleteGroup(target.id)
                                groupToConfirmExit = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralRed,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("confirm_delete_group_button")
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Gruppe komplett löschen", fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onLeaveGroup(target.id)
                            groupToConfirmExit = null
                        },
                        border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("confirm_leave_group_button")
                    ) {
                        Text("Gruppe verlassen", color = CoralRed, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { groupToConfirmExit = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Create New Friend Group Dialog
    if (showCreateGroupDialog) {
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ElectricVioletContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = ElectricViolet)
                        }
                    }
                    Text("Neue Freundesgruppe", fontWeight = FontWeight.ExtraBold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "In einer Gruppe könnt ihr zusammen beliebig viele Wetten aufnehmen, Bingo spielen und um Coins zocken.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        label = { Text("Gruppenname") },
                        placeholder = { Text("z.B. Freitag-Crew, Messe, Urlaub...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_group_name_input")
                    )
                    OutlinedTextField(
                        value = newGroupCoins,
                        onValueChange = { newGroupCoins = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("Start-Coins pro Spieler") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newGroupName.isNotBlank()) {
                            val coins = newGroupCoins.toIntOrNull()?.coerceIn(100, 100_000) ?: 1000
                            onCreateGroup(newGroupName.trim(), coins)
                            newGroupName = ""
                            newGroupCoins = "1000"
                            showCreateGroupDialog = false
                        }
                    },
                    enabled = newGroupName.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_create_group_button")
                ) {
                    Text("Gruppe erstellen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Full Profile & Account Settings Bottom Sheet (Nickname, Default Bingo Size, Saved Ideas, Sign Out, Delete Account)
    if (showProfileSheet) {
        val nameChanged = nicknameInput.isNotBlank() && nicknameInput.trim() != displayName
        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false },
            containerColor = ObsidianCard,
            contentColor = TextPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Profile Identity Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(HeroStart, IosPurple))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initialChar,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (userEmail.isNotBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = ObsidianBorder)

                // Setting 1: Nickname
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Spielername",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = nicknameInput,
                            onValueChange = { nicknameInput = it },
                            placeholder = { Text("Dein Name im Spiel") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_nickname_input")
                        )
                        Button(
                            onClick = {
                                if (nicknameInput.isNotBlank()) {
                                    onUpdateNickname(nicknameInput.trim())
                                }
                            },
                            enabled = nameChanged,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("profile_save_nickname_button")
                        ) {
                            Text("Speichern", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                // Setting 2: Standard Bingo Size
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Standard Bingo-Größe",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2, 3, 4, 5).forEach { sz ->
                            val selected = defaultGridSize == sz
                            Surface(
                                onClick = { onUpdateDefaultGridSize(sz) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) NeonMintContainer else ObsidianBg,
                                border = BorderStroke(1.dp, if (selected) NeonMint else ObsidianBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${sz}×${sz}",
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (selected) NeonMint else TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // Setting 3: Saved Account Ideas
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gespeicherte Ideen",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "${savedIdeas.savedBingoItems.size} Bingo • ${savedIdeas.savedBetQuestions.size} Wetten im Account",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (totalSavedIdeas > 0) {
                            TextButton(onClick = onClearAllSavedIdeas) {
                                Text("Leeren", color = CoralRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                HorizontalDivider(color = ObsidianBorder)

                // Account Actions: Sign Out & Delete Account
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showProfileSheet = false
                            onSignOut()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ObsidianBorderBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ausloggen", fontWeight = FontWeight.Bold, color = TextPrimary)
                    }

                    Button(
                        onClick = {
                            showProfileSheet = false
                            showDeleteAccountConfirm = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralRed.copy(alpha = 0.16f),
                            contentColor = CoralRed
                        ),
                        border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("delete_account_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Account löschen", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // 2-Step Confirm Delete Account Dialog
    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Account dauerhaft löschen?", fontWeight = FontWeight.ExtraBold, color = CoralRed)
            },
            text = {
                Text(
                    text = "Dein Konto, deine gespeicherten Bingo- & Wett-Ideen sowie deine Mitgliedschaften werden dauerhaft entfernt. Das kann nicht rückgängig gemacht werden.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("Endgültig löschen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountConfirm = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Join Group Dialog
    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Gruppe beitreten", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = roomCodeInput,
                    onValueChange = { roomCodeInput = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("6-stelliger Gruppen-Code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (roomCodeInput.length == 6) {
                            onJoinRoom(roomCodeInput.trim())
                            roomCodeInput = ""
                            showJoinDialog = false
                        }
                    },
                    enabled = roomCodeInput.length == 6,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_join_room")
                ) {
                    Text("Beitreten")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

@Composable
private fun HeroModeButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color(0xCC0D0E14),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.2f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactGroupRow(
    room: Room,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("compact_room_row_${room.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(NeonMint)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = room.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Runde ${room.roundNumber.coerceAtLeast(1)} • ${room.gridSize}×${room.gridSize} Bingo • ${room.memberUids.size} Spieler",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Gruppe öffnen",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FriendGroupCard(
    room: Room,
    onOpenRoom: (initialTab: Int) -> Unit,
    onRequestRename: () -> Unit,
    onCopyCode: () -> Unit,
    onShareInvite: () -> Unit,
    onRequestExit: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onOpenRoom(0) }
            .testTag("room_card_${room.id}"),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Group Name + Clean Edit/Share/Delete actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(NeonMint)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = room.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "#${room.code}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = ElectricViolet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onCopyCode() }
                            )
                            Text(
                                text = "• ${room.gridSize}×${room.gridSize} • ${room.memberUids.size} Spieler",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRequestRename,
                        modifier = Modifier.testTag("rename_group_btn_${room.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Gruppenname bearbeiten",
                            tint = ElectricViolet,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onShareInvite,
                        modifier = Modifier.testTag("share_group_btn_${room.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Freunde einladen",
                            tint = NeonMint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onRequestExit,
                        modifier = Modifier.testTag("delete_group_btn_${room.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Gruppe löschen oder verlassen",
                            tint = CoralRed,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Two crisp direct shortcuts (tapping the card itself opens Übersicht)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { onOpenRoom(1) },
                    shape = RoundedCornerShape(12.dp),
                    color = NeonMintContainer,
                    border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.GridOn, contentDescription = null, tint = NeonMint, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Bingo",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeonMint,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    onClick = { onOpenRoom(2) },
                    shape = RoundedCornerShape(12.dp),
                    color = SunsetOrange.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SunsetOrange.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.TrendingUp, contentDescription = null, tint = SunsetOrange, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Wetten",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SunsetOrange,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyGroupsCard(onCreateGroupClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ElectricVioletContainer,
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = ElectricViolet,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = "Noch keine Freundesgruppe",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = "Erstelle eine Gruppe für deine Freunde — darin könnt ihr alle Spiele, Bingo-Boards & Wetten gemeinsam verfolgen!",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onCreateGroupClick,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Erste Gruppe erstellen", fontWeight = FontWeight.Bold)
            }
        }
    }
}
