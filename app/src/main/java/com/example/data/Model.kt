package com.example.data

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

@Keep
@IgnoreExtraProperties
data class Member(
    @DocumentId val id: String = "",
    val uid: String = "",
    val name: String = "",
    val coins: Int = 1000,
    val wins: Int = 0,
    val bingos: Int = 0,
    val totalBingos: Int = 0,
    val roundWins: Int = 0
)

@Keep
@IgnoreExtraProperties
data class UserSavedIdeas(
    @DocumentId val id: String = "",
    val savedBingoItems: List<String> = emptyList(),
    val savedBetQuestions: List<String> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class PartyReaction(
    val emoji: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val nonce: String = "",
    val sentAt: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class RoundHistoryEntry(
    val roundNumber: Int = 1,
    val winnerUid: String = "",
    val winnerName: String = "",
    val winnerBingos: Int = 0,
    val endedAt: Long = 0L,
    val standings: List<String> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class Room(
    @DocumentId val id: String = "",
    val name: String = "",
    val topic: String = "",
    val code: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val gridSize: Int = 3,
    val startingCoins: Int = 1000,
    val customPool: List<String> = emptyList(),
    val roundNumber: Int = 1,
    val boardsRevealed: Boolean = false,
    val latestReaction: PartyReaction? = null,
    val roundHistory: List<RoundHistoryEntry> = emptyList(),
    @ServerTimestamp val createdAt: Date? = null
)

enum class NewRoundMode {
    SHUFFLE_POOL,
    FRESH_EMPTY,
    FULL_RESET_COINS
}

@Keep
@IgnoreExtraProperties
data class BingoCell(
    val id: String = "",
    val text: String = "",
    val checked: Boolean = false,
    val checkedByUid: String? = null,
    val checkedByName: String? = null
)

@Keep
@IgnoreExtraProperties
data class BingoCard(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val userId: String = "",
    val userName: String = "",
    val gridSize: Int = 3,
    val cells: List<BingoCell> = emptyList(),
    val hasBingo: Boolean = false,
    val bingoLineCount: Int = 0,
    val locked: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class BetOption(
    val id: String = "",
    val label: String = "",
    val totalCoins: Int = 0
)

@Keep
@IgnoreExtraProperties
data class Bet(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val question: String = "",
    val category: String = "Eigenes",
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    val closesAt: Long = 0L, // epoch ms when betting closes; 0L = no time limit
    val status: String = "open", // open, resolved
    val outcome: String? = null, // winning optionId
    val outcomeLabel: String? = null,
    val options: List<BetOption> = emptyList(),
    val totalYes: Int = 0,
    val totalNo: Int = 0
) {
    fun resolvedOptions(): List<BetOption> {
        if (options.isNotEmpty()) return options
        return listOf(
            BetOption(id = "yes", label = "Ja", totalCoins = totalYes),
            BetOption(id = "no", label = "Nein", totalCoins = totalNo)
        )
    }

    fun totalPool(): Int = resolvedOptions().sumOf { it.totalCoins }

    fun isTimeExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        closesAt > 0L && nowMs >= closesAt

    fun isBettingOpen(nowMs: Long = System.currentTimeMillis()): Boolean =
        status == "open" && !isTimeExpired(nowMs)
}

@Keep
@IgnoreExtraProperties
data class Wager(
    @DocumentId val id: String = "",
    val betId: String = "",
    val userId: String = "",
    val userName: String = "",
    val optionId: String = "",
    val optionLabel: String = "",
    val option: String = "",
    val amount: Int = 100,
    val paidOut: Boolean = false,
    val payoutAmount: Int = 0
) {
    fun effectiveOptionId(): String = optionId.ifBlank { option }
}
