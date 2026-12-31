package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BingoCard
import com.example.data.Room
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BingoTab(
    room: Room,
    userBingoCard: BingoCard?,
    savedBingoIdeas: List<String>,
    isAiLoading: Boolean,
    onCellClicked: (cardId: String, cellIndex: Int, newChecked: Boolean) -> Unit,
    onEditSingleCell: (cardId: String, cellIndex: Int, newText: String) -> Unit,
    onResizeGrid: (newGridSize: Int) -> Unit,
    onSaveFullCustomCard: (gridSize: Int, prompts: List<String>, alsoAddToPool: Boolean) -> Unit,
    onAddPoolItem: (String) -> Unit,
    onRemovePoolItem: (String) -> Unit,
    onShuffleFromPool: () -> Unit,
    onGenerateAiBingo: (count: Int) -> Unit,
    onRevealAllBoards: () -> Unit,
    onRequestNewRound: () -> Unit,
    onLockBingoBoard: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var editMode by remember { mutableStateOf(false) }
    var editingCellIndex by remember { mutableStateOf<Int?>(null) }
    var editingCellText by remember { mutableStateOf("") }
    var showFullBoardEditor by remember { mutableStateOf(false) }
    var showPoolDialog by remember { mutableStateOf(false) }
    var showLockConfirmDialog by remember { mutableStateOf(false) }
    var confettiTrigger by remember { mutableIntStateOf(0) }

    val gridSize = (userBingoCard?.gridSize ?: room.gridSize).coerceIn(2, 5)
    val cells = userBingoCard?.cells ?: emptyList()
    val filledCount = cells.count { it.text.isNotBlank() }
    val checkedCount = cells.count { it.checked }
    val isLocked = userBingoCard?.locked == true

    val (winningCellSet, oneAwayLines) = remember(cells, gridSize) {
        val winSet = mutableSetOf<Int>()
        var nearLines = 0
        if (cells.size >= gridSize * gridSize) {
            val isOk = { idx: Int -> cells[idx].checked && cells[idx].text.isNotBlank() }
            val lines = mutableListOf<List<Int>>()
            for (r in 0 until gridSize) lines.add((0 until gridSize).map { c -> r * gridSize + c })
            for (c in 0 until gridSize) lines.add((0 until gridSize).map { r -> r * gridSize + c })
            lines.add((0 until gridSize).map { i -> i * gridSize + i })
            lines.add((0 until gridSize).map { i -> i * gridSize + (gridSize - 1 - i) })
            for (line in lines) {
                val hits = line.count(isOk)
                if (hits == gridSize) {
                    winSet.addAll(line)
                } else if (hits == gridSize - 1 && line.all { cells[it].text.isNotBlank() }) {
                    nearLines++
                }
            }
        }
        winSet.toSet() to nearLines
    }

    var prevMyLines by remember(room.id) { mutableIntStateOf(userBingoCard?.bingoLineCount ?: 0) }
    LaunchedEffect(userBingoCard?.bingoLineCount) {
        val curr = userBingoCard?.bingoLineCount ?: 0
        if (curr > prevMyLines) {
            confettiTrigger++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        prevMyLines = curr
    }

    LaunchedEffect(isLocked) {
        if (isLocked) {
            editMode = false
            editingCellIndex = null
            showFullBoardEditor = false
        }
    }

    BackHandler(enabled = editMode) {
        editMode = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!isLocked) {
            // Single clean segmented switch directly above the Bingo Grid
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ModeSegmentButton(
                        label = "Spielen ($checkedCount/${gridSize * gridSize})",
                        selected = !editMode,
                        accent = NeonMint,
                        onClick = { editMode = false },
                        modifier = Modifier.weight(1f)
                    )
                    ModeSegmentButton(
                        label = "Bearbeiten",
                        selected = editMode,
                        accent = ElectricViolet,
                        onClick = { editMode = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_bingo_edit_mode")
                    )
                }
            }

            // Edit Tools (only visible when Bearbeiten is active — keeps Play Mode ultra clean!)
            AnimatedVisibility(visible = editMode) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Compact 1-row Grid Size Picker (2x2 .. 5x5)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(2, 3, 4, 5).forEach { sizeOption ->
                            val selected = gridSize == sizeOption
                            Surface(
                                onClick = { if (!selected) onResizeGrid(sizeOption) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) NeonMintContainer else ObsidianCard,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) NeonMint else ObsidianBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("bingo_size_${sizeOption}x${sizeOption}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${sizeOption}×${sizeOption}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (selected) NeonMint else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Action Pills Row (Editor / Pool / KI-Ideen)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { showFullBoardEditor = true },
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianCard,
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_full_bingo_editor")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Editor", style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1)
                            }
                        }

                        Surface(
                            onClick = { showPoolDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianCard,
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_pool_dialog")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Lightbulb, contentDescription = null, tint = SolarGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Pool (${room.customPool.size})", style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1)
                            }
                        }

                        Surface(
                            onClick = { if (!isAiLoading) onGenerateAiBingo(gridSize * gridSize) },
                            enabled = !isAiLoading,
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianCard,
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ai_bingo_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isAiLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = NeonMint)
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = NeonMint, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(5.dp))
                                Text("KI", style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Compact Bingo Celebration Banner (no duplicate buttons — keeps grid visible!)
        val isFullHouse = cells.isNotEmpty() && checkedCount >= gridSize * gridSize && filledCount >= gridSize * gridSize
        AnimatedVisibility(visible = userBingoCard?.hasBingo == true) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = NeonMintContainer,
                border = BorderStroke(1.5.dp, if (isFullHouse) SolarGold else NeonMint)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(NeonMint.copy(alpha = 0.18f), SolarGold.copy(alpha = 0.12f))
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isFullHouse) SolarGold else NeonMint,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = if (isFullHouse) OnSolarGold else OnNeonMint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val lines = userBingoCard?.bingoLineCount ?: 1
                        Text(
                            text = when {
                                isFullHouse -> "FULL HOUSE! ($lines× BINGO)"
                                lines > 1 -> "${lines}× BINGO!"
                                else -> "BINGO!"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isFullHouse) SolarGold else NeonMint
                        )
                        Text(
                            text = if (isFullHouse)
                                "Komplettes Brett abgeräumt!"
                            else
                                "Spiel einfach weiter für mehr Reihen (+100 Coins).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // "1 Cell Away from BINGO!" Live Tension Pill (when not yet Full House)
        AnimatedVisibility(visible = !editMode && oneAwayLines > 0 && !isFullHouse) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SolarGoldContainer,
                border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = SolarGold, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (oneAwayLines == 1)
                            "Spannend! Nur noch 1 Feld bis zum nächsten BINGO!"
                        else
                            "Heiß! Du stehst bei $oneAwayLines Reihen nur 1 Feld vor BINGO!",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = SolarGold
                    )
                }
            }
        }

        // Tactile Bright Bingo Grid — FRONT AND CENTER!
        if (userBingoCard != null && cells.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ObsidianCardElevated,
                border = BorderStroke(
                    1.dp,
                    if (winningCellSet.isNotEmpty()) SolarGold.copy(alpha = 0.45f) else ObsidianBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(if (gridSize >= 5) 8.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (gridSize >= 5) 5.dp else 8.dp)
                ) {
                    for (row in 0 until gridSize) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (gridSize >= 5) 5.dp else 8.dp)
                        ) {
                            for (col in 0 until gridSize) {
                                val index = row * gridSize + col
                                val cell = cells.getOrNull(index)
                                val cellText = cell?.text ?: ""
                                val isChecked = cell?.checked == true
                                val isEmptyCell = cellText.isBlank()
                                val isWinning = index in winningCellSet && !editMode

                                val scale by animateFloatAsState(
                                    targetValue = if (isChecked && !editMode) 0.97f else 1f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    label = "cellScale"
                                )
                                val bgColor by animateColorAsState(
                                    targetValue = when {
                                        editMode -> ElectricVioletContainer.copy(alpha = 0.65f)
                                        isWinning -> NeonMintContainer
                                        isChecked -> NeonMintContainer.copy(alpha = 0.85f)
                                        isEmptyCell -> ObsidianBg
                                        else -> ObsidianCard
                                    },
                                    label = "cellBg"
                                )
                                val borderColor = when {
                                    editMode -> ElectricViolet.copy(alpha = 0.8f)
                                    isWinning -> SolarGold
                                    isChecked -> NeonMint
                                    isEmptyCell -> ObsidianBorder
                                    else -> ObsidianBorderBright.copy(alpha = 0.6f)
                                }

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .scale(scale)
                                        .clip(RoundedCornerShape(if (gridSize >= 5) 10.dp else 16.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (!isLocked && (editMode || isEmptyCell)) {
                                                editingCellIndex = index
                                                editingCellText = cellText
                                            } else if (!isEmptyCell) {
                                                onCellClicked(userBingoCard.id, index, !isChecked)
                                            }
                                        }
                                        .testTag("bingo_cell_$index"),
                                    shape = RoundedCornerShape(if (gridSize >= 5) 10.dp else 16.dp),
                                    color = bgColor,
                                    border = BorderStroke(
                                        width = if (isWinning) 2.dp else if (isChecked || editMode) 1.5.dp else 1.dp,
                                        color = borderColor
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(if (gridSize >= 5) 4.dp else 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isEmptyCell) {
                                            if (isLocked) {
                                                Text(
                                                    text = "—",
                                                    fontSize = 14.sp,
                                                    color = TextMuted
                                                )
                                            } else {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Icon(
                                                        imageVector = Icons.Default.Add,
                                                        contentDescription = "Feld ausfüllen",
                                                        tint = ElectricViolet,
                                                        modifier = Modifier.size(if (gridSize >= 5) 16.dp else 22.dp)
                                                    )
                                                    if (gridSize <= 4) {
                                                        Text(
                                                            text = "Eigenes",
                                                            fontSize = 10.sp,
                                                            color = TextMuted
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = cellText,
                                                fontSize = when (gridSize) {
                                                    2 -> 15.sp
                                                    3 -> 13.sp
                                                    4 -> 11.sp
                                                    else -> 9.sp
                                                },
                                                lineHeight = when (gridSize) {
                                                    2 -> 19.sp
                                                    3 -> 16.sp
                                                    4 -> 13.sp
                                                    else -> 11.sp
                                                },
                                                fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                                textAlign = TextAlign.Center,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                                color = if (isChecked && !editMode) NeonMint else TextPrimary
                                            )
                                        }

                                        if (editMode && !isEmptyCell) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = null,
                                                tint = ElectricViolet,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(13.dp)
                                            )
                                        } else if (isChecked && !editMode) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = NeonMint,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(if (gridSize >= 5) 11.dp else 15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = NeonMint)
            }
        }

        // Clean Primary Submit CTA directly below the Bingo Grid (when unlocked)
        if (!isLocked) {
            Button(
                onClick = { showLockConfirmDialog = true },
                enabled = filledCount > 0,
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonMint,
                    contentColor = OnNeonMint,
                    disabledContainerColor = ObsidianCard,
                    disabledContentColor = TextMuted
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("submit_lock_bingo_board_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (filledCount == 0) "Erst Felder ausfüllen" else "Board abgeben ($filledCount/${gridSize * gridSize})",
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Quiet Secondary Round Controls Row below the grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onRevealAllBoards,
                shape = RoundedCornerShape(14.dp),
                color = if (room.boardsRevealed) SolarGoldContainer else ObsidianCard,
                border = BorderStroke(
                    1.dp,
                    if (room.boardsRevealed) SolarGold else ObsidianBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("reveal_all_boards_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = SolarGold, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (room.boardsRevealed) "Alle Boards" else "Reveal",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (room.boardsRevealed) SolarGold else TextPrimary
                    )
                }
            }

            Surface(
                onClick = onRequestNewRound,
                shape = RoundedCornerShape(14.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("start_new_round_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Replay, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Neue Runde",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
            }
        }
    }

    ConfettiBurstOverlay(triggerKey = confettiTrigger)
    }

    // Single Cell Quick-Edit Dialog
    if (editingCellIndex != null && userBingoCard != null && !isLocked) {
        val idx = editingCellIndex!!
        AlertDialog(
            onDismissRequest = { editingCellIndex = null },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { editingCellIndex = null }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück",
                            tint = TextPrimary
                        )
                    }
                    Text("Feld #${idx + 1} bearbeiten", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editingCellText,
                        onValueChange = { editingCellText = it },
                        label = { Text("Was soll passieren?") },
                        placeholder = { Text("z.B. Max kommt 15 Min zu spät") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("single_cell_input")
                    )
                    if (savedBingoIdeas.isNotEmpty()) {
                        Text(
                            text = "Aus deinem Account (gespeichert):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = NeonMint
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            savedBingoIdeas.take(8).forEach { saved ->
                                SuggestionChip(
                                    onClick = { editingCellText = saved },
                                    label = { Text(saved, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                    if (room.customPool.isNotEmpty()) {
                        Text(
                            text = "Aus dem Gruppen-Pool wählen:",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            room.customPool.take(6).forEach { suggestion ->
                                SuggestionChip(
                                    onClick = { editingCellText = suggestion },
                                    label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditSingleCell(userBingoCard.id, idx, editingCellText)
                        editingCellIndex = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("save_single_cell_button")
                ) {
                    Text("Speichern")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCellIndex = null }) {
                    Text("Zurück")
                }
            }
        )
    }

    // Full Custom Board Editor Dialog
    if (showFullBoardEditor && !isLocked) {
        var selectedSize by remember { mutableStateOf(gridSize) }
        val fieldInputs = remember(selectedSize) {
            mutableStateListOf<String>().apply {
                val total = selectedSize * selectedSize
                for (i in 0 until total) {
                    add(userBingoCard?.cells?.getOrNull(i)?.text ?: "")
                }
            }
        }
        var alsoSaveToPool by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showFullBoardEditor = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { showFullBoardEditor = false }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück",
                            tint = TextPrimary
                        )
                    }
                    Text("Eigenes Bingo-Board", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2, 3, 4, 5).forEach { sizeOption ->
                            FilterChip(
                                selected = selectedSize == sizeOption,
                                onClick = { selectedSize = sizeOption },
                                label = { Text("${sizeOption}×${sizeOption}", fontFamily = MonoFontFamily) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${selectedSize * selectedSize} Felder", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (savedBingoIdeas.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        val shuffled = savedBingoIdeas.shuffled()
                                        for (i in fieldInputs.indices) {
                                            if (i < shuffled.size) fieldInputs[i] = shuffled[i]
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = NeonMint, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Account", color = NeonMint)
                                }
                            }
                            if (room.customPool.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        val shuffled = room.customPool.shuffled()
                                        for (i in fieldInputs.indices) {
                                            if (i < shuffled.size) fieldInputs[i] = shuffled[i]
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pool")
                                }
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(fieldInputs) { idx, value ->
                            OutlinedTextField(
                                value = value,
                                onValueChange = { fieldInputs[idx] = it },
                                label = { Text("Feld ${idx + 1}") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { alsoSaveToPool = !alsoSaveToPool }
                    ) {
                        Checkbox(checked = alsoSaveToPool, onCheckedChange = { alsoSaveToPool = it })
                        Text(
                            text = "Auch im Gruppen-Pool speichern",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveFullCustomCard(selectedSize, fieldInputs.toList(), alsoSaveToPool)
                        showFullBoardEditor = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("save_full_board_button")
                ) {
                    Text("Übernehmen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFullBoardEditor = false }) {
                    Text("Zurück")
                }
            }
        )
    }

    // Shared Custom Room Pool Dialog
    if (showPoolDialog) {
        var newPoolInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showPoolDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Gruppen-Ideen-Pool", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Sammelt gemeinsam eigene Ereignisse und mischt daraus eure persönlichen Bingo-Karten!",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newPoolInput,
                            onValueChange = { newPoolInput = it },
                            label = { Text("Neue Idee") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pool_item_input")
                        )
                        IconButton(
                            onClick = {
                                if (newPoolInput.isNotBlank()) {
                                    onAddPoolItem(newPoolInput.trim())
                                    newPoolInput = ""
                                }
                            },
                            modifier = Modifier.testTag("add_pool_item_button")
                        ) {
                            Icon(Icons.Default.AddCircle, contentDescription = "Hinzufügen", tint = NeonMint)
                        }
                    }

                    if (room.customPool.isEmpty()) {
                        Text(
                            text = "Noch leer — trage oben einfach eure ersten Insider ein!",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(room.customPool) { _, item ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ObsidianSurface,
                                    border = BorderStroke(1.dp, ObsidianBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { onRemovePoolItem(item) }) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Entfernen",
                                                tint = TextMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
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
                        onShuffleFromPool()
                        showPoolDialog = false
                    },
                    enabled = room.customPool.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("shuffle_from_pool_button")
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mischen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPoolDialog = false }) {
                    Text("Zurück")
                }
            }
        )
    }

    // Confirmation Dialog before locking / submitting the Bingo board
    if (showLockConfirmDialog && !isLocked) {
        AlertDialog(
            onDismissRequest = { showLockConfirmDialog = false },
            containerColor = ObsidianCard,
            shape = RoundedCornerShape(26.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = NeonMintContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = NeonMint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = "Abgeben?",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Bist du sicher? Nach dem Abgeben kannst du deine Felder in Runde ${room.roundNumber.coerceAtLeast(1)} nicht mehr bearbeiten.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "Du kannst deine Felder ganz normal weiter abhaken. Erst bei einer neuen Runde lässt sich das Board wieder bearbeiten.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLockConfirmDialog = false
                        editMode = false
                        onLockBingoBoard()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonMint,
                        contentColor = OnNeonMint
                    ),
                    modifier = Modifier.testTag("confirm_lock_bingo_board_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ja, abgeben", fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLockConfirmDialog = false }) {
                    Text("Zurück")
                }
            }
        )
    }
}

@Composable
private fun ModeSegmentButton(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.2f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.7f)) else null,
        modifier = modifier.height(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else TextSecondary
            )
        }
    }
}
