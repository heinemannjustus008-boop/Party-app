package com.example.data

data class AutoFitBoard(
    val gridSize: Int,
    val cells: List<BingoCell>,
    val summaryLabel: String
)

data class DraftBet(
    val question: String,
    val category: String = "Eigenes",
    val options: List<String> = listOf("Ja", "Nein")
)

object SmartBoardBuilder {

    fun describeAutoFit(count: Int): String = when {
        count <= 0 -> "Tippe einfach so viele Sachen ein, wie du willst!"
        count in 1..3 -> "$count Einträge → wird automatisch ein 2×2 Mini-Bingo"
        count == 4 -> "4 Einträge → perfektes 2×2 Mini-Bingo!"
        count in 5..8 -> "$count Einträge → wird passend zum 3×3 Bingo gemacht"
        count == 9 -> "9 Einträge → perfektes 3×3 Bingo!"
        count in 10..15 -> "$count Einträge → wird passend zum 4×4 Bingo gemacht"
        count == 16 -> "16 Einträge → perfektes 4×4 Bingo!"
        count in 17..23 -> "$count Einträge → wird passend zum 5×5 Mega-Bingo gemacht"
        else -> "$count Einträge → perfektes 5×5 Mega-Bingo!"
    }

    fun describeGridChoice(count: Int, preferredGridSize: Int?): String {
        if (preferredGridSize != null && preferredGridSize in 2..5) {
            val total = preferredGridSize * preferredGridSize
            return "$count/$total Felder für dein ${preferredGridSize}×${preferredGridSize} Bingo"
        }
        return describeAutoFit(count)
    }

    fun buildAutoFittedBoard(rawItems: List<String>, preferredGridSize: Int? = null): AutoFitBoard {
        val cleaned = rawItems.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val count = cleaned.size

        val gridSize = preferredGridSize?.coerceIn(2, 5) ?: when {
            count <= 4 -> 2
            count <= 9 -> 3
            count <= 16 -> 4
            else -> 5
        }
        val totalCells = gridSize * gridSize
        val shuffled = cleaned.shuffled()
        val centerIdx = if (gridSize % 2 == 1) totalCells / 2 else -1

        val cells = MutableList(totalCells) { index ->
            BingoCell(id = "cell_$index", text = "", checked = false)
        }

        // If user explicitly picked a size and has fewer items than cells, leave remaining cells cleanly editable (or add center star on auto-fit)
        val useCenterFree = preferredGridSize == null && centerIdx >= 0 && count < totalCells
        if (useCenterFree) {
            cells[centerIdx] = BingoCell(
                id = "cell_$centerIdx",
                text = "⭐ Freifeld",
                checked = true
            )
        }

        val openIndices = (0 until totalCells).filter { !useCenterFree || it != centerIdx }
        var itemIdx = 0
        for (cellIndex in openIndices) {
            if (itemIdx < shuffled.size) {
                cells[cellIndex] = BingoCell(
                    id = "cell_$cellIndex",
                    text = shuffled[itemIdx],
                    checked = false
                )
                itemIdx++
            } else if (preferredGridSize == null) {
                cells[cellIndex] = BingoCell(
                    id = "cell_$cellIndex",
                    text = "⭐ Joker",
                    checked = false
                )
            }
        }

        return AutoFitBoard(
            gridSize = gridSize,
            cells = cells,
            summaryLabel = describeGridChoice(count, preferredGridSize)
        )
    }

    /**
     * Returns the exact cell indices that belong to at least one completed Bingo line
     * (row, column, or diagonal). Used to reveal only the winning line(s) for verification
     * while keeping the rest of a player's board blurred until full group Reveal.
     */
    fun winningCellIndices(card: BingoCard): Set<Int> {
        val n = card.gridSize.coerceIn(2, 5)
        if (card.cells.size < n * n) return emptySet()
        val result = mutableSetOf<Int>()

        // Horizontal rows
        for (r in 0 until n) {
            val row = (0 until n).map { c -> r * n + c }
            if (row.all { idx -> card.cells[idx].checked && card.cells[idx].text.isNotBlank() }) {
                result.addAll(row)
            }
        }
        // Vertical columns
        for (c in 0 until n) {
            val col = (0 until n).map { r -> r * n + c }
            if (col.all { idx -> card.cells[idx].checked && card.cells[idx].text.isNotBlank() }) {
                result.addAll(col)
            }
        }
        // Main diagonal
        val diag1 = (0 until n).map { i -> i * n + i }
        if (diag1.all { idx -> card.cells[idx].checked && card.cells[idx].text.isNotBlank() }) {
            result.addAll(diag1)
        }
        // Anti-diagonal
        val diag2 = (0 until n).map { i -> i * n + (n - 1 - i) }
        if (diag2.all { idx -> card.cells[idx].checked && card.cells[idx].text.isNotBlank() }) {
            result.addAll(diag2)
        }

        return result
    }
}
