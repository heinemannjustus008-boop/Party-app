package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt
import kotlin.math.sqrt

class PartyRepository(context: Context) {
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.getString(com.example.R.string.firestore_database_id)
    )

    private val roomsCollection = db.collection("rooms")
    private val usersCollection = db.collection("users")

    fun observeUserSavedIdeas(userId: String): Flow<UserSavedIdeas> = callbackFlow {
        if (userId.isBlank()) {
            trySend(UserSavedIdeas())
            close()
            return@callbackFlow
        }
        val listener = usersCollection.document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("PartyRepository", "Failed to observe user saved ideas", error)
                    trySend(UserSavedIdeas(id = userId))
                    return@addSnapshotListener
                }
                val ideas = snapshot?.toObject(UserSavedIdeas::class.java)?.copy(id = snapshot.id)
                    ?: UserSavedIdeas(id = userId)
                trySend(ideas)
            }
        awaitClose { listener.remove() }
    }

    suspend fun saveUserBingoIdeas(userId: String, items: List<String>) {
        if (userId.isBlank()) return
        val cleaned = items.map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("⭐") }
            .distinct()
        if (cleaned.isEmpty()) return
        try {
            usersCollection.document(userId)
                .set(
                    mapOf("savedBingoItems" to FieldValue.arrayUnion(*cleaned.toTypedArray())),
                    SetOptions.merge()
                )
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PartyRepository", "Could not save user bingo ideas", e)
        }
    }

    suspend fun removeUserBingoIdea(userId: String, item: String) {
        if (userId.isBlank() || item.isBlank()) return
        try {
            usersCollection.document(userId)
                .set(mapOf("savedBingoItems" to FieldValue.arrayRemove(item)), SetOptions.merge())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PartyRepository", "Could not remove user bingo idea", e)
        }
    }

    suspend fun saveUserBetQuestions(userId: String, questions: List<String>) {
        if (userId.isBlank()) return
        val cleaned = questions.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleaned.isEmpty()) return
        try {
            usersCollection.document(userId)
                .set(
                    mapOf("savedBetQuestions" to FieldValue.arrayUnion(*cleaned.toTypedArray())),
                    SetOptions.merge()
                )
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PartyRepository", "Could not save user bet questions", e)
        }
    }

    suspend fun removeUserBetQuestion(userId: String, question: String) {
        if (userId.isBlank() || question.isBlank()) return
        try {
            usersCollection.document(userId)
                .set(mapOf("savedBetQuestions" to FieldValue.arrayRemove(question)), SetOptions.merge())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PartyRepository", "Could not remove user bet question", e)
        }
    }

    suspend fun clearAllUserSavedIdeas(userId: String) {
        if (userId.isBlank()) return
        try {
            usersCollection.document(userId)
                .set(
                    mapOf(
                        "savedBingoItems" to emptyList<String>(),
                        "savedBetQuestions" to emptyList<String>()
                    ),
                    SetOptions.merge()
                )
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PartyRepository", "Could not clear user saved ideas", e)
        }
    }

    suspend fun deleteUserAccountData(userId: String, roomIds: List<String>) {
        if (userId.isBlank()) return
        roomIds.forEach { roomId ->
            runCatching { leaveRoom(roomId, userId) }
        }
        runCatching {
            usersCollection.document(userId).delete().await()
        }
    }

    fun observeUserRooms(userId: String): Flow<List<Room>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = roomsCollection
            .whereArrayContains("memberUids", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("PartyRepository", "Transient error observing user rooms", error)
                    return@addSnapshotListener
                }
                val rooms = snapshot?.documents?.mapNotNull {
                    it.toObject(Room::class.java)?.copy(id = it.id)
                }?.sortedByDescending { it.createdAt?.time ?: 0L } ?: emptyList()
                trySend(rooms)
            }
        awaitClose { listener.remove() }
    }

    suspend fun createQuickBingoRoom(
        roomName: String,
        items: List<String>,
        userId: String,
        userName: String,
        startingCoins: Int = 1000,
        preferredGridSize: Int? = null
    ): Result<String> {
        return try {
            val cleanedPool = items.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val fitted = SmartBoardBuilder.buildAutoFittedBoard(cleanedPool, preferredGridSize)
            val code = (100000..999999).random().toString()
            val finalName = roomName.trim().ifBlank { "Bingo-Runde" }

            val roomMap = mapOf(
                "name" to finalName,
                "topic" to finalName,
                "code" to code,
                "createdBy" to userId,
                "memberUids" to listOf(userId),
                "gridSize" to fitted.gridSize,
                "startingCoins" to startingCoins,
                "customPool" to cleanedPool,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val docRef = roomsCollection.add(roomMap).await()
            val roomId = docRef.id

            ensureMemberExists(roomId, userId, userName, startingCoins)

            val lineCount = countBingoLines(fitted.cells, fitted.gridSize)
            val card = BingoCard(
                roomId = roomId,
                userId = userId,
                userName = userName,
                gridSize = fitted.gridSize,
                cells = fitted.cells,
                hasBingo = lineCount > 0,
                bingoLineCount = lineCount
            )
            roomsCollection.document(roomId)
                .collection("bingo_cards")
                .document(userId)
                .set(card)
                .await()

            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to create quick bingo room", e)
            Result.failure(e)
        }
    }

    suspend fun createQuickBetsRoom(
        roomName: String,
        draftBets: List<DraftBet>,
        userId: String,
        userName: String,
        startingCoins: Int = 1000
    ): Result<String> {
        return try {
            val code = (100000..999999).random().toString()
            val finalName = roomName.trim().ifBlank { "Wett-Runde" }

            val roomMap = mapOf(
                "name" to finalName,
                "topic" to finalName,
                "code" to code,
                "createdBy" to userId,
                "memberUids" to listOf(userId),
                "gridSize" to 3,
                "startingCoins" to startingCoins,
                "customPool" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            val docRef = roomsCollection.add(roomMap).await()
            val roomId = docRef.id

            ensureMemberExists(roomId, userId, userName, startingCoins)
            createInitialBingoCard(roomId, userId, userName, 3, emptyList())

            for (draft in draftBets) {
                createBet(
                    roomId = roomId,
                    question = draft.question,
                    category = draft.category,
                    optionLabels = draft.options,
                    userId = userId,
                    userName = userName
                )
            }

            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to create quick bets room", e)
            Result.failure(e)
        }
    }

    suspend fun createGroup(
        groupName: String,
        userId: String,
        userName: String,
        startingCoins: Int = 1000
    ): Result<String> {
        return try {
            val code = (100000..999999).random().toString()
            val finalName = groupName.trim().ifBlank { "Freundesgruppe" }
            val safeCoins = startingCoins.coerceIn(100, 100_000)

            val roomMap = mapOf(
                "name" to finalName,
                "topic" to finalName,
                "code" to code,
                "createdBy" to userId,
                "memberUids" to listOf(userId),
                "gridSize" to 3,
                "startingCoins" to safeCoins,
                "customPool" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            val docRef = roomsCollection.add(roomMap).await()
            val roomId = docRef.id

            ensureMemberExists(roomId, userId, userName, safeCoins)
            createInitialBingoCard(roomId, userId, userName, 3, emptyList())

            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to create group", e)
            Result.failure(e)
        }
    }

    suspend fun addDraftBetsToRoom(
        roomId: String,
        draftBets: List<DraftBet>,
        userId: String,
        userName: String
    ): Result<Unit> {
        return try {
            for (draft in draftBets) {
                createBet(
                    roomId = roomId,
                    question = draft.question,
                    category = draft.category,
                    optionLabels = draft.options,
                    userId = userId,
                    userName = userName
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to add draft bets to room", e)
            Result.failure(e)
        }
    }

    suspend fun renameRoom(roomId: String, newName: String): Result<Unit> {
        val cleaned = newName.trim()
        if (cleaned.isBlank()) return Result.failure(Exception("Gruppenname darf nicht leer sein."))
        return try {
            roomsCollection.document(roomId)
                .update(mapOf("name" to cleaned, "topic" to cleaned))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to rename room", e)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomId: String, userId: String): Result<Unit> {
        return try {
            roomsCollection.document(roomId)
                .update("memberUids", FieldValue.arrayRemove(userId))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to leave room", e)
            Result.failure(e)
        }
    }

    suspend fun deleteRoom(roomId: String): Result<Unit> {
        return try {
            roomsCollection.document(roomId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to delete room", e)
            Result.failure(e)
        }
    }

    suspend fun refillMyCoins(roomId: String, userId: String, bonusAmount: Int = 500): Result<Unit> {
        return try {
            val memberRef = roomsCollection.document(roomId).collection("members").document(userId)
            db.runTransaction { tx ->
                val snap = tx.get(memberRef)
                if (snap.exists()) {
                    val current = snap.getLong("coins")?.toInt() ?: 0
                    tx.update(memberRef, "coins", current + bonusAmount)
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to refill coins", e)
            Result.failure(e)
        }
    }

    suspend fun refillCoinsForAll(roomId: String, bonusAmount: Int = 500): Result<Unit> {
        return try {
            val membersSnap = roomsCollection.document(roomId).collection("members").get().await()
            val batch = db.batch()
            for (doc in membersSnap.documents) {
                val current = doc.getLong("coins")?.toInt() ?: 0
                batch.update(doc.reference, "coins", current + bonusAmount)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to refill coins for all", e)
            Result.failure(e)
        }
    }

    suspend fun updateMemberDisplayNameAcrossRooms(roomIds: List<String>, userId: String, newName: String) {
        val cleaned = newName.trim()
        if (cleaned.isBlank()) return
        for (roomId in roomIds) {
            try {
                val memberRef = roomsCollection.document(roomId).collection("members").document(userId)
                if (memberRef.get().await().exists()) {
                    memberRef.update("name", cleaned).await()
                }
                val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(userId)
                if (cardRef.get().await().exists()) {
                    cardRef.update("userName", cleaned).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PartyRepository", "Could not sync nickname in room $roomId", e)
            }
        }
    }

    suspend fun setBoardsRevealed(roomId: String, revealed: Boolean): Result<Unit> {
        return try {
            roomsCollection.document(roomId)
                .update("boardsRevealed", revealed)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to toggle boardsRevealed", e)
            Result.failure(e)
        }
    }

    suspend fun sendPartyReaction(
        roomId: String,
        emoji: String,
        userId: String,
        userName: String
    ): Result<Unit> {
        val cleanEmoji = emoji.trim()
        if (roomId.isBlank() || cleanEmoji.isBlank()) return Result.success(Unit)
        return try {
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "emoji" to cleanEmoji,
                "senderUid" to userId,
                "senderName" to userName.ifBlank { "Spieler" },
                "nonce" to "${now}_${(1000..9999).random()}",
                "sentAt" to now
            )
            roomsCollection.document(roomId)
                .update("latestReaction", payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PartyRepository", "Failed to send live reaction", e)
            Result.failure(e)
        }
    }

    suspend fun startNewRound(roomId: String, mode: NewRoundMode): Result<Int> {
        return try {
            val roomRef = roomsCollection.document(roomId)
            val roomSnap = roomRef.get().await()
            val room = roomSnap.toObject(Room::class.java) ?: return Result.failure(Exception("Gruppe nicht gefunden"))
            val nextRound = room.roundNumber.coerceAtLeast(1) + 1
            val pool = room.customPool
            val defaultGrid = room.gridSize.coerceIn(2, 5)

            val cardsSnap = roomRef.collection("bingo_cards").get().await()
            val membersSnap = roomRef.collection("members").get().await()

            // Archive completed round winner(s) into room.roundHistory before resetting
            val existingCards = cardsSnap.documents.mapNotNull { it.toObject(BingoCard::class.java) }
            val rankedCards = existingCards.sortedWith(
                compareByDescending<BingoCard> { it.bingoLineCount }
                    .thenByDescending { c -> c.cells.count { it.checked } }
            )
            val topCard = rankedCards.firstOrNull()
            val topBingos = topCard?.bingoLineCount ?: 0
            val winnerUids = if (topBingos > 0) {
                rankedCards.filter { it.bingoLineCount == topBingos }.map { it.userId.ifBlank { it.id } }.toSet()
            } else emptySet()

            val updatedHistory = room.roundHistory.toMutableList()
            if (topCard != null && (topBingos > 0 || topCard.cells.any { it.checked })) {
                val winnerNames = if (winnerUids.size > 1) {
                    rankedCards.filter { it.userId.ifBlank { it.id } in winnerUids }
                        .joinToString(" & ") { it.userName.ifBlank { "Spieler" } }
                } else {
                    topCard.userName.ifBlank { "Spieler" }
                }
                val topStandings = rankedCards.take(3).map { c ->
                    val name = c.userName.ifBlank { "Spieler" }
                    if (c.bingoLineCount > 0) "$name (${c.bingoLineCount}× Bingo)"
                    else "$name (${c.cells.count { it.checked }} Felder)"
                }
                updatedHistory.add(
                    0,
                    RoundHistoryEntry(
                        roundNumber = room.roundNumber.coerceAtLeast(1),
                        winnerUid = topCard.userId.ifBlank { topCard.id },
                        winnerName = winnerNames,
                        winnerBingos = topBingos,
                        endedAt = System.currentTimeMillis(),
                        standings = topStandings
                    )
                )
            }
            val trimmedHistory = updatedHistory.take(25)

            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "roundNumber" to nextRound,
                    "boardsRevealed" to false,
                    "roundHistory" to trimmedHistory
                )
            )

            for (cardDoc in cardsSnap.documents) {
                val existing = cardDoc.toObject(BingoCard::class.java) ?: continue
                val newCard = when (mode) {
                    NewRoundMode.SHUFFLE_POOL, NewRoundMode.FULL_RESET_COINS -> {
                        if (pool.isNotEmpty()) {
                            val fitted = SmartBoardBuilder.buildAutoFittedBoard(pool)
                            existing.copy(
                                gridSize = fitted.gridSize,
                                cells = fitted.cells,
                                hasBingo = false,
                                bingoLineCount = 0,
                                locked = false
                            )
                        } else {
                            // Uncheck all cells cleanly so everyone can replay or edit
                            val resetCells = existing.cells.map { c ->
                                c.copy(
                                    checked = c.text == "⭐ Freifeld",
                                    checkedByUid = null,
                                    checkedByName = null
                                )
                            }
                            existing.copy(
                                cells = resetCells,
                                hasBingo = false,
                                bingoLineCount = 0,
                                locked = false
                            )
                        }
                    }
                    NewRoundMode.FRESH_EMPTY -> {
                        val totalCells = defaultGrid * defaultGrid
                        val emptyCells = (0 until totalCells).map { idx ->
                            BingoCell(id = "cell_$idx", text = "", checked = false)
                        }
                        existing.copy(
                            gridSize = defaultGrid,
                            cells = emptyCells,
                            hasBingo = false,
                            bingoLineCount = 0,
                            locked = false
                        )
                    }
                }
                batch.set(cardDoc.reference, newCard)
            }

            for (memberDoc in membersSnap.documents) {
                val mUid = memberDoc.getString("uid")?.ifBlank { memberDoc.id } ?: memberDoc.id
                val prevRoundWins = memberDoc.getLong("roundWins")?.toInt() ?: 0
                val nextRoundWins = if (mUid in winnerUids) prevRoundWins + 1 else prevRoundWins
                val prevTotalBingos = memberDoc.getLong("totalBingos")?.toInt() ?: 0
                val curBingos = memberDoc.getLong("bingos")?.toInt() ?: 0
                val ensuredTotalBingos = maxOf(prevTotalBingos, curBingos)

                if (mode == NewRoundMode.FULL_RESET_COINS) {
                    batch.update(
                        memberDoc.reference,
                        mapOf(
                            "bingos" to 0,
                            "roundWins" to nextRoundWins,
                            "totalBingos" to ensuredTotalBingos,
                            "coins" to room.startingCoins.coerceIn(100, 100_000)
                        )
                    )
                } else {
                    batch.update(
                        memberDoc.reference,
                        mapOf(
                            "bingos" to 0,
                            "roundWins" to nextRoundWins,
                            "totalBingos" to ensuredTotalBingos
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(nextRound)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to start new round", e)
            Result.failure(e)
        }
    }

    private suspend fun ensureMemberExists(
        roomId: String,
        userId: String,
        userName: String,
        startingCoins: Int
    ) {
        val memberRef = roomsCollection.document(roomId).collection("members").document(userId)
        val snapshot = memberRef.get().await()
        if (!snapshot.exists()) {
            val member = Member(
                id = userId,
                uid = userId,
                name = userName,
                coins = startingCoins,
                wins = 0,
                bingos = 0
            )
            memberRef.set(member).await()
        }
    }

    private suspend fun createInitialBingoCard(
        roomId: String,
        userId: String,
        userName: String,
        gridSize: Int,
        pool: List<String>
    ) {
        val fitted = if (pool.isNotEmpty()) {
            SmartBoardBuilder.buildAutoFittedBoard(pool)
        } else {
            val safeGrid = gridSize.coerceIn(2, 5)
            val totalCells = safeGrid * safeGrid
            AutoFitBoard(
                gridSize = safeGrid,
                cells = (0 until totalCells).map { idx -> BingoCell(id = "cell_$idx", text = "", checked = false) },
                summaryLabel = ""
            )
        }

        val card = BingoCard(
            roomId = roomId,
            userId = userId,
            userName = userName,
            gridSize = fitted.gridSize,
            cells = fitted.cells,
            hasBingo = false,
            bingoLineCount = 0
        )

        roomsCollection.document(roomId)
            .collection("bingo_cards")
            .document(userId)
            .set(card)
            .await()
    }

    suspend fun ensureUserInRoom(roomId: String, userId: String, userName: String) {
        if (roomId.isBlank() || userId.isBlank()) return
        try {
            val roomSnap = roomsCollection.document(roomId).get().await()
            if (!roomSnap.exists()) return
            val room = roomSnap.toObject(Room::class.java) ?: return
            val gridSize = room.gridSize.coerceIn(2, 5)
            val startingCoins = room.startingCoins.coerceIn(100, 100_000)
            ensureMemberExists(roomId, userId, userName, startingCoins)
            val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(userId)
            if (!cardRef.get().await().exists()) {
                createInitialBingoCard(roomId, userId, userName, gridSize, room.customPool)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PartyRepository", "Could not self-heal user in room $roomId", e)
        }
    }

    suspend fun joinRoomByCode(code: String, userId: String, userName: String): Result<String> {
        return try {
            val cleanCode = code.trim().removePrefix("#").uppercase()
            if (cleanCode.isBlank()) {
                return Result.failure(Exception("Bitte Gruppen-Code eingeben."))
            }
            val querySnapshot = roomsCollection.whereEqualTo("code", cleanCode).get().await()
            if (querySnapshot.isEmpty) {
                return Result.failure(Exception("Raum mit Code #$cleanCode nicht gefunden."))
            }
            val roomDoc = querySnapshot.documents[0]
            val roomId = roomDoc.id
            val room = roomDoc.toObject(Room::class.java)
            val gridSize = (room?.gridSize ?: 3).coerceIn(2, 5)
            val startingCoins = (room?.startingCoins ?: 1000).coerceIn(100, 100_000)
            val customPool = room?.customPool ?: emptyList()

            roomsCollection.document(roomId)
                .update("memberUids", FieldValue.arrayUnion(userId))
                .await()

            ensureMemberExists(roomId, userId, userName, startingCoins)

            val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(userId)
            val cardSnapshot = cardRef.get().await()
            if (!cardSnapshot.exists()) {
                createInitialBingoCard(roomId, userId, userName, gridSize, customPool)
            }

            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to join room", e)
            Result.failure(e)
        }
    }

    fun observeRoom(roomId: String): Flow<Room?> = callbackFlow {
        val listener = roomsCollection.document(roomId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w("PartyRepository", "Transient error observing room $roomId", error)
                return@addSnapshotListener
            }
            if (snapshot != null && !snapshot.exists() && snapshot.metadata.isFromCache) {
                return@addSnapshotListener
            }
            val room = snapshot?.toObject(Room::class.java)?.copy(id = snapshot.id)
            trySend(room)
        }
        awaitClose { listener.remove() }
    }

    fun observeMembers(roomId: String): Flow<List<Member>> = callbackFlow {
        val listener = roomsCollection.document(roomId).collection("members")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("PartyRepository", "Transient error observing members", error)
                    return@addSnapshotListener
                }
                val members = snapshot?.documents?.mapNotNull {
                    it.toObject(Member::class.java)?.copy(id = it.id)
                }?.sortedByDescending { it.coins } ?: emptyList()
                trySend(members)
            }
        awaitClose { listener.remove() }
    }

    fun observeBingoCards(roomId: String): Flow<List<BingoCard>> = callbackFlow {
        val listener = roomsCollection.document(roomId).collection("bingo_cards")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("PartyRepository", "Transient error observing bingo cards", error)
                    return@addSnapshotListener
                }
                val cards = snapshot?.documents?.mapNotNull {
                    it.toObject(BingoCard::class.java)?.copy(id = it.id)
                } ?: emptyList()
                trySend(cards)
            }
        awaitClose { listener.remove() }
    }

    suspend fun addPoolItem(roomId: String, text: String): Result<Unit> {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return Result.failure(Exception("Text darf nicht leer sein."))
        return try {
            roomsCollection.document(roomId)
                .update("customPool", FieldValue.arrayUnion(trimmed))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to add pool item", e)
            Result.failure(e)
        }
    }

    suspend fun addPoolItems(roomId: String, items: List<String>): Result<Unit> {
        val cleaned = items.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleaned.isEmpty()) return Result.success(Unit)
        return try {
            roomsCollection.document(roomId)
                .update("customPool", FieldValue.arrayUnion(*cleaned.toTypedArray()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to add pool items", e)
            Result.failure(e)
        }
    }

    suspend fun removePoolItem(roomId: String, text: String): Result<Unit> {
        return try {
            roomsCollection.document(roomId)
                .update("customPool", FieldValue.arrayRemove(text))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to remove pool item", e)
            Result.failure(e)
        }
    }

    private fun countBingoLines(cells: List<BingoCell>, gridSize: Int): Int {
        val n = gridSize.coerceIn(2, 5)
        if (cells.size < n * n) return 0
        var count = 0
        for (r in 0 until n) {
            if ((0 until n).all { c ->
                    val cell = cells[r * n + c]
                    cell.checked && cell.text.isNotBlank()
                }) count++
        }
        for (c in 0 until n) {
            if ((0 until n).all { r ->
                    val cell = cells[r * n + c]
                    cell.checked && cell.text.isNotBlank()
                }) count++
        }
        if ((0 until n).all { i ->
                val cell = cells[i * n + i]
                cell.checked && cell.text.isNotBlank()
            }) count++
        if ((0 until n).all { i ->
                val cell = cells[i * n + (n - 1 - i)]
                cell.checked && cell.text.isNotBlank()
            }) count++
        return count
    }

    private fun inferGridSize(card: BingoCard): Int {
        if (card.gridSize in 2..5 && card.cells.size == card.gridSize * card.gridSize) {
            return card.gridSize
        }
        val root = sqrt(card.cells.size.toDouble()).roundToInt()
        return root.coerceIn(2, 5)
    }

    suspend fun updateBingoCell(
        roomId: String,
        cardId: String,
        cellIndex: Int,
        checked: Boolean,
        userId: String,
        userName: String
    ): Result<Int> {
        return try {
            val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(cardId)
            val memberRef = roomsCollection.document(roomId).collection("members").document(userId)

            var awardedCoins = 0
            db.runTransaction { transaction ->
                val snapshot = transaction.get(cardRef)
                val card = snapshot.toObject(BingoCard::class.java) ?: return@runTransaction
                val memberSnap = transaction.get(memberRef)

                val mutableCells = card.cells.toMutableList()
                if (cellIndex in mutableCells.indices) {
                    val old = mutableCells[cellIndex]
                    if (old.text.isBlank()) return@runTransaction
                    mutableCells[cellIndex] = old.copy(
                        checked = checked,
                        checkedByUid = if (checked) userId else null,
                        checkedByName = if (checked) userName else null
                    )
                }

                val gridSize = inferGridSize(card)
                val oldLineCount = card.bingoLineCount
                val lineCount = countBingoLines(mutableCells, gridSize)
                val hasBingo = lineCount > 0
                val lineDiff = lineCount - oldLineCount

                transaction.update(
                    cardRef,
                    mapOf(
                        "cells" to mutableCells,
                        "hasBingo" to hasBingo,
                        "bingoLineCount" to lineCount
                    )
                )

                if (memberSnap.exists() && cardId == userId) {
                    val currentCoins = memberSnap.getLong("coins")?.toInt() ?: 0
                    val currentTotalBingos = memberSnap.getLong("totalBingos")?.toInt() ?: oldLineCount
                    val coinDelta = lineDiff * 100
                    awardedCoins = coinDelta
                    val updatedCoins = (currentCoins + coinDelta).coerceAtLeast(0)
                    val updatedTotalBingos = (currentTotalBingos + lineDiff).coerceAtLeast(lineCount)
                    transaction.update(
                        memberRef,
                        mapOf(
                            "bingos" to lineCount,
                            "totalBingos" to updatedTotalBingos,
                            "coins" to updatedCoins
                        )
                    )
                }
            }.await()
            Result.success(awardedCoins)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to update bingo cell", e)
            Result.failure(e)
        }
    }

    suspend fun lockBingoCard(roomId: String, userId: String): Result<Unit> {
        return try {
            val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(userId)
            cardRef.update("locked", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to lock bingo card", e)
            Result.failure(e)
        }
    }

    suspend fun resizeBingoCard(
        roomId: String,
        userId: String,
        newGridSize: Int
    ): Result<Unit> {
        val safeGrid = newGridSize.coerceIn(2, 5)
        return try {
            val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(userId)
            db.runTransaction { transaction ->
                val snapshot = transaction.get(cardRef)
                val card = snapshot.toObject(BingoCard::class.java) ?: return@runTransaction
                if (card.locked) {
                    throw IllegalStateException("Board ist bereits abgegeben!")
                }
                val totalCells = safeGrid * safeGrid
                val existingCells = card.cells
                val resizedCells = (0 until totalCells).map { idx ->
                    val old = existingCells.getOrNull(idx)
                    if (old != null) {
                        old.copy(id = "cell_$idx")
                    } else {
                        BingoCell(id = "cell_$idx", text = "", checked = false)
                    }
                }
                val lineCount = countBingoLines(resizedCells, safeGrid)
                transaction.update(
                    cardRef,
                    mapOf(
                        "gridSize" to safeGrid,
                        "cells" to resizedCells,
                        "hasBingo" to (lineCount > 0),
                        "bingoLineCount" to lineCount
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to resize bingo card", e)
            Result.failure(e)
        }
    }

    suspend fun updateBingoCellText(
        roomId: String,
        cardId: String,
        cellIndex: Int,
        newText: String,
        fallbackUserName: String = "Spieler",
        fallbackGridSize: Int = 3
    ): Result<Unit> {
        return try {
            val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(cardId)
            db.runTransaction { transaction ->
                val snapshot = transaction.get(cardRef)
                val trimmed = newText.trim()
                if (!snapshot.exists()) {
                    val safeGrid = fallbackGridSize.coerceIn(2, 5)
                    val total = safeGrid * safeGrid
                    val freshCells = (0 until total).map { i ->
                        BingoCell(id = "cell_$i", text = if (i == cellIndex) trimmed else "", checked = false)
                    }
                    transaction.set(
                        cardRef,
                        BingoCard(
                            roomId = roomId,
                            userId = cardId,
                            userName = fallbackUserName,
                            gridSize = safeGrid,
                            cells = freshCells,
                            hasBingo = false,
                            bingoLineCount = 0,
                            locked = false
                        )
                    )
                    return@runTransaction
                }
                val card = snapshot.toObject(BingoCard::class.java) ?: return@runTransaction
                if (card.locked) {
                    throw IllegalStateException("Board ist bereits abgeschickt und gesperrt!")
                }
                val gridSize = inferGridSize(card)
                val totalCells = gridSize * gridSize
                val mutableCells = (0 until totalCells).map { i ->
                    card.cells.getOrNull(i)?.copy(id = "cell_$i")
                        ?: BingoCell(id = "cell_$i", text = "", checked = false)
                }.toMutableList()
                if (cellIndex in mutableCells.indices) {
                    val old = mutableCells[cellIndex]
                    mutableCells[cellIndex] = old.copy(
                        text = trimmed,
                        checked = if (trimmed.isBlank()) false else old.checked
                    )
                }
                val lineCount = countBingoLines(mutableCells, gridSize)
                transaction.update(
                    cardRef,
                    mapOf(
                        "cells" to mutableCells,
                        "hasBingo" to (lineCount > 0),
                        "bingoLineCount" to lineCount
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to update bingo cell text", e)
            Result.failure(e)
        }
    }

    suspend fun saveAutoFittedBingoCard(
        roomId: String,
        userId: String,
        userName: String,
        prompts: List<String>,
        alsoAddToPool: Boolean = true,
        preferredGridSize: Int? = null
    ): Result<Unit> {
        return try {
            val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(userId)
            val existingCard = cardRef.get().await().toObject(BingoCard::class.java)
            if (existingCard?.locked == true) {
                return Result.failure(IllegalStateException("Board ist bereits abgeschickt und gesperrt!"))
            }
            val fitted = SmartBoardBuilder.buildAutoFittedBoard(prompts, preferredGridSize)
            val card = BingoCard(
                roomId = roomId,
                userId = userId,
                userName = userName,
                gridSize = fitted.gridSize,
                cells = fitted.cells,
                hasBingo = false,
                bingoLineCount = 0,
                locked = false
            )
            roomsCollection.document(roomId)
                .collection("bingo_cards")
                .document(userId)
                .set(card)
                .await()

            val memberRef = roomsCollection.document(roomId).collection("members").document(userId)
            val memberSnap = memberRef.get().await()
            if (memberSnap.exists()) {
                memberRef.update("bingos", 0).await()
            }

            if (alsoAddToPool) {
                addPoolItems(roomId, prompts)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to save auto-fitted bingo card", e)
            Result.failure(e)
        }
    }

    suspend fun saveCustomBingoCard(
        roomId: String,
        userId: String,
        userName: String,
        gridSize: Int,
        prompts: List<String>,
        alsoAddToPool: Boolean = false
    ): Result<Unit> {
        return try {
            val cardRef = roomsCollection.document(roomId).collection("bingo_cards").document(userId)
            val existingCard = cardRef.get().await().toObject(BingoCard::class.java)
            if (existingCard?.locked == true) {
                return Result.failure(IllegalStateException("Board ist bereits abgeschickt und gesperrt!"))
            }
            val safeGrid = gridSize.coerceIn(2, 5)
            val totalCells = safeGrid * safeGrid
            val cells = (0 until totalCells).map { index ->
                BingoCell(
                    id = "cell_$index",
                    text = prompts.getOrNull(index)?.trim() ?: "",
                    checked = false
                )
            }
            val card = BingoCard(
                roomId = roomId,
                userId = userId,
                userName = userName,
                gridSize = safeGrid,
                cells = cells,
                hasBingo = false,
                bingoLineCount = 0,
                locked = false
            )
            cardRef.set(card).await()

            val memberRef = roomsCollection.document(roomId).collection("members").document(userId)
            val memberSnap = memberRef.get().await()
            if (memberSnap.exists()) {
                memberRef.update("bingos", 0).await()
            }

            if (alsoAddToPool) {
                val nonEmpty = prompts.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                if (nonEmpty.isNotEmpty()) {
                    addPoolItems(roomId, nonEmpty)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to save custom bingo card", e)
            Result.failure(e)
        }
    }

    fun observeBets(roomId: String): Flow<List<Bet>> = callbackFlow {
        val listener = roomsCollection.document(roomId).collection("bets")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("PartyRepository", "Transient error observing bets", error)
                    return@addSnapshotListener
                }
                val bets = snapshot?.documents?.mapNotNull {
                    it.toObject(Bet::class.java)?.copy(id = it.id)
                } ?: emptyList()
                trySend(bets)
            }
        awaitClose { listener.remove() }
    }

    fun observeUserWagersForRoom(roomId: String, betIds: List<String>, userId: String): Flow<Map<String, Wager>> = callbackFlow {
        if (betIds.isEmpty() || userId.isBlank()) {
            trySend(emptyMap())
            awaitClose {}
            return@callbackFlow
        }
        val currentMap = mutableMapOf<String, Wager>()
        val registrations = betIds.map { betId ->
            roomsCollection.document(roomId)
                .collection("bets").document(betId)
                .collection("wagers").document(userId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    val wager = snapshot?.toObject(Wager::class.java)
                    if (wager != null && snapshot.exists()) {
                        currentMap[betId] = wager.copy(id = snapshot.id)
                    } else {
                        currentMap.remove(betId)
                    }
                    trySend(currentMap.toMap())
                }
        }
        awaitClose { registrations.forEach { it.remove() } }
    }

    fun observeAllWagersForRoom(roomId: String, betIds: List<String>): Flow<Map<String, List<Wager>>> = callbackFlow {
        if (betIds.isEmpty()) {
            trySend(emptyMap())
            awaitClose {}
            return@callbackFlow
        }
        val currentMap = mutableMapOf<String, List<Wager>>()
        val registrations = betIds.map { betId ->
            roomsCollection.document(roomId)
                .collection("bets").document(betId)
                .collection("wagers")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    val list = snapshot?.documents?.mapNotNull { doc ->
                        doc.toObject(Wager::class.java)?.copy(id = doc.id)
                    }?.sortedByDescending { it.amount } ?: emptyList()
                    currentMap[betId] = list
                    trySend(currentMap.toMap())
                }
        }
        awaitClose { registrations.forEach { it.remove() } }
    }

    suspend fun createBet(
        roomId: String,
        question: String,
        category: String,
        optionLabels: List<String>,
        userId: String,
        userName: String,
        closesAt: Long = 0L
    ): Result<String> {
        return try {
            val cleanedOptions = optionLabels.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleanedOptions.size < 2) {
                return Result.failure(Exception("Mindestens 2 verschiedene Optionen erforderlich."))
            }
            val betOptions = cleanedOptions.mapIndexed { idx, label ->
                mapOf(
                    "id" to "opt_$idx",
                    "label" to label,
                    "totalCoins" to 0
                )
            }
            val betMap = mapOf(
                "roomId" to roomId,
                "question" to question.trim(),
                "category" to category.trim().ifBlank { "Eigenes" },
                "createdBy" to userId,
                "createdByName" to userName,
                "createdAt" to FieldValue.serverTimestamp(),
                "closesAt" to closesAt.coerceAtLeast(0L),
                "status" to "open",
                "outcome" to null,
                "outcomeLabel" to null,
                "options" to betOptions,
                "totalYes" to 0,
                "totalNo" to 0
            )
            val docRef = roomsCollection.document(roomId).collection("bets").add(betMap).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to create bet", e)
            Result.failure(e)
        }
    }

    suspend fun deleteBet(roomId: String, betId: String): Result<Unit> {
        return try {
            val betRef = roomsCollection.document(roomId).collection("bets").document(betId)
            val wagers = betRef.collection("wagers").get().await()
            if (!wagers.isEmpty) {
                return Result.failure(Exception("Wette mit bestehenden Einsätzen kann nicht gelöscht werden."))
            }
            betRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to delete bet", e)
            Result.failure(e)
        }
    }

    suspend fun placeWager(
        roomId: String,
        betId: String,
        userId: String,
        userName: String,
        optionId: String,
        optionLabel: String,
        amount: Int
    ): Result<Unit> {
        if (amount <= 0) return Result.failure(Exception("Einsatz muss größer als 0 sein."))
        return try {
            val roomRef = roomsCollection.document(roomId)
            val betRef = roomRef.collection("bets").document(betId)
            val wagerRef = betRef.collection("wagers").document(userId)
            val memberRef = roomRef.collection("members").document(userId)

            db.runTransaction { transaction ->
                val betSnapshot = transaction.get(betRef)
                val bet = betSnapshot.toObject(Bet::class.java) ?: throw Exception("Wette existiert nicht.")
                if (bet.status != "open") throw Exception("Wette ist bereits abgeschlossen.")
                if (bet.closesAt > 0L && System.currentTimeMillis() >= bet.closesAt) {
                    throw Exception("Zeit abgelaufen – keine Einsätze mehr möglich!")
                }

                val roomSnapshot = transaction.get(roomRef)
                val startingCoins = roomSnapshot.getLong("startingCoins")?.toInt() ?: 1000

                val memberSnap = transaction.get(memberRef)
                val currentCoins = if (memberSnap.exists()) {
                    memberSnap.getLong("coins")?.toInt() ?: startingCoins
                } else {
                    startingCoins
                }
                if (currentCoins < amount) {
                    throw Exception("Nicht genug Coins (Verfügbar: $currentCoins Coins).")
                }

                val existingWagerSnap = transaction.get(wagerRef)
                val existingWager = if (existingWagerSnap.exists()) {
                    existingWagerSnap.toObject(Wager::class.java)
                } else null

                if (existingWager != null && existingWager.effectiveOptionId() != optionId) {
                    throw Exception("Du hast bereits auf '${existingWager.optionLabel.ifBlank { existingWager.option }}' gesetzt.")
                }

                val newAmount = (existingWager?.amount ?: 0) + amount
                val wager = Wager(
                    betId = betId,
                    userId = userId,
                    userName = userName,
                    optionId = optionId,
                    optionLabel = optionLabel,
                    option = optionId,
                    amount = newAmount,
                    paidOut = false,
                    payoutAmount = 0
                )
                transaction.set(wagerRef, wager)

                if (memberSnap.exists()) {
                    transaction.update(memberRef, "coins", currentCoins - amount)
                } else {
                    transaction.set(
                        memberRef,
                        Member(
                            id = userId,
                            uid = userId,
                            name = userName,
                            coins = currentCoins - amount,
                            wins = 0,
                            bingos = 0
                        )
                    )
                }

                val updatedOptions = bet.resolvedOptions().map { opt ->
                    if (opt.id == optionId) {
                        opt.copy(totalCoins = opt.totalCoins + amount)
                    } else opt
                }

                val updateMap = mutableMapOf<String, Any>("options" to updatedOptions)
                if (optionId == "yes") {
                    updateMap["totalYes"] = bet.totalYes + amount
                } else if (optionId == "no") {
                    updateMap["totalNo"] = bet.totalNo + amount
                }
                transaction.update(betRef, updateMap)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to place wager", e)
            Result.failure(e)
        }
    }

    suspend fun resolveBet(
        roomId: String,
        betId: String,
        winningOptionId: String,
        winningOptionLabel: String
    ): Result<Unit> {
        return try {
            val roomRef = roomsCollection.document(roomId)
            val betRef = roomRef.collection("bets").document(betId)
            val wagersSnap = betRef.collection("wagers").get().await()
            val wagers = wagersSnap.documents.mapNotNull { doc ->
                doc.toObject(Wager::class.java)?.copy(id = doc.id)
            }

            db.runTransaction { transaction ->
                val betSnapshot = transaction.get(betRef)
                val bet = betSnapshot.toObject(Bet::class.java) ?: return@runTransaction
                if (bet.status == "resolved") return@runTransaction

                val totalPool = wagers.sumOf { it.amount }
                val winningWagers = wagers.filter { it.effectiveOptionId() == winningOptionId }
                val winningPool = winningWagers.sumOf { it.amount }

                val affectedWagers = if (winningPool > 0) winningWagers else wagers
                val memberDocs = affectedWagers.associate { w ->
                    w.userId to transaction.get(roomRef.collection("members").document(w.userId))
                }

                transaction.update(
                    betRef,
                    mapOf(
                        "status" to "resolved",
                        "outcome" to winningOptionId,
                        "outcomeLabel" to winningOptionLabel
                    )
                )

                if (winningPool > 0) {
                    for (w in winningWagers) {
                        val payout = ((w.amount.toDouble() / winningPool.toDouble()) * totalPool.toDouble()).roundToInt()
                        val wRef = betRef.collection("wagers").document(w.id)
                        transaction.update(wRef, mapOf("paidOut" to true, "payoutAmount" to payout))
                        val mSnap = memberDocs[w.userId]
                        if (mSnap != null && mSnap.exists()) {
                            val currentCoins = mSnap.getLong("coins")?.toInt() ?: 0
                            val currentWins = mSnap.getLong("wins")?.toInt() ?: 0
                            transaction.update(
                                mSnap.reference,
                                mapOf("coins" to currentCoins + payout, "wins" to currentWins + 1)
                            )
                        }
                    }
                } else {
                    for (w in wagers) {
                        val wRef = betRef.collection("wagers").document(w.id)
                        transaction.update(wRef, mapOf("paidOut" to true, "payoutAmount" to w.amount))
                        val mSnap = memberDocs[w.userId]
                        if (mSnap != null && mSnap.exists()) {
                            val currentCoins = mSnap.getLong("coins")?.toInt() ?: 0
                            transaction.update(mSnap.reference, "coins", currentCoins + w.amount)
                        }
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to resolve bet", e)
            Result.failure(e)
        }
    }

    suspend fun cancelAndRefundBet(
        roomId: String,
        betId: String
    ): Result<Unit> {
        return try {
            val roomRef = roomsCollection.document(roomId)
            val betRef = roomRef.collection("bets").document(betId)
            val wagersSnap = betRef.collection("wagers").get().await()
            val wagers = wagersSnap.documents.mapNotNull { doc ->
                doc.toObject(Wager::class.java)?.copy(id = doc.id)
            }

            db.runTransaction { transaction ->
                val betSnapshot = transaction.get(betRef)
                val bet = betSnapshot.toObject(Bet::class.java) ?: return@runTransaction
                if (bet.status == "resolved") return@runTransaction

                val memberDocs = wagers.associate { w ->
                    w.userId to transaction.get(roomRef.collection("members").document(w.userId))
                }

                transaction.update(
                    betRef,
                    mapOf(
                        "status" to "resolved",
                        "outcome" to "cancelled",
                        "outcomeLabel" to "Storniert (Erstattet)"
                    )
                )

                for (w in wagers) {
                    val wRef = betRef.collection("wagers").document(w.id)
                    transaction.update(wRef, mapOf("paidOut" to true, "payoutAmount" to w.amount))
                    val mSnap = memberDocs[w.userId]
                    if (mSnap != null && mSnap.exists()) {
                        val currentCoins = mSnap.getLong("coins")?.toInt() ?: 0
                        transaction.update(mSnap.reference, "coins", currentCoins + w.amount)
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PartyRepository", "Failed to cancel and refund bet", e)
            Result.failure(e)
        }
    }
}
