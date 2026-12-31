package com.example.ui

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import com.example.ui.theme.NeonMint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class AppRoute {
    LOBBY,
    QUICK_BINGO,
    QUICK_BETS,
    ROOM
}

@Composable
fun MainAppContent(
    activity: Activity,
    authRepository: AuthRepository,
    partyRepository: PartyRepository,
    aiRepository: AiRepository,
    pendingInviteCode: String? = null,
    onConsumeInviteCode: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val prefs = remember { activity.getSharedPreferences("party_bingo_prefs", Context.MODE_PRIVATE) }

    var currentUser by remember { mutableStateOf(authRepository.currentUser) }
    var isAuthLoading by remember { mutableStateOf(false) }
    var isAiLoading by remember { mutableStateOf(false) }
    var isCreatingRoom by remember { mutableStateOf(false) }
    val busyCellKeys = remember { mutableStateListOf<String>() }

    var route by rememberSaveable { mutableStateOf(AppRoute.LOBBY) }
    var activeRoomId by rememberSaveable { mutableStateOf<String?>(null) }
    var preselectedQuickBetGroupId by rememberSaveable { mutableStateOf<String?>(null) }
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
                route = AppRoute.LOBBY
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
                Toast.makeText(activity, "Per Einladungs-Link beigetreten (#$code)!", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(activity, "Account erstellt! Willkommen, ${chosenName ?: "Freund"}!", Toast.LENGTH_SHORT).show()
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
            AppRoute.LOBBY -> {
                LobbyScreen(
                    currentUserId = user.uid,
                    displayName = customNickname,
                    userEmail = user.email ?: "",
                    userRooms = userRooms,
                    savedIdeas = userSavedIdeas,
                    defaultGridSize = defaultGridSize,
                    onUpdateDefaultGridSize = { sz ->
                        val safe = sz.coerceIn(2, 5)
                        defaultGridSize = safe
                        prefs.edit().putInt("default_grid_${user.uid}", safe).apply()
                        Toast.makeText(activity, "Standard-Bingo auf ${safe}×${safe} gesetzt", Toast.LENGTH_SHORT).show()
                    },
                    onClearAllSavedIdeas = {
                        coroutineScope.launch {
                            partyRepository.clearAllUserSavedIdeas(user.uid)
                            Toast.makeText(activity, "Gespeicherte Ideen gelöscht", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(activity, "Spielername gespeichert: $newName", Toast.LENGTH_SHORT).show()
                        coroutineScope.launch {
                            partyRepository.updateMemberDisplayNameAcrossRooms(
                                roomIds = userRooms.map { it.id },
                                userId = user.uid,
                                newName = newName
                            )
                        }
                    },
                    onStartQuickBingo = {
                        route = AppRoute.QUICK_BINGO
                    },
                    onStartQuickBets = {
                        preselectedQuickBetGroupId = null
                        route = AppRoute.QUICK_BETS
                    },
                    onCreateGroup = { groupName, startingCoins ->
                        coroutineScope.launch {
                            isCreatingRoom = true
                            val res = partyRepository.createGroup(
                                groupName = groupName,
                                userId = user.uid,
                                userName = customNickname,
                                startingCoins = startingCoins
                            )
                            isCreatingRoom = false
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
                                Toast.makeText(activity, "Gruppe umbenannt in \"$newName\"", Toast.LENGTH_SHORT).show()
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
                        roomInitialTab = initialTab
                        route = AppRoute.ROOM
                    },
                    onSignOut = {
                        coroutineScope.launch {
                            authRepository.signOut()
                            currentUser = null
                            activeRoomId = null
                            currentRoom = null
                            route = AppRoute.LOBBY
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
                                route = AppRoute.LOBBY
                                Toast.makeText(activity, "Dein Account wurde dauerhaft gelöscht.", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(
                                    activity,
                                    err.localizedMessage ?: "Account konnte nicht gelöscht werden. Bitte kurz neu anmelden.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                )
            }

            AppRoute.QUICK_BINGO -> {
                QuickBingoSetupScreen(
                    existingGroups = userRooms,
                    savedBingoIdeas = userSavedIdeas.savedBingoItems,
                    isCreating = isCreatingRoom,
                    isAiLoading = isAiLoading,
                    onBack = { route = AppRoute.LOBBY },
                    onRequestAiIdeas = { topic, onIdeasReady ->
                        coroutineScope.launch {
                            isAiLoading = true
                            val result = aiRepository.generateBingoPrompts(topic, 9)
                            result.onSuccess { ideas ->
                                onIdeasReady(ideas)
                            }.onFailure {
                                Toast.makeText(activity, "KI-Ideen konnten nicht geladen werden", Toast.LENGTH_SHORT).show()
                            }
                            isAiLoading = false
                        }
                    },
                    onFinishAndStart = { targetGroupId, newGroupName, items, preferredGridSize ->
                        coroutineScope.launch {
                            isCreatingRoom = true
                            partyRepository.saveUserBingoIdeas(user.uid, items)
                            if (targetGroupId != null) {
                                val res = partyRepository.saveAutoFittedBingoCard(
                                    roomId = targetGroupId,
                                    userId = user.uid,
                                    userName = customNickname,
                                    prompts = items,
                                    alsoAddToPool = true,
                                    preferredGridSize = preferredGridSize
                                )
                                isCreatingRoom = false
                                res.onSuccess {
                                    activeRoomId = targetGroupId
                                    roomInitialTab = 1
                                    route = AppRoute.ROOM
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Speichern", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                val res = partyRepository.createQuickBingoRoom(
                                    roomName = newGroupName,
                                    items = items,
                                    userId = user.uid,
                                    userName = customNickname,
                                    preferredGridSize = preferredGridSize
                                )
                                isCreatingRoom = false
                                res.onSuccess { roomId ->
                                    activeRoomId = roomId
                                    roomInitialTab = 1
                                    route = AppRoute.ROOM
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Starten", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                )
            }

            AppRoute.QUICK_BETS -> {
                QuickBetsSetupScreen(
                    existingGroups = userRooms,
                    savedBetQuestions = userSavedIdeas.savedBetQuestions,
                    preselectedGroupId = preselectedQuickBetGroupId,
                    isCreating = isCreatingRoom,
                    isAiLoading = isAiLoading,
                    onBack = {
                        if (preselectedQuickBetGroupId != null && activeRoomId == preselectedQuickBetGroupId) {
                            preselectedQuickBetGroupId = null
                            route = AppRoute.ROOM
                        } else {
                            preselectedQuickBetGroupId = null
                            route = AppRoute.LOBBY
                        }
                    },
                    onRequestAiBets = { topic, onBetsReady ->
                        coroutineScope.launch {
                            isAiLoading = true
                            val result = aiRepository.generatePredictionBets(topic)
                            result.onSuccess { generated ->
                                onBetsReady(
                                    generated.map { (q, opts) ->
                                        DraftBet(question = q, category = "KI-Idee", options = opts)
                                    }
                                )
                            }.onFailure {
                                Toast.makeText(activity, "KI-Wetten konnten nicht geladen werden", Toast.LENGTH_SHORT).show()
                            }
                            isAiLoading = false
                        }
                    },
                    onFinishAndStart = { targetGroupId, newGroupName, draftBets ->
                        coroutineScope.launch {
                            isCreatingRoom = true
                            preselectedQuickBetGroupId = null
                            partyRepository.saveUserBetQuestions(user.uid, draftBets.map { it.question })
                            if (targetGroupId != null) {
                                val res = partyRepository.addDraftBetsToRoom(
                                    roomId = targetGroupId,
                                    draftBets = draftBets,
                                    userId = user.uid,
                                    userName = customNickname
                                )
                                isCreatingRoom = false
                                res.onSuccess {
                                    activeRoomId = targetGroupId
                                    roomInitialTab = 2
                                    route = AppRoute.ROOM
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Hinzufügen", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                val res = partyRepository.createQuickBetsRoom(
                                    roomName = newGroupName,
                                    draftBets = draftBets,
                                    userId = user.uid,
                                    userName = customNickname
                                )
                                isCreatingRoom = false
                                res.onSuccess { roomId ->
                                    activeRoomId = roomId
                                    roomInitialTab = 2
                                    route = AppRoute.ROOM
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Starten", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                )
            }

            AppRoute.ROOM -> {
                val roomVal = currentRoom
                if (activeRoomId == null) {
                    route = AppRoute.LOBBY
                } else if (roomVal == null) {
                    BackHandler {
                        activeRoomId = null
                        currentRoom = null
                        route = AppRoute.LOBBY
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
                            route = AppRoute.LOBBY
                        },
                        onRenameGroup = { newName ->
                            coroutineScope.launch {
                                val res = partyRepository.renameRoom(roomVal.id, newName)
                                res.onSuccess {
                                    Toast.makeText(activity, "Gruppenname gespeichert: $newName", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Umbenennen", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onRefillMyCoins = {
                            coroutineScope.launch {
                                val res = partyRepository.refillMyCoins(roomVal.id, user.uid, 500)
                                res.onSuccess {
                                    Toast.makeText(activity, "+500 Bonus-Coins aufgeladen!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, "Konnte Coins nicht aufladen", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onRefillAllCoins = {
                            coroutineScope.launch {
                                val res = partyRepository.refillCoinsForAll(roomVal.id, 500)
                                res.onSuccess {
                                    Toast.makeText(activity, "+500 Bonus-Coins für alle Spieler!", Toast.LENGTH_SHORT).show()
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
                                    route = AppRoute.LOBBY
                                    Toast.makeText(activity, "Gruppe verlassen", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Verlassen", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDeleteGroup = {
                            coroutineScope.launch {
                                val res = partyRepository.deleteRoom(roomVal.id)
                                res.onSuccess {
                                    activeRoomId = null
                                    currentRoom = null
                                    route = AppRoute.LOBBY
                                    Toast.makeText(activity, "Gruppe gelöscht", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Löschen", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onOpenQuickBetsForThisGroup = {
                            preselectedQuickBetGroupId = roomVal.id
                            route = AppRoute.QUICK_BETS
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
                                                Toast.makeText(activity, "BINGO! +$bonusCoins Bonus-Coins erhalten!", Toast.LENGTH_SHORT).show()
                                            }
                                        }.onFailure {
                                            Toast.makeText(activity, "Feld konnte kurz nicht gespeichert werden – bitte nochmal tippen.", Toast.LENGTH_SHORT).show()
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
                                    Toast.makeText(activity, it.localizedMessage ?: "Feld konnte nicht gespeichert werden", Toast.LENGTH_SHORT).show()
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
                                    Toast.makeText(activity, "Bingo-Größe auf ${newSize}×${newSize} geändert!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Größe konnte nicht geändert werden", Toast.LENGTH_SHORT).show()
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
                                    Toast.makeText(activity, "Eigenes Bingo-Board gespeichert!", Toast.LENGTH_SHORT).show()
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
                                Toast.makeText(activity, "Board passend aus dem Pool gemischt!", Toast.LENGTH_SHORT).show()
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
                                    Toast.makeText(activity, "KI-Ideen übernommen & im Pool gespeichert!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, "KI-Generierung fehlgeschlagen", Toast.LENGTH_SHORT).show()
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
                                            category = "KI-Idee",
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
                        onCreateCustomBet = { question, category, options ->
                            coroutineScope.launch {
                                val res = partyRepository.createBet(
                                    roomId = roomVal.id,
                                    question = question,
                                    category = category,
                                    optionLabels = options,
                                    userId = user.uid,
                                    userName = customNickname
                                )
                                partyRepository.saveUserBetQuestions(user.uid, listOf(question))
                                res.onSuccess {
                                    Toast.makeText(activity, "Eigene Wette gestartet!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Erstellen", Toast.LENGTH_SHORT).show()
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
                                    Toast.makeText(activity, "$amount Coins auf \"$optionLabel\" gesetzt!", Toast.LENGTH_SHORT).show()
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
                                    Toast.makeText(activity, "Ausgewertet: \"$winningOptionLabel\" gewinnt! Gewinne ausgezahlt.", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Auswerten", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onCancelAndRefundBet = { betId ->
                            coroutineScope.launch {
                                val res = partyRepository.cancelAndRefundBet(roomVal.id, betId)
                                res.onSuccess {
                                    Toast.makeText(activity, "Wette storniert – alle Einsätze zurückerstattet!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Fehler beim Stornieren", Toast.LENGTH_SHORT).show()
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
                                    Toast.makeText(activity, it.localizedMessage ?: "Konnte neue Runde nicht starten", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onLockBingoBoard = {
                            coroutineScope.launch {
                                val res = partyRepository.lockBingoCard(roomVal.id, user.uid)
                                res.onSuccess {
                                    Toast.makeText(activity, "Board abgegeben!", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(activity, it.localizedMessage ?: "Konnte Board nicht sperren", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
