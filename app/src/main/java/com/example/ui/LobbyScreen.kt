package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.Room
import com.example.data.UserSavedIdeas
import com.example.ui.theme.*

private const val WEB_PLAY_URL = "https://heinemannjustus008-boop.github.io/Party-app/play/"

fun buildGroupInviteLink(code: String): String = "${WEB_PLAY_URL}?join=${code.trim().uppercase()}"

fun extractRoomCodeFromInput(raw: String): String {
    val trimmed = raw.trim()
    val joinMatch = Regex("[?&]join=([A-Za-z0-9]{4,10})", RegexOption.IGNORE_CASE).find(trimmed)
    if (joinMatch != null) return joinMatch.groupValues[1].uppercase()
    return trimmed.removePrefix("#").filter { it.isLetterOrDigit() }.uppercase()
}

/**
 * Layer 1: Minimal OLED Home with Floating OLED Bottom Navigation Bar (Gruppen | Beitreten | Profil).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LobbyScreen(
    currentUserId: String,
    displayName: String,
    userEmail: String,
    userRooms: List<Room>,
    savedIdeas: UserSavedIdeas,
    defaultGridSize: Int,
    notificationsEnabled: Boolean,
    hasNotificationPermission: Boolean,
    onToggleNotifications: (Boolean) -> Unit,
    onTestNotification: () -> Unit,
    onUpdateDefaultGridSize: (Int) -> Unit,
    onClearAllSavedIdeas: () -> Unit,
    onRemoveSavedBingoIdea: (String) -> Unit,
    onRemoveSavedBetQuestion: (String) -> Unit,
    onUpdateNickname: (String) -> Unit,
    onCreateGroup: (groupName: String, startingCoins: Int) -> Unit,
    onRenameGroup: (roomId: String, newName: String) -> Unit,
    onLeaveGroup: (roomId: String) -> Unit,
    onDeleteGroup: (roomId: String) -> Unit,
    onJoinRoom: (code: String) -> Unit,
    onRoomSelected: (room: Room, initialTab: Int) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val context = LocalContext.current
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.hero_oled_party) else null

    var selectedHomeTab by rememberSaveable { mutableIntStateOf(0) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }

    var newGroupName by remember { mutableStateOf("") }
    var newGroupCoins by remember { mutableIntStateOf(1000) }
    var joinCodeInput by remember { mutableStateOf("") }
    var nicknameDraft by remember(displayName) { mutableStateOf(displayName) }

    var roomToRename by remember { mutableStateOf<Room?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var roomToLeaveOrDelete by remember { mutableStateOf<Room?>(null) }

    BackHandler(enabled = selectedHomeTab != 0) {
        selectedHomeTab = 0
    }

    val homeNavItems = remember {
        listOf(
            FloatingNavItem("Gruppen", Icons.Default.Groups, NeonMint, "home_tab_groups"),
            FloatingNavItem("Beitreten", Icons.Default.Tag, ElectricViolet, "home_tab_join"),
            FloatingNavItem("Profil", Icons.Default.Person, SolarGold, "home_tab_profile")
        )
    }

    fun shareInvite(room: Room) {
        val link = buildGroupInviteLink(room.code)
        val shareText = "Komm in meine PartyBingo-Gruppe \"${room.name}\"!\nLink: $link\nOder Code: #${room.code}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Gruppe teilen"))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 112.dp)
            ) {
                // Minimal OLED Top Bar
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground_img),
                                contentDescription = "PartyBingo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Column {
                                Text(
                                    text = "PartyBingo",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextPrimary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(NeonMint)
                                    )
                                    Text(
                                        text = displayName.ifBlank { "Spieler" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        // Profile Avatar Pill (48dp touch target) -> jumps to Profil tab
                        Surface(
                            onClick = { selectedHomeTab = 2 },
                            shape = CircleShape,
                            color = if (selectedHomeTab == 2) SolarGoldContainer else ObsidianSurface,
                            border = BorderStroke(
                                1.dp,
                                if (selectedHomeTab == 2) SolarGold else ObsidianBorderBright
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_profile_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = displayName.trim().firstOrNull()?.uppercase() ?: "P",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (selectedHomeTab == 2) SolarGold else ElectricViolet
                                )
                            }
                        }
                    }
                }

                when (selectedHomeTab) {
                    // ==================== TAB 0: GRUPPEN ====================
                    0 -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        newGroupName = ""
                                        newGroupCoins = 1000
                                        showCreateGroupDialog = true
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricViolet,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .height(54.dp)
                                        .testTag("home_new_group_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Neue Gruppe",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        joinCodeInput = ""
                                        showJoinDialog = true
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, ObsidianBorderBright),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = ObsidianSurface,
                                        contentColor = TextPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(0.85f)
                                        .height(54.dp)
                                        .testTag("home_join_code_button")
                                ) {
                                    Icon(Icons.Default.Tag, contentDescription = null, tint = NeonMint, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Beitreten",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (userRooms.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "DEINE GRUPPEN",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = TextMuted,
                                        letterSpacing = 1.sp
                                    )
                                    Text(
                                        text = "${userRooms.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricViolet
                                    )
                                }
                            }

                            items(userRooms, key = { it.id }) { room ->
                                HomeGroupCard(
                                    room = room,
                                    isHost = room.createdBy == currentUserId,
                                    onOpenBingo = { onRoomSelected(room, 0) },
                                    onOpenWetten = { onRoomSelected(room, 1) },
                                    onOpenCrew = { onRoomSelected(room, 2) },
                                    onShareInvite = { shareInvite(room) },
                                    onRequestRename = {
                                        roomToRename = room
                                        renameInput = room.name
                                    },
                                    onRequestLeaveOrDelete = { roomToLeaveOrDelete = room }
                                )
                            }
                        } else {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = ObsidianSurface,
                                    border = BorderStroke(1.dp, ObsidianBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(0.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(172.dp)
                                        ) {
                                            AsyncImage(
                                                model = R.drawable.hero_oled_party,
                                                contentDescription = "PartyBingo Vorschau",
                                                placeholder = previewPainter,
                                                error = previewPainter,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            colors = listOf(
                                                                Color.Transparent,
                                                                ObsidianSurface
                                                            )
                                                        )
                                                    )
                                            )
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp, vertical = 18.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = "Starte deine erste Runde",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "Erstelle eine Gruppe, teile den Link und spielt sofort Bingo & Wetten in Echtzeit.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextSecondary
                                            )
                                            Button(
                                                onClick = {
                                                    newGroupName = ""
                                                    newGroupCoins = 1000
                                                    showCreateGroupDialog = true
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = NeonMint,
                                                    contentColor = OnNeonMint
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(50.dp)
                                                    .testTag("empty_start_group_button")
                                            ) {
                                                Text("Erste Party-Gruppe starten", fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ==================== TAB 1: BEITRETEN & ERSTELLEN ====================
                    1 -> {
                        item {
                            val extracted = extractRoomCodeFromInput(joinCodeInput)
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = ObsidianSurface,
                                border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(NeonMintContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Tag, contentDescription = null, tint = NeonMint, modifier = Modifier.size(20.dp))
                                        }
                                        Column {
                                            Text(
                                                text = "Gruppe beitreten",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "6-stelligen Code oder Einladungs-Link eingeben",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = joinCodeInput,
                                        onValueChange = { joinCodeInput = it },
                                        label = { Text("Code oder Link") },
                                        placeholder = { Text("z. B. 937482") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("tab_join_code_input")
                                    )

                                    Button(
                                        onClick = {
                                            onJoinRoom(extracted)
                                            joinCodeInput = ""
                                        },
                                        enabled = extracted.length >= 4,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = NeonMint,
                                            contentColor = OnNeonMint
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("tab_join_submit_button")
                                    ) {
                                        Text("Sofort beitreten", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }

                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = ObsidianSurface,
                                border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(ElectricVioletContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(20.dp))
                                        }
                                        Column {
                                            Text(
                                                text = "Neue Party-Gruppe",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "Starte einen neuen Raum für deine Crew",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = newGroupName,
                                        onValueChange = { newGroupName = it },
                                        label = { Text("Gruppenname") },
                                        placeholder = { Text("z. B. Silvester Crew") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("tab_create_group_name_input")
                                    )

                                    Text(
                                        text = "Start-Coins pro Spieler",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(500, 1000, 2500).forEach { coins ->
                                            val selected = newGroupCoins == coins
                                            Surface(
                                                onClick = { newGroupCoins = coins },
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) SolarGoldContainer else ObsidianCard,
                                                border = BorderStroke(1.dp, if (selected) SolarGold else ObsidianBorder),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "$coins",
                                                        fontFamily = MonoFontFamily,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = if (selected) SolarGold else TextPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            val chosen = newGroupName.trim().ifBlank { "Party-Crew" }
                                            onCreateGroup(chosen, newGroupCoins)
                                            newGroupName = ""
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricViolet,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("tab_create_group_submit_button")
                                    ) {
                                        Text("Gruppe erstellen", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }

                    // ==================== TAB 2: PROFIL & EINSTELLUNGEN ====================
                    2 -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = ObsidianSurface,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(SolarGoldContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = displayName.trim().firstOrNull()?.uppercase() ?: "P",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = SolarGold
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = displayName.ifBlank { "Spieler" },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = TextPrimary
                                            )
                                            if (userEmail.isNotBlank()) {
                                                Text(
                                                    text = userEmail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = nicknameDraft,
                                            onValueChange = { nicknameDraft = it },
                                            label = { Text("Spielername") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                if (nicknameDraft.isNotBlank()) onUpdateNickname(nicknameDraft.trim())
                                            },
                                            enabled = nicknameDraft.isNotBlank() && nicknameDraft.trim() != displayName,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.height(54.dp)
                                        ) {
                                            Text("OK", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = ObsidianSurface,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Standard-Bingo-Größe",
                                        style = MaterialTheme.typography.titleSmall,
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
                                                color = if (selected) NeonMintContainer else ObsidianCard,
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
                            }
                        }

                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = ObsidianSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (notificationsEnabled) NeonMint.copy(alpha = 0.45f) else ObsidianBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(if (notificationsEnabled) NeonMintContainer else ObsidianCard),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (notificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                                    contentDescription = null,
                                                    tint = if (notificationsEnabled) NeonMint else TextSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "Benachrichtigungen",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TextPrimary
                                                )
                                                Text(
                                                    text = if (notificationsEnabled) {
                                                        "Aktiv für Bingos, Wetten & Runden"
                                                    } else if (!hasNotificationPermission) {
                                                        "Tippe zum Aktivieren im System"
                                                    } else {
                                                        "Pausiert"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = notificationsEnabled,
                                            onCheckedChange = onToggleNotifications,
                                            modifier = Modifier.testTag("profile_notifications_switch")
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = onTestNotification,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, ObsidianBorderBright),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("profile_test_notification_button")
                                    ) {
                                        Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(17.dp), tint = ElectricViolet)
                                        Spacer(Modifier.width(7.dp))
                                        Text("Test-Benachrichtigung senden", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        val savedCount = savedIdeas.savedBingoItems.size + savedIdeas.savedBetQuestions.size
                        if (savedCount > 0) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = ObsidianSurface,
                                    border = BorderStroke(1.dp, ObsidianBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Gespeicherte Ideen ($savedCount)",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                            )
                                            TextButton(onClick = onClearAllSavedIdeas) {
                                                Text("Alle leeren", color = CoralRed)
                                            }
                                        }

                                        if (savedIdeas.savedBingoItems.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                savedIdeas.savedBingoItems.take(12).forEach { idea ->
                                                    InputChip(
                                                        selected = false,
                                                        onClick = { onRemoveSavedBingoIdea(idea) },
                                                        label = { Text(idea, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                        trailingIcon = {
                                                            Icon(Icons.Default.Close, contentDescription = "Entfernen", modifier = Modifier.size(14.dp))
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        if (savedIdeas.savedBetQuestions.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                savedIdeas.savedBetQuestions.take(8).forEach { q ->
                                                    InputChip(
                                                        selected = false,
                                                        onClick = { onRemoveSavedBetQuestion(q) },
                                                        label = { Text(q, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onSignOut,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ObsidianBorderBright),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("sign_out_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Abmelden")
                                }
                                OutlinedButton(
                                    onClick = { showDeleteAccountConfirm = true },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.5f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralRed),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Konto löschen")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating OLED Glass Pill Navigation Bar on Home
        FloatingOledNavBar(
            items = homeNavItems,
            selectedIndex = selectedHomeTab,
            onItemSelected = { selectedHomeTab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // 1-Step Create Group Dialog
    if (showCreateGroupDialog) {
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Neue Gruppe", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        label = { Text("Gruppenname") },
                        placeholder = { Text("z. B. Silvester Crew") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_group_name_input")
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Start-Coins pro Spieler",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(500, 1000, 2500).forEach { coins ->
                                val selected = newGroupCoins == coins
                                Surface(
                                    onClick = { newGroupCoins = coins },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) SolarGoldContainer else ObsidianSurface,
                                    border = BorderStroke(1.dp, if (selected) SolarGold else ObsidianBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "$coins",
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (selected) SolarGold else TextPrimary
                                        )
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
                        onCreateGroup(newGroupName.trim().ifBlank { "Party-Crew" }, newGroupCoins)
                        showCreateGroupDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_create_group_button")
                ) {
                    Text("Erstellen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Join by Code or Invite Link Dialog
    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Gruppe beitreten", fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = joinCodeInput,
                    onValueChange = { joinCodeInput = it },
                    label = { Text("Code oder Einladungs-Link") },
                    placeholder = { Text("z. B. 482910") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_room_code_input")
                )
            },
            confirmButton = {
                val extracted = extractRoomCodeFromInput(joinCodeInput)
                Button(
                    onClick = {
                        onJoinRoom(extracted)
                        showJoinDialog = false
                    },
                    enabled = extracted.length >= 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonMint,
                        contentColor = OnNeonMint
                    ),
                    modifier = Modifier.testTag("confirm_join_room_button")
                ) {
                    Text("Beitreten", fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Rename Group Dialog
    if (roomToRename != null) {
        val target = roomToRename!!
        AlertDialog(
            onDismissRequest = { roomToRename = null },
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
                        onRenameGroup(target.id, renameInput.trim())
                        roomToRename = null
                    },
                    enabled = renameInput.isNotBlank(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Speichern")
                }
            },
            dismissButton = {
                TextButton(onClick = { roomToRename = null }) { Text("Abbrechen") }
            }
        )
    }

    // Leave / Delete Group Confirm Dialog
    if (roomToLeaveOrDelete != null) {
        val target = roomToLeaveOrDelete!!
        val isHost = target.createdBy == currentUserId
        AlertDialog(
            onDismissRequest = { roomToLeaveOrDelete = null },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text(if (isHost) "Gruppe löschen?" else "Gruppe verlassen?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (isHost) {
                        "\"${target.name}\" wird für alle Mitglieder dauerhaft gelöscht."
                    } else {
                        "Du verlässt \"${target.name}\" und kannst jederzeit per Code wieder beitreten."
                    },
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isHost) onDeleteGroup(target.id) else onLeaveGroup(target.id)
                        roomToLeaveOrDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isHost) "Löschen" else "Verlassen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { roomToLeaveOrDelete = null }) { Text("Abbrechen") }
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Account wirklich löschen?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Dein Konto und deine gespeicherten Daten werden dauerhaft entfernt.",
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
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Endgültig löschen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountConfirm = false }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun HomeGroupCard(
    room: Room,
    isHost: Boolean,
    onOpenBingo: () -> Unit,
    onOpenWetten: () -> Unit,
    onOpenCrew: () -> Unit,
    onShareInvite: () -> Unit,
    onRequestRename: () -> Unit,
    onRequestLeaveOrDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onOpenBingo() }
            .testTag("home_group_card_${room.id}"),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = room.name.ifBlank { "Party-Gruppe" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#${room.code}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = ElectricViolet
                        )
                        Text(text = "•", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            text = "${room.memberUids.size.coerceAtLeast(1)} Spieler",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(text = "•", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            text = "Runde ${room.roundNumber.coerceAtLeast(1)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = TextSecondary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onShareInvite,
                        modifier = Modifier.testTag("home_share_group_${room.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Einladungs-Link teilen",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Gruppen-Optionen",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = ObsidianCard
                        ) {
                            DropdownMenuItem(
                                text = { Text("Umbenennen") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onRequestRename()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isHost) "Gruppe löschen" else "Verlassen", color = CoralRed) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isHost) Icons.Default.DeleteOutline else Icons.AutoMirrored.Filled.ExitToApp,
                                        contentDescription = null,
                                        tint = CoralRed
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onRequestLeaveOrDelete()
                                }
                            )
                        }
                    }
                }
            }

            // Direct 1-Tap Jump Pills: Bingo (Mint) | Wetten (Blue) | Crew (Gold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onOpenBingo,
                    shape = RoundedCornerShape(13.dp),
                    color = NeonMintContainer,
                    border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_jump_bingo_${room.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.GridOn, contentDescription = null, tint = NeonMint, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Bingo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = NeonMint)
                    }
                }

                Surface(
                    onClick = onOpenWetten,
                    shape = RoundedCornerShape(13.dp),
                    color = ElectricVioletContainer,
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_jump_bets_${room.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.TrendingUp, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Wetten", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = ElectricViolet)
                    }
                }

                Surface(
                    onClick = onOpenCrew,
                    shape = RoundedCornerShape(13.dp),
                    color = SolarGoldContainer,
                    border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_jump_crew_${room.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SolarGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Crew", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = SolarGold)
                    }
                }
            }
        }
    }
}
