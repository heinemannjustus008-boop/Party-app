package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.Room
import com.example.data.SmartBoardBuilder
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickBingoSetupScreen(
    existingGroups: List<Room>,
    savedBingoIdeas: List<String> = emptyList(),
    isCreating: Boolean,
    isAiLoading: Boolean,
    onBack: () -> Unit,
    onRequestAiIdeas: (topic: String, onIdeasReady: (List<String>) -> Unit) -> Unit,
    onFinishAndStart: (targetGroupId: String?, newGroupName: String, items: List<String>, preferredGridSize: Int?) -> Unit
) {
    BackHandler { onBack() }

    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var preferredGridSize by remember { mutableStateOf<Int?>(null) }
    var roomName by remember { mutableStateOf("") }
    var currentInput by remember { mutableStateOf("") }
    val entries = remember { mutableStateListOf<String>() }

    val selectedGroup = existingGroups.find { it.id == selectedGroupId }

    val quickSuggestions = listOf(
        "Jemand kommt zu spät",
        "Insider-Witz fällt",
        "Getränk verschüttet",
        "Jemand schaut aufs Handy",
        "Musik wird gewechselt",
        "Jemand verliert was"
    )

    fun addCurrentEntry() {
        val cleaned = currentInput.trim()
        if (cleaned.isNotBlank() && cleaned !in entries) {
            entries.add(0, cleaned)
            currentInput = ""
        }
    }

    val effectiveCount = entries.size + if (currentInput.trim().isNotBlank() && currentInput.trim() !in entries) 1 else 0
    val autoFitSummary = SmartBoardBuilder.describeGridChoice(effectiveCount, preferredGridSize)

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Dein Bingo erstellen", fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Einfach eintippen & aufhören, wann du willst",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("quick_bingo_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück", tint = TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianSurface,
                    titleContentColor = TextPrimary
                )
            )
        },
        bottomBar = {
            Surface(
                color = ObsidianSurface,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = null,
                            tint = NeonMint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = autoFitSummary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (effectiveCount > 0) NeonMint else TextSecondary
                        )
                    }

                    Button(
                        onClick = {
                            val finalItems = buildList {
                                val pending = currentInput.trim()
                                if (pending.isNotBlank() && pending !in entries) add(pending)
                                addAll(entries)
                            }
                            if (finalItems.isNotEmpty() || preferredGridSize != null) {
                                onFinishAndStart(
                                    selectedGroupId,
                                    roomName.trim().ifBlank { "Bingo-Gruppe" },
                                    finalItems,
                                    preferredGridSize
                                )
                            }
                        },
                        enabled = (effectiveCount >= 1 || preferredGridSize != null) && !isCreating,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonMint,
                            contentColor = OnNeonMint
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("finish_quick_bingo_button")
                    ) {
                        if (isCreating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = OnNeonMint,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            val sizePrefix = preferredGridSize?.let { "${it}×${it} " } ?: ""
                            val label = when {
                                effectiveCount == 0 && preferredGridSize == null -> "Mind. 1 Sache eintippen"
                                selectedGroup != null -> "Fertig – ${sizePrefix}Bingo in ${selectedGroup.name}"
                                else -> "Fertig – ${sizePrefix}Bingo starten ($effectiveCount)"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 24.dp)
        ) {
            // Group Picker (Existing Freundesgruppe vs. New Group)
            if (existingGroups.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Für welche Gruppe?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedGroupId == null,
                                    onClick = { selectedGroupId = null },
                                    label = { Text("Neue Gruppe") },
                                    leadingIcon = {
                                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                )
                            }
                            items(existingGroups, key = { it.id }) { group ->
                                FilterChip(
                                    selected = selectedGroupId == group.id,
                                    onClick = { selectedGroupId = group.id },
                                    label = { Text(group.name) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Optional New Group Name Field (when creating a new group)
            if (selectedGroupId == null) {
                item {
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it },
                        label = { Text("Name der Gruppe (optional)") },
                        placeholder = { Text("z.B. Freitag mit den Jungs, Silvester...") },
                        leadingIcon = { Icon(Icons.Default.Celebration, contentDescription = null, tint = SolarGold) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Explicit Bingo Grid Size Picker (Auto / 2x2 / 3x3 / 4x4 / 5x5)
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Wie viele Bingo-Felder?",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = preferredGridSize?.let { "${it * it} Felder" } ?: "Auto-Größe",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = NeonMint
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = preferredGridSize == null,
                                    onClick = { preferredGridSize = null },
                                    label = { Text("Auto") }
                                )
                            }
                            items(listOf(2, 3, 4, 5)) { sz ->
                                FilterChip(
                                    selected = preferredGridSize == sz,
                                    onClick = { preferredGridSize = sz },
                                    label = { Text("${sz}×${sz} (${sz * sz})", fontFamily = MonoFontFamily) },
                                    modifier = Modifier.testTag("setup_grid_size_$sz")
                                )
                            }
                        }
                    }
                }
            }

            // Big Direct Input Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ObsidianCard,
                    shadowElevation = 3.dp,
                    border = BorderStroke(
                        1.2.dp,
                        Brush.linearGradient(listOf(NeonMint.copy(alpha = 0.7f), ElectricViolet.copy(alpha = 0.45f)))
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Was könnte heute passieren?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = currentInput,
                                onValueChange = { currentInput = it },
                                placeholder = { Text("z.B. Max sagt wieder 'Digga'") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { addCurrentEntry() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_bingo_item_input")
                            )

                            FilledIconButton(
                                onClick = { addCurrentEntry() },
                                enabled = currentInput.isNotBlank(),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = NeonMint,
                                    contentColor = OnNeonMint
                                ),
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("quick_bingo_add_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Hinzufügen")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Schnell-Ideen zum Antippen:",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            TextButton(
                                onClick = {
                                    val topicHint = selectedGroup?.name ?: roomName.ifBlank { "Party mit Freunden" }
                                    onRequestAiIdeas(topicHint) { ideas ->
                                        ideas.forEach { idea ->
                                            if (idea.isNotBlank() && idea !in entries) {
                                                entries.add(idea)
                                            }
                                        }
                                    }
                                },
                                enabled = !isAiLoading
                            ) {
                                if (isAiLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ElectricViolet)
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(4.dp))
                                Text("KI-Ideen", color = ElectricViolet, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (savedBingoIdeas.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = NeonMint, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = "Aus deinem Account (${savedBingoIdeas.size}):",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = NeonMint
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        savedBingoIdeas.forEach { idea ->
                                            if (idea !in entries) entries.add(idea)
                                        }
                                    }
                                ) {
                                    Text("Alle +", color = NeonMint, fontWeight = FontWeight.Bold)
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                savedBingoIdeas.filter { it !in entries }.take(14).forEach { saved ->
                                    SuggestionChip(
                                        onClick = { entries.add(0, saved) },
                                        label = { Text("+ $saved", style = MaterialTheme.typography.labelSmall) },
                                        shape = CircleShape
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickSuggestions.filter { it !in entries }.forEach { suggestion ->
                                SuggestionChip(
                                    onClick = { entries.add(0, suggestion) },
                                    label = { Text("+ $suggestion", style = MaterialTheme.typography.labelSmall) },
                                    shape = CircleShape
                                )
                            }
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = entries.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Deine Einträge (${entries.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        TextButton(onClick = { entries.clear() }) {
                            Text("Alle leeren", color = CoralRed)
                        }
                    }
                }
            }

            itemsIndexed(entries, key = { idx, item -> "${idx}_$item" }) { index, item ->
                val badgeColor = when (index % 3) {
                    0 -> NeonMint
                    1 -> ElectricViolet
                    else -> SunsetOrange
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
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
                                    .background(badgeColor)
                            )
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary
                            )
                        }
                        IconButton(onClick = { entries.removeAt(index) }) {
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
