package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.notifications.PartyNotificationManager
import com.example.ui.theme.NeonMint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class AppRoute {
    HOME,
    ROOM
}

@Composable
fun MainAppContent(
    activity: Activity,
    authRepository: AuthRepository,
    partyRepository: PartyRepository,
    aiRepository: AiRepository,
    pendingInviteCode: String? = null,
    onConsumeInviteCode: () -> Unit = {},
    pendingNotificationRoom: Pair<String, Int>? = null,
    onConsumeNotificationRoom: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val prefs = remember { activity.getSharedPreferences("party_bingo_prefs", Context.MODE_PRIVATE) }

    var currentUser by remember { mutableStateOf(authRepository.currentUser) }
    var isAuthLoading by remember { mutableStateOf(false) }
    var isAiLoading by remember { mutableStateOf(false) }
    val busyCellKeys = remember { mutableStateListOf<String>() }

    var route by rememberSaveable { mutableStateOf(AppRoute.HOME) }
    var activeRoomId by rememberSaveable { mutableStateOf<String?>(null) }
    var roomInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var userRooms by remember { mutableStateOf<List<Room>>(emptyList()) }
    var userSavedIdeas by remember { mutableStateOf(UserSavedIdeas()) }
    var currentRoom by remember { mutableStateOf<Room?>(null) }
    var members by remember { mutableStateOf<List<Member>>(emptyList()) }
    var bingoCards by remember { mutableStateOf<List<BingoCard>>(emptyList()) }
    var bets by remember { mutableStateOf<List<Bet>>(emptyList()) }
    var userWagers by remember { mutableStateOf<Map<String, Wager>>(emptyMap()) }
    var allWagersByBet by remember { mutableStateOf<Map<String, List<Wager>>>(emptyMap()) }

    // Keep auth state strictly in sync with FirebaseAuth
    LaunchedEffect(Unit) {
        authRepository.observeAuthState().collectLatest { authUser ->
            currentUser = authUser
            if (authUser == null) {
                activeRoomId = null
                currentRoom = null
                route = AppRoute.HOME
            }
        }
    }

    val user = currentUser
    var customNickname by remember(user?.uid) {
        val saved = user?.uid?.let { prefs.getString("nickname_$it", null) }
        mutableStateOf(saved ?: user?.displayName ?: user?.email?.substringBefore("@") ?: "Freund")
    }
    var defaultGridSize by remember(user?.uid) {
        val saved = user?.uid?.let { prefs.getInt("default_grid_$it", 3) } ?: 3
        mutableIntStateOf(saved.coerceIn(2, 5))
    }

    // Real Android Notification Permission & Preference State
    var hasNotifPermission by remember { mutableStateOf(PartyNotificationManager.hasSystemPermission(activity)) }
    var notificationsEnabled by remember { mutableStateOf(PartyNotificationManager.isEnabledByUser(activity)) }
    var sendTestAfterPermission by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            notificationsEnabled = true
            PartyNotificationManager.setEnabledByUser(activity, true)
            if (sendTestAfterPermission) {
                sendTestAfterPermission = false
                PartyNotificationManager.notifyEvent(
                    context = activity,
                    title = "🎉 Benachrichtigungen aktiv!",
                    body = "Du erhältst ab jetzt echte PartyBingo-Meldungen für Bingos & Wetten.",
                    forceEvenIfDisabledPref = true
                )
            } else {
                Toast.makeText(activity, "Benachrichtigungen aktiviert!", Toast.LENGTH_SHORT).show()
            }
        } else {
            sendTestAfterPermission = false
            Toast.makeText(activity, "Benachrichtigungen in den System-Einstellungen erlaubt machen.", Toast.LENGTH_LONG).show()
        }
    }

    // Ask once cleanly on Android 13+ after login
    LaunchedEffect(user?.uid) {
        if (user != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val alreadyAsked = prefs.getBoolean("asked_notifs_once", false)
            hasNotifPermission = PartyNotificationManager.hasSystemPermission(activity)
            if (!hasNotifPermission && !alreadyAsked) {
                prefs.edit().putBoolean("asked_notifs_once", true).apply()
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Open specific room & tab when tapping a system notification
    LaunchedEffect(user?.uid, pendingNotificationRoom) {
        val target = pendingNotificationRoom
        if (user != null && target != null) {
            onConsumeNotificationRoom()
            activeRoomId = target.first
            roomInitialTab = target.second.coerceIn(0, 2)
            route = AppRoute.ROOM
        }
    }

    // Watch all joined rooms for real system notifications (New Round, Reveal, Live Reactions in other rooms)
    val roomSnapshotsInit = remember(user?.uid) { mutableStateOf(false) }
    val trackedRounds = remember(user?.uid) { mutableStateMapOf<String, Int>() }
    val trackedReveals = remember(user?.uid) { mutableStateMapOf<String, Boolean>() }
    val trackedReactions = remember(user?.uid) { mutableStateMapOf<String, String>() }
    LaunchedEffect(userRooms, user?.uid) {
        val uid = user?.uid ?: return@LaunchedEffect
        if (!roomSnapshotsInit.value) {
            if (userRooms.isNotEmpty()) {
                userRooms.forEach { r ->
                    trackedRounds[r.id] = r.roundNumber
                    trackedReveals[r.id] = r.boardsRevealed
                    trackedReactions[r.id] = r.latestReaction?.nonce ?: ""
                }
                roomSnapshotsInit.value = true
            }
            return@LaunchedEffect
        }
        userRooms.forEach { r ->
            val oldRound = trackedRounds[r.id]
            val oldRev = trackedReveals[r.id]
            val oldRx = trackedReactions[r.id]
            if (oldRound != null && r.roundNumber > oldRound) {
                PartyNotificationManager.notifyEvent(
                    context = activity,
                    title = "🔄 Runde ${r.roundNumber} in ${r.name.ifBlank { "Party-Gruppe" }}",
                    body = "Eine neue Bingo-Runde hat gestartet!",
                    roomId = r.id,
                    roomTab = 0
                )
            }
            if (oldRev == false && r.boardsRevealed) {
                PartyNotificationManager.notifyEvent(
                    context = activity,
                    title = "👀 Boards aufgedeckt!",
                    body = "Alle Bingo-Boards in ${r.name.ifBlank { "Party-Gruppe" }} sind jetzt sichtbar.",
                    roomId = r.id,
                    roomTab = 2
                )
            }
            val rx = r.latestReaction
            if (rx != null && rx.nonce.isNotBlank() && oldRx != null && rx.nonce != oldRx && rx.senderUid != uid) {
                val ageMs = System.currentTimeMillis() - rx.sentAt
                val viewingThisRoom = route == AppRoute.ROOM && activeRoomId == r.id
                if (!viewingThisRoom && (rx.sentAt == 0L || ageMs < 25_000L)) {
                    PartyNotificationManager.notifyEvent(
                        context = activity,
                        title = "${rx.emoji} ${rx.senderName.ifBlank { "Freund" }} in ${r.name.ifBlank { "Party-Gruppe" }}",
                        body = "Hat eine Live-Party-Reaktion geschickt!",
                        roomId = r.id,
                        roomTab = 0
                    )
                }
            }
            trackedRounds[r.id] = r.roundNumber
            trackedReveals[r.id] = r.boardsRevealed
            trackedReactions[r.id] = rx?.nonce ?: ""
        }
    }

    // Watch active room Bingo Cards & Bets for real system notifications (BINGO!, New Bet, Resolved Bet)
    val notifCardLines = remember(activeRoomId) { mutableStateMapOf<String, Int>() }
    val notifCardInit = remember(activeRoomId) { mutableStateOf(false) }
    LaunchedEffect(bingoCards, activeRoomId, user?.uid) {
        val uid = user?.uid ?: return@LaunchedEffect
        val roomVal = currentRoom ?: return@LaunchedEffect
        if (!notifCardInit.value) {
            if (bingoCards.isNotEmpty()) {
                bingoCards.forEach { c -> notifCardLines[c.userId.ifBlank { c.id }] = c.bingoLineCount }
                notifCardInit.value = true
            }
            return@LaunchedEffect
        }
        bingoCards.forEach { c ->
            val cid = c.userId.ifBlank { c.id }
            val old = notifCardLines[cid] ?: 0
            if (c.bingoLineCount > old && cid != uid) {
                PartyNotificationManager.notifyEvent(
                    context = activity,
                    title = "🏆 BINGO in ${roomVal.name.ifBlank { "Party-Gruppe" }}!",
                    body = "${c.userName.ifBlank { "Ein Spieler" }} hat ${c.bingoLineCount}× BINGO geschafft!",
                    roomId = roomVal.id,
                    roomTab = 2
                )
            }
            notifCardLines[cid] = c.bingoLineCount
        }
    }

    val notifBetStatus = remember(activeRoomId) { mutableStateMapOf<String, String>() }
    val notifBetInit = remember(activeRoomId) { mutableStateOf(false) }
    LaunchedEffect(bets, activeRoomId, user?.uid) {
        val uid = user?.uid ?: return@LaunchedEffect
        val roomVal = currentRoom ?: return@LaunchedEffect
        if (!notifBetInit.value) {
            bets.forEach { b -> notifBetStatus[b.id] = b.status }
            notifBetInit.value = true
            return@LaunchedEffect
        }
        bets.forEach { b ->
            val oldStatus = notifBetStatus[b.id]
            if (oldStatus == null && b.createdBy != uid && b.status == "open") {
                PartyNotificationManager.notifyEvent(
                    context = activity,
                    title = "📈 Neue Wette in ${roomVal.name.ifBlank { "Party-Gruppe" }}",
                    body = "${b.createdByName.ifBlank { "Freund" }}: ${b.question}",
                    roomId = roomVal.id,
                    roomTab = 1
                )
            } else if (oldStatus == "open" && b.status == "resolved") {
                val winnerTxt = b.outcomeLabel?.takeIf { it.isNotBlank() } ?: b.outcome.orEmpty()
                PartyNotificationManager.notifyEvent(
                    context = activity,
                    title = "💰 Wette entschieden!",
                    body = "\"${b.question}\" → $winnerTxt",
                    roomId = roomVal.id,
                    roomTab = 1
                )
            }
            notifBetStatus[b.id] = b.status
        }
    }

    // Observe all groups & account-saved ideas for the signed-in user
    LaunchedEffect(user?.uid) {
        val uid = user?.uid
        if (uid != null) {
            launch {
                partyRepository.observeUserRooms(uid).collectLatest { rooms ->
                    userRooms = rooms
                }
            }
            launch {
                partyRepository.observeUserSavedIdeas(uid).collectLatest { ideas ->
                    userSavedIdeas = ideas
                }
            }
        } else {
            userRooms = emptyList()
            userSavedIdeas = UserSavedIdeas()
        }
    }

    // Auto-join group when opened via clickable Group Invite Link (?join=CODE)
    LaunchedEffect(user?.uid, pendingInviteCode) {
        val uid = user?.uid
        val code = pendingInviteCode
        if (uid != null && !code.isNullOrBlank()) {
            onConsumeInviteCode()
            val result = partyRepository.joinRoomByCode(code, uid, customNickname)
            if (result.isSuccess) {
                activeRoomId = result.getOrNull()
                roomInitialTab = 0
                route = AppRoute.ROOM
                Toast.makeText(activity, "Per Link beigetreten (#$code)!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    activity,
                    result.exceptionOrNull()?.message ?: "Gruppe #$code nicht gefunden",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Observe active group, members, bingo cards, and bets + self-heal missing member/card
    LaunchedEffect(activeRoomId, user?.uid) {
        val roomId = activeRoomId
        val uid = user?.uid
        if (roomId != null && uid != null) {
            launch {
                partyRepository.ensureUserInRoom(roomId, uid, customNickname)
            }
            launch {
                partyRepository.observeRoom(roomId).collectLatest { r ->
                    currentRoom = r
                }
            }
            launch {
                partyRepository.observeMembers(roomId).collectLatest { m ->
                    members = m
                }
            }
            launch {
                partyRepository.observeBingoCards(roomId).collectLatest { cards ->
                    bingoCards = cards
                }
            }
            launch {
                partyRepository.observeBets(roomId).collectLatest { b ->
                    bets = b
                }
            }
        } else {
            currentRoom = null
            members = emptyList()
            bingoCards = emptyList()
            bets = emptyList()
            userWagers = emptyMap()
            allWagersByBet = emptyMap()
        }
    }

    // Observe current user's wagers AND all group wagers whenever bet list changes
    val betIdsKey = remember(bets) { bets.map { it.id } }
    LaunchedEffect(activeRoomId, betIdsKey, user?.uid) {
        val roomId = activeRoomId
        val uid = user?.uid
        if (roomId != null && uid != null && betIdsKey.isNotEmpty()) {
            launch {
                partyRepository.observeUserWagersForRoom(roomId, betIdsKey, uid).collectLatest { map ->
                    userWagers = map
                }
            }
            launch {
                partyRepository.observeAllWagersForRoom(roomId, betIdsKey).collectLatest { map ->
                    allWagersByBet = map
                }
            }
        } else {
            userWagers = emptyMap()
            allWagersByBet = emptyMap()
        }
    }

    if (user == null) {
        var authErrorMessage by remember { mutableStateOf<String?>(null) }
        AuthScreen(
            onSignInClicked = {
                coroutineScope.launch {
                    authErrorMessage = null
                    isAuthLoading = true
                    val result = authRepository.signInWithGoogle(activity, activity)
                    isAuthLoading = false
                    if (result.isSuccess) {
                        currentUser = authRepository.currentUser
                    } else {
                        authErrorMessage = result.exceptionOrNull()?.message
                            ?: "Google-Anmeldung abgebrochen oder fehlgeschlagen."
                    }
                }
            },
            onEmailSignIn = { email, password ->
                coroutineScope.launch {
                    authErrorMessage = null
                    isAuthLoading = true
                    val result = authRepository.signInWithEmail(email, password)
                    isAuthLoading = false
                    if (result.isSuccess) {
                        currentUser = authRepository.currentUser
                        Toast.makeText(activity, "Willkommen zurück!", Toast.LENGTH_SHORT).show()
                    } else {
                        authErrorMessage = result.exceptionOrNull()?.message ?: "Anmeldung fehlgeschlagen."
                    }
                }
            },
            onEmailRegister = { email, password, displayName ->
                coroutineScope.launch {
                    authErrorMessage = null
                    isAuthLoading = true
                    val result = authRepository.registerWithEmail(email, password, displayName)
                    isAuthLoading = false
                    if (result.isSuccess) {
                        val registeredUser = authRepository.currentUser
                        val chosenName = result.getOrNull()
                        if (registeredUser != null && !chosenName.isNullOrBlank()) {
                            prefs.edit().putString("nickname_${registeredUser.uid}", chosenName).apply()
                        }
                        currentUser = registeredUser
                        Toast.makeText(activity, "Willkommen, ${chosenName ?: "Freund"}!", Toast.LENGTH_SHORT).show()
                    } else {
                        authErrorMessage = result.exceptionOrNull()?.message ?: "Registrierung fehlgeschlagen."
                    }
                }
            },
            onResetPassword = { email ->
                coroutineScope.launch {
                    authErrorMessage = null
                    isAuthLoading = true
                    val result = authRepository.sendPasswordReset(email)
                    isAuthLoading = false
                    if (result.isSuccess) {
                        Toast.makeText(activity, "Reset-Link an ${email.trim()} gesendet!", Toast.LENGTH_LONG).show()
                    } else {
                        authErrorMessage = result.exceptionOrNull()?.message ?: "Reset-Link konnte nicht gesendet werden."
                    }
                }
            },
            errorMessage = authErrorMessage,
            onClearError = { authErrorMessage = null },
            isLoading = isAuthLoading
        )
    } else {
        when (route) {
            AppRoute.HOME -> {
                LobbyScreen(
                    currentUserId = user.uid,
                    displayName = customNickname,
                    userEmail = user.email ?: "",
                    userRooms = userRooms,
                    savedIdeas = userSavedIdeas,
                    defaultGridSize = defaultGridSize,
                    notificationsEnabled = notificationsEnabled && hasNotifPermission,
                    hasNotificationPermission = hasNotifPermission,
                    onToggleNotifications = { enable ->
                        if (enable) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !PartyNotificationManager.hasSystemPermission(activity)) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                hasNotifPermission = PartyNotificationManager.hasSystemPermission(activity)
                                notificationsEnabled = true
                                PartyNotificationManager.setEnabledByUser(activity, true)
                                Toast.makeText(activity, "Benachrichtigungen aktiviert!", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            notificationsEnabled = false
                            PartyNotificationManager.setEnabledByUser(activity, false)
                            Toast.makeText(activity, "Benachrichtigungen stummgeschaltet.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onTestNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !PartyNotificationManager.hasSystemPermission(activity)) {
                            sendTestAfterPermission = true
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val ok = PartyNotificationManager.notifyEvent(
                                context = activity,
                                title = "🎉 PartyBingo Test-Meldung",
                                body = "Echte System-Benachrichtigungen funktionieren einwandfrei!",
                                forceEvenIfDisabledPref = true
                            )
                            if (!ok) {
                                Toast.makeText(activity, "Bitte Benachrichtigungen in den Android-Einstellungen erlauben.", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onUpdateDefaultGridSize = { sz ->
                        val safe = sz.coerceIn(2, 5)
                        defaultGridSize = safe
                        prefs.edit().putInt("default_grid_${user.uid}", safe).apply()
                        Toast.makeText(activity, "Standard-Bingo: ${safe}×${safe}", Toast.LENGTH_SHORT).show()
                    },
                    onClearAllSavedIdeas = {
                        coroutineScope.launch {
                            partyRepository.clearAllUserSavedIdeas(user.uid)
                            Toast.makeText(activity, "Ideen geleert", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRemoveSavedBingoIdea = { idea ->
                        coroutineScope.launch {
                            partyRepository.removeUserBingoIdea(user.uid, idea)
                        }
                    },
                    onRemoveSavedBetQuestion = { q ->
                        coroutineScope.launch {
                            partyRepository.removeUserBetQuestion(user.uid, q)
                        }
                    },
                    onUpdateNickname = { newName ->
                        customNickname = newName
                        prefs.edit().putString("nickname_${user.uid}", newName).apply()
                        Toast.makeText(activity, "Name gespeichert: $newName", Toast.LENGTH_SHORT).show()
                        coroutineScope.launch {
                            partyRepository.updateMemberDisplayNameAcrossRooms(
                                roomIds = userRooms.map { it.id },
                                userId = user.uid,
                                newName = newName
                            )
                        }
                    },
                    onCreateGroup = { groupName, startingCoins ->
                        coroutineScope.launch {
                            val res = partyRepository.createGroup(
                                groupName = groupName,
                                userId = user.uid,
                                userName = customNickname,
                                startingCoins = startingCoins
                            )
                            res.onSuccess { roomId ->
                                activeRoomId = roomId
                                roomInitialTab = 0
                                route = AppRoute.ROOM
                                Toast.makeText(activity, "Gruppe \"$groupName\" erstellt!", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Erstellen", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onRenameGroup = { roomId, newName ->
                        coroutineScope.launch {
                            val res = partyRepository.renameRoom(roomId, newName)
                            res.onSuccess {
                                Toast.makeText(activity, "Umbenannt in \"$newName\"", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(activity, it.localizedMessage ?: "Umbenennen fehlgeschlagen", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onLeaveGroup = { roomId ->
                        coroutineScope.launch {
                            val res = partyRepository.leaveRoom(roomId, user.uid)
                            res.onSuccess {
                                Toast.makeText(activity, "Gruppe verlassen", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Verlassen", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDeleteGroup = { roomId ->
                        coroutineScope.launch {
                            val res = partyRepository.deleteRoom(roomId)
                            res.onSuccess {
                                Toast.makeText(activity, "Gruppe gelöscht", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Löschen", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onJoinRoom = { code ->
                        coroutineScope.launch {
                            val result = partyRepository.joinRoomByCode(code, user.uid, customNickname)
                            result.onSuccess { roomId ->
                                activeRoomId = roomId
                                roomInitialTab = 0
                                route = AppRoute.ROOM
                            }.onFailure {
                                Toast.makeText(activity, it.localizedMessage ?: "Gruppe nicht gefunden", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onRoomSelected = { room, initialTab ->
                        currentRoom = room
                        activeRoomId = room.id
                        roomInitialTab = initialTab.coerceIn(0, 2)
                        route = AppRoute.ROOM
                    },
                    onSignOut = {
                        coroutineScope.launch {
                            authRepository.signOut()
                            currentUser = null
                            activeRoomId = null
                            currentRoom = null
                            route = AppRoute.HOME
                        }
                    },
                    onDeleteAccount = {
                        coroutineScope.launch {
                            val uid = user.uid
                            val roomIds = userRooms.map { it.id }
                            partyRepository.deleteUserAccountData(uid, roomIds)
                            val delResult = authRepository.deleteCurrentAccount()
                            delResult.onSuccess {
                                prefs.edit()
                                    .remove("nickname_$uid")
                                    .remove("default_grid_$uid")
                                    .apply()
                                currentUser = null
                                activeRoomId = null
                                currentRoom = null
                                route = AppRoute.HOME
                                Toast.makeText(activity, "Account gelöscht.", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(
                                    activity,
                                    err.localizedMessage ?: "Bitte kurz neu anmelden und erneut versuchen.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                )
            }

            AppRoute.ROOM -> {
                val roomVal = currentRoom
                if (activeRoomId == null) {
                    route = AppRoute.HOME
                } else if (roomVal == null) {
                    BackHandler {
                        activeRoomId = null
                        currentRoom = null
                        route = AppRoute.HOME
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ObsidianBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = NeonMint)
                            Text(
                                text = "Gruppe wird geladen...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    RoomDetailScreen(
                        room = roomVal,
                        currentUserId = user.uid,
                        members = members,
                        bingoCards = bingoCards,
                        bets = bets,
                        userWagers = userWagers,
                        allWagersByBet = allWagersByBet,
                        savedIdeas = userSavedIdeas,
                        isAiLoading = isAiLoading,
                        initialTab = roomInitialTab,
                        onBack = {
                            activeRoomId = null
                            currentRoom = null
                            route = AppRoute.HOME
                        },
                        onRenameGroup = { newName ->
                            coroutineScope.launch {
                                val res = partyRepository.renameRoom(roomVal.id, newName)
                                res.onSuccess {
                                    Toast.makeText(activity, "Gespeichert: $newName", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onRefillMyCoins = {
                            coroutineScope.launch {
                                val res = partyRepository.refillMyCoins(roomVal.id, user.uid, 500)
                                res.onSuccess {
                                    Toast.makeText(activity, "+500 Coins aufgeladen!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, "Konnte Coins nicht aufladen", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onRefillAllCoins = {
                            coroutineScope.launch {
                                val res = partyRepository.refillCoinsForAll(roomVal.id, 500)
                                res.onSuccess {
                                    Toast.makeText(activity, "+500 Coins für alle!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, "Konnte Coins nicht aufladen", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onLeaveGroup = {
                            coroutineScope.launch {
                                val res = partyRepository.leaveRoom(roomVal.id, user.uid)
                                res.onSuccess {
                                    activeRoomId = null
                                    currentRoom = null
                                    route = AppRoute.HOME
                                    Toast.makeText(activity, "Gruppe verlassen", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDeleteGroup = {
                            coroutineScope.launch {
                                val res = partyRepository.deleteRoom(roomVal.id)
                                res.onSuccess {
                                    activeRoomId = null
                                    currentRoom = null
                                    route = AppRoute.HOME
                                    Toast.makeText(activity, "Gruppe gelöscht", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onSendReaction = { emoji ->
                            coroutineScope.launch {
                                partyRepository.sendPartyReaction(
                                    roomId = roomVal.id,
                                    emoji = emoji,
                                    userId = user.uid,
                                    userName = customNickname
                                )
                            }
                        },
                        onCellClicked = { cardId, cellIndex, checked ->
                            val cellKey = "${roomVal.id}:$cellIndex"
                            if (cellKey !in busyCellKeys) {
                                busyCellKeys.add(cellKey)
                                coroutineScope.launch {
                                    try {
                                        val res = partyRepository.updateBingoCell(
                                            roomId = roomVal.id,
                                            cardId = cardId,
                                            cellIndex = cellIndex,
                                            checked = checked,
                                            userId = user.uid,
                                            userName = customNickname
                                        )
                                        res.onSuccess { bonusCoins ->
                                            if (bonusCoins > 0) {
                                                Toast.makeText(activity, "BINGO! +$bonusCoins Bonus-Coins!", Toast.LENGTH_SHORT).show()
                                            }
                                        }.onFailure {
                                            Toast.makeText(activity, "Kurz nochmal tippen.", Toast.LENGTH_SHORT).show()
                                        }
                                    } finally {
                                        busyCellKeys.remove(cellKey)
                                    }
                                }
                            }
                        },
                        onEditSingleCell = { cardId, cellIndex, newText ->
                            coroutineScope.launch {
                                val res = partyRepository.updateBingoCellText(
                                    roomId = roomVal.id,
                                    cardId = cardId,
                                    cellIndex = cellIndex,
                                    newText = newText,
                                    fallbackUserName = customNickname,
                                    fallbackGridSize = roomVal.gridSize
                                )
                                res.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Konnte nicht speichern", Toast.LENGTH_SHORT).show()
                                }
                                if (newText.isNotBlank()) {
                                    partyRepository.saveUserBingoIdeas(user.uid, listOf(newText))
                                }
                            }
                        },
                        onResizeBingoGrid = { newSize ->
                            coroutineScope.launch {
                                val res = partyRepository.resizeBingoCard(roomVal.id, user.uid, newSize)
                                res.onSuccess {
                                    Toast.makeText(activity, "Größe: ${newSize}×${newSize}", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onSaveFullCustomCard = { gridSize, prompts, alsoAddToPool ->
                            coroutineScope.launch {
                                val res = partyRepository.saveCustomBingoCard(
                                    roomId = roomVal.id,
                                    userId = user.uid,
                                    userName = customNickname,
                                    gridSize = gridSize,
                                    prompts = prompts,
                                    alsoAddToPool = alsoAddToPool
                                )
                                partyRepository.saveUserBingoIdeas(user.uid, prompts)
                                res.onSuccess {
                                    Toast.makeText(activity, "Board gespeichert!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, "Fehler beim Speichern", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onAddPoolItem = { text ->
                            coroutineScope.launch {
                                partyRepository.addPoolItem(roomVal.id, text)
                                partyRepository.saveUserBingoIdeas(user.uid, listOf(text))
                            }
                        },
                        onRemovePoolItem = { text ->
                            coroutineScope.launch {
                                partyRepository.removePoolItem(roomVal.id, text)
                            }
                        },
                        onShuffleFromPool = {
                            coroutineScope.launch {
                                partyRepository.saveAutoFittedBingoCard(
                                    roomId = roomVal.id,
                                    userId = user.uid,
                                    userName = customNickname,
                                    prompts = roomVal.customPool,
                                    alsoAddToPool = false
                                )
                                Toast.makeText(activity, "Aus Pool gemischt!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onGenerateAiBingo = { count ->
                            coroutineScope.launch {
                                isAiLoading = true
                                val userCard = bingoCards.find { it.userId == user.uid }
                                val gridSize = (userCard?.gridSize ?: roomVal.gridSize).coerceIn(2, 5)
                                val aiResult = aiRepository.generateBingoPrompts(roomVal.topic, count)
                                aiResult.onSuccess { prompts ->
                                    partyRepository.saveCustomBingoCard(
                                        roomId = roomVal.id,
                                        userId = user.uid,
                                        userName = customNickname,
                                        gridSize = gridSize,
                                        prompts = prompts,
                                        alsoAddToPool = true
                                    )
                                    Toast.makeText(activity, "KI-Ideen übernommen!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, "KI-Ideen fehlgeschlagen", Toast.LENGTH_SHORT).show()
                                }
                                isAiLoading = false
                            }
                        },
                        onGenerateAiBets = {
                            coroutineScope.launch {
                                isAiLoading = true
                                val aiResult = aiRepository.generatePredictionBets(roomVal.topic)
                                aiResult.onSuccess { generated ->
                                    for ((q, opts) in generated) {
                                        partyRepository.createBet(
                                            roomId = roomVal.id,
                                            question = q,
                                            category = "KI",
                                            optionLabels = opts,
                                            userId = user.uid,
                                            userName = customNickname
                                        )
                                    }
                                    Toast.makeText(activity, "KI-Wetten erstellt!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, "KI-Wetten fehlgeschlagen", Toast.LENGTH_SHORT).show()
                                }
                                isAiLoading = false
                            }
                        },
                        onCreateCustomBet = { question, category, options, closesAt ->
                            coroutineScope.launch {
                                val res = partyRepository.createBet(
                                    roomId = roomVal.id,
                                    question = question,
                                    category = category,
                                    optionLabels = options,
                                    userId = user.uid,
                                    userName = customNickname,
                                    closesAt = closesAt
                                )
                                partyRepository.saveUserBetQuestions(user.uid, listOf(question))
                                res.onSuccess {
                                    Toast.makeText(activity, "Wette gestartet!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDeleteBet = { betId ->
                            coroutineScope.launch {
                                val res = partyRepository.deleteBet(roomVal.id, betId)
                                res.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Konnte nicht gelöscht werden", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onPlaceWager = { betId, optionId, optionLabel, amount ->
                            coroutineScope.launch {
                                val result = partyRepository.placeWager(
                                    roomId = roomVal.id,
                                    betId = betId,
                                    userId = user.uid,
                                    userName = customNickname,
                                    optionId = optionId,
                                    optionLabel = optionLabel,
                                    amount = amount
                                )
                                result.onSuccess {
                                    Toast.makeText(activity, "$amount Coins auf \"$optionLabel\"!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onResolveBet = { betId, winningOptionId, winningOptionLabel ->
                            coroutineScope.launch {
                                val res = partyRepository.resolveBet(
                                    roomId = roomVal.id,
                                    betId = betId,
                                    winningOptionId = winningOptionId,
                                    winningOptionLabel = winningOptionLabel
                                )
                                res.onSuccess {
                                    Toast.makeText(activity, "Ausgewertet: \"$winningOptionLabel\" gewinnt!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onCancelAndRefundBet = { betId ->
                            coroutineScope.launch {
                                val res = partyRepository.cancelAndRefundBet(roomVal.id, betId)
                                res.onSuccess {
                                    Toast.makeText(activity, "Storniert & Coins erstattet!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onBroadcastRevealBoards = {
                            coroutineScope.launch {
                                partyRepository.setBoardsRevealed(roomVal.id, true)
                            }
                        },
                        onStartNewRound = { mode ->
                            coroutineScope.launch {
                                val res = partyRepository.startNewRound(roomVal.id, mode)
                                res.onSuccess { nextRound ->
                                    Toast.makeText(activity, "Runde $nextRound gestartet!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onLockBingoBoard = {
                            coroutineScope.launch {
                                val res = partyRepository.lockBingoCard(roomVal.id, user.uid)
                                res.onSuccess {
                                    Toast.makeText(activity, "Board abgegeben!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
