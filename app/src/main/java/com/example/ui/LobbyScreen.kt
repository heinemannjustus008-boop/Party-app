package com.example.ui

import android.content.Intent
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
 * Layer 1: Ultra-clear Single-Screen Home (Zero Lobby Tabs!).
 * Immediate 2-second orientation:
 * - Header (Brand + Profile Sheet)
 * - 2 unmistakable actions: "+ Neue Gruppe" & "# Beitreten"
 * - Active Groups Live Feed with direct 1-tap Bingo / Wetten jump pills & Share Invite Link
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

    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }

    var newGroupName by remember { mutableStateOf("") }
    var newGroupCoins by remember { mutableIntStateOf(1000) }
    var joinCodeInput by remember { mutableStateOf("") }

    var roomToRename by remember { mutableStateOf<Room?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var roomToLeaveOrDelete by remember { mutableStateOf<Room?>(null) }

    fun shareInvite(room: Room) {
        val link = buildGroupInviteLink(room.code)
        val shareText = "Komm in meine PartyBingo-Gruppe \"${room.name}\"!\nLink: $link\nOder Code: #${room.code}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Gruppe teilen"))
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 36.dp)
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

                    // Profile Avatar Pill (48dp touch target)
                    Surface(
                        onClick = { showAccountSheet = true },
                        shape = CircleShape,
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorderBright),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_profile_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = displayName.trim().firstOrNull()?.uppercase() ?: "P",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = ElectricViolet
                            )
                        }
                    }
                }
            }

            // Immediate 2-Button Action Row: Neue Gruppe | Beitreten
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

            // Section Header when groups exist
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
                        onShareInvite = { shareInvite(room) },
                        onRequestRename = {
                            roomToRename = room
                            renameInput = room.name
                        },
                        onRequestLeaveOrDelete = { roomToLeaveOrDelete = room }
                    )
                }
            } else {
                // Clean Minimal OLED Empty State with bespoke Hero Art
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

    // Account & Settings Bottom Sheet
    if (showAccountSheet) {
        var nicknameDraft by remember(displayName) { mutableStateOf(displayName) }
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            containerColor = ObsidianSurface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Profil & Einstellungen",
                            style = MaterialTheme.typography.titleLarge,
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

                // Nickname Row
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

                // Default Grid Size
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Standard-Bingo-Größe",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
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

                // Saved ideas quick summary + clear
                val savedCount = savedIdeas.savedBingoItems.size + savedIdeas.savedBetQuestions.size
                if (savedCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianCard,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$savedCount gespeicherte Ideen",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            TextButton(onClick = onClearAllSavedIdeas) {
                                Text("Leeren", color = CoralRed)
                            }
                        }
                    }
                }

                HorizontalDivider(color = ObsidianBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            showAccountSheet = false
                            onSignOut()
                        },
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
                        onClick = {
                            showAccountSheet = false
                            showDeleteAccountConfirm = true
                        },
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

                Spacer(Modifier.height(8.dp))
            }
        }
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
            // Top Row: Title + Meta + Share + Menu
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
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = "${room.memberUids.size.coerceAtLeast(1)} Spieler",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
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

            // Direct 1-Tap Jump Pills: Bingo (Mint) | Wetten (Electric Blue)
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
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = null,
                            tint = NeonMint,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Bingo",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = NeonMint
                        )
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
                        Icon(
                            imageVector = Icons.Default.TrendingUp,
                            contentDescription = null,
                            tint = ElectricViolet,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Wetten",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = ElectricViolet
                        )
                    }
                }
            }
        }
    }
}
