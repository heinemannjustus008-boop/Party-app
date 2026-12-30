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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import com.example.ui.theme.*

@Composable
fun LobbyScreen(
    currentUserId: String,
    displayName: String,
    userEmail: String,
    userRooms: List<Room>,
    onUpdateNickname: (String) -> Unit,
    onStartQuickBingo: () -> Unit,
    onStartQuickBets: () -> Unit,
    onCreateGroup: (groupName: String, startingCoins: Int) -> Unit,
    onRenameGroup: (roomId: String, newName: String) -> Unit,
    onLeaveGroup: (roomId: String) -> Unit,
    onDeleteGroup: (roomId: String) -> Unit,
    onJoinRoom: (code: String) -> Unit,
    onRoomSelected: (room: Room, initialTab: Int) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showJoinDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var groupToRename by remember { mutableStateOf<Room?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var groupToConfirmExit by remember { mutableStateOf<Room?>(null) }
    var roomCodeInput by remember { mutableStateOf("") }
    var newGroupName by remember { mutableStateOf("") }
    var newGroupCoins by remember { mutableStateOf("1000") }
    var nicknameInput by remember(displayName) { mutableStateOf(displayName) }

    val initialChar = displayName.firstOrNull()?.uppercase() ?: "P"

    val navItems = remember {
        listOf(
            FloatingNavItem("Gruppen", Icons.Default.Groups, ElectricViolet, "nav_home_groups"),
            FloatingNavItem("Bingo", Icons.Default.GridOn, NeonMint, "nav_home_bingo"),
            FloatingNavItem("Wetten", Icons.Default.TrendingUp, SunsetOrange, "nav_home_bets")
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
            // 1. iOS-style Minimal OLED User Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                nicknameInput = displayName
                                showNicknameDialog = true
                            }
                            .padding(vertical = 4.dp)
                            .testTag("edit_nickname_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(HeroStart, IosPurple))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initialChar,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextPrimary
                                )
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Spielername ändern",
                                    tint = ElectricViolet,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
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

                    Surface(
                        shape = CircleShape,
                        color = ObsidianCard,
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Abmelden",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 2. iPhone Pro Glossy Glass Hero Card on Pure OLED
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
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
                                    color = Color.White.copy(alpha = 0.16f),
                                    radius = size.width * 0.36f,
                                    center = Offset(size.width * 0.94f, size.height * 0.08f)
                                )
                                drawCircle(
                                    color = SkyCyan.copy(alpha = 0.22f),
                                    radius = size.width * 0.26f,
                                    center = Offset(size.width * 0.06f, size.height * 0.95f)
                                )
                            }
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.28f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                            ) {
                                Text(
                                    text = "NEUE RUNDE STARTEN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }

                            Text(
                                text = "Bingo & Wetten mit deinen Freunden",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                lineHeight = 32.sp
                            )

                            // Two sleek dark-glass iPhone Pro mode buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HeroModeButton(
                                    title = "Bingo",
                                    subtitle = "Direkt eintippen",
                                    icon = Icons.Default.GridOn,
                                    accent = NeonMint,
                                    onClick = onStartQuickBingo,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("start_quick_bingo_card")
                                )
                                HeroModeButton(
                                    title = "Wetten",
                                    subtitle = "Freunde-Markt",
                                    icon = Icons.Default.TrendingUp,
                                    accent = SunsetOrange,
                                    onClick = onStartQuickBets,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("start_quick_bets_card")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    onClick = { showCreateGroupDialog = true },
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.Black.copy(alpha = 0.28f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("create_group_button")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GroupAdd,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Neue Gruppe",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { showJoinDialog = true },
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.Black.copy(alpha = 0.28f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("join_room_fab")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Tag,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Code eingeben",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. "Deine Gruppen" Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Deine Gruppen",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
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
            }

            // 4. Groups List or Empty State
            if (userRooms.isEmpty()) {
                item {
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
                                text = "Erstelle eine Gruppe für deine Freunde — darin könnt ihr beliebig viele Wetten & Bingo-Boards sammeln!",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { showCreateGroupDialog = true },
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

        // iPhone-style Floating OLED Glass Pill Navigation Bar
        FloatingOledNavBar(
            items = navItems,
            selectedIndex = 0,
            onItemSelected = { idx ->
                when (idx) {
                    1 -> onStartQuickBingo()
                    2 -> onStartQuickBets()
                }
            },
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

    // Nickname Dialog
    if (showNicknameDialog) {
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Spielername ändern", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = nicknameInput,
                    onValueChange = { nicknameInput = it },
                    label = { Text("Dein Name im Spiel") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nicknameInput.isNotBlank()) {
                            onUpdateNickname(nicknameInput.trim())
                            showNicknameDialog = false
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Speichern")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNicknameDialog = false }) {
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
            .clip(RoundedCornerShape(24.dp))
            .clickable { onOpenRoom(1) }
            .testTag("room_card_${room.id}"),
        shape = RoundedCornerShape(24.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Group Name + Unmistakable Direct Edit, Share & Delete Buttons!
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
                    Text(
                        text = room.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                            modifier = Modifier.size(20.dp)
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
                            modifier = Modifier.size(20.dp)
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
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Metadata Pills Row (Code tappable to copy!)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onCopyCode,
                    shape = RoundedCornerShape(8.dp),
                    color = ElectricVioletContainer
                ) {
                    Text(
                        text = "#${room.code}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = ElectricViolet,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NeonMintContainer
                ) {
                    Text(
                        text = "${room.gridSize}×${room.gridSize} Bingo",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = NeonMint,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianCardElevated
                ) {
                    Text(
                        text = "${room.memberUids.size} Spieler",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // Direct Quick-Jump Pills (Sleek OLED dark tinted glass!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { onOpenRoom(1) },
                    shape = RoundedCornerShape(14.dp),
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
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SunsetOrange
                        )
                    }
                }

                Surface(
                    onClick = { onOpenRoom(0) },
                    shape = RoundedCornerShape(14.dp),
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
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeonMint
                        )
                    }
                }

                Surface(
                    onClick = { onOpenRoom(2) },
                    shape = RoundedCornerShape(14.dp),
                    color = SolarGoldContainer,
                    border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SolarGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Top",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SolarGold
                        )
                    }
                }
            }
        }
    }
}
