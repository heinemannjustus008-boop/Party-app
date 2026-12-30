package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DraftBet
import com.example.data.Room
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickBetsSetupScreen(
    existingGroups: List<Room>,
    savedBetQuestions: List<String> = emptyList(),
    preselectedGroupId: String? = null,
    isCreating: Boolean,
    isAiLoading: Boolean,
    onBack: () -> Unit,
    onRequestAiBets: (topic: String, onBetsReady: (List<DraftBet>) -> Unit) -> Unit,
    onFinishAndStart: (targetGroupId: String?, newGroupName: String, bets: List<DraftBet>) -> Unit
) {
    BackHandler { onBack() }

    var selectedGroupId by remember(preselectedGroupId) { mutableStateOf(preselectedGroupId) }
    var roomName by remember { mutableStateOf("") }
    var questionInput by remember { mutableStateOf("") }
    var useCustomOptions by remember { mutableStateOf(false) }
    val customOptionInputs = remember { mutableStateListOf("", "") }
    val draftBets = remember { mutableStateListOf<DraftBet>() }

    val selectedGroup = existingGroups.find { it.id == selectedGroupId }

    fun currentPendingBet(): DraftBet? {
        val q = questionInput.trim()
        if (q.isBlank()) return null
        val opts = if (useCustomOptions) {
            customOptionInputs.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        } else {
            listOf("Ja", "Nein")
        }
        return if (opts.size >= 2) DraftBet(question = q, category = "Eigenes", options = opts) else null
    }

    fun addCurrentBet() {
        val bet = currentPendingBet() ?: return
        draftBets.add(0, bet)
        questionInput = ""
        useCustomOptions = false
        customOptionInputs.clear()
        customOptionInputs.addAll(listOf("", ""))
    }

    val totalReadyCount = draftBets.size + if (currentPendingBet() != null) 1 else 0

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Freunde-Wetten starten", fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Schreib deine Wettfragen rein & leg los",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("quick_bets_back")) {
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
                        Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = SolarGold, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (totalReadyCount > 0)
                                "$totalReadyCount Wette(n) startklar • ${selectedGroup?.name ?: "Neue Freundesgruppe"}"
                            else
                                "Schreib mindestens 1 Wettfrage rein!",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (totalReadyCount > 0) SolarGold else TextSecondary
                        )
                    }

                    Button(
                        onClick = {
                            val finalBets = buildList {
                                currentPendingBet()?.let { add(it) }
                                addAll(draftBets)
                            }
                            if (finalBets.isNotEmpty()) {
                                onFinishAndStart(
                                    selectedGroupId,
                                    roomName.trim().ifBlank { "Wett-Gruppe" },
                                    finalBets
                                )
                            }
                        },
                        enabled = totalReadyCount >= 1 && !isCreating,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricViolet,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("finish_quick_bets_button")
                    ) {
                        if (isCreating) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            val label = when {
                                totalReadyCount == 0 -> "Wettfrage eintippen"
                                selectedGroup != null -> "Fertig – In ${selectedGroup.name} öffnen ($totalReadyCount)"
                                else -> "Fertig – Wetten eröffnen ($totalReadyCount)"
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
            // Existing Group Picker
            if (existingGroups.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "In welcher Gruppe wetten?",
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

            // Optional New Group Name
            if (selectedGroupId == null) {
                item {
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it },
                        label = { Text("Name der Gruppe (optional)") },
                        placeholder = { Text("z.B. Fußball-Abend, Urlaub, Party...") },
                        leadingIcon = { Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SolarGold) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Direct Inline Bet Creator Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ObsidianCard,
                    shadowElevation = 3.dp,
                    border = BorderStroke(
                        1.2.dp,
                        Brush.linearGradient(listOf(ElectricViolet.copy(alpha = 0.7f), SunsetOrange.copy(alpha = 0.5f)))
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Worauf wollt ihr wetten?",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                            TextButton(
                                onClick = {
                                    val topicHint = selectedGroup?.name ?: roomName.ifBlank { "Abend mit Freunden" }
                                    onRequestAiBets(topicHint) { generated ->
                                        draftBets.addAll(0, generated)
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

                        OutlinedTextField(
                            value = questionInput,
                            onValueChange = { questionInput = it },
                            placeholder = { Text("z.B. Kommt Max über 15 Min zu spät?") },
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_bet_question_input")
                        )

                        if (savedBetQuestions.isNotEmpty()) {
                            Text(
                                text = "Deine gespeicherten Wettfragen (Account):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ElectricViolet
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                savedBetQuestions.take(8).forEach { savedQ ->
                                    SuggestionChip(
                                        onClick = { questionInput = savedQ },
                                        label = { Text(savedQ, maxLines = 1) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !useCustomOptions,
                                onClick = { useCustomOptions = false },
                                label = { Text("Ja / Nein") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = useCustomOptions,
                                onClick = { useCustomOptions = true },
                                label = { Text("Eigene Antworten") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_bet_custom_options_chip")
                            )
                        }

                        AnimatedVisibility(visible = useCustomOptions) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                customOptionInputs.forEachIndexed { idx, opt ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = opt,
                                            onValueChange = { customOptionInputs[idx] = it },
                                            label = { Text("Antwort ${idx + 1}") },
                                            placeholder = { Text(if (idx == 0) "z.B. Max" else "z.B. Lisa") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (customOptionInputs.size > 2) {
                                            IconButton(onClick = { customOptionInputs.removeAt(idx) }) {
                                                Icon(Icons.Default.Close, contentDescription = "Entfernen", tint = TextMuted)
                                            }
                                        }
                                    }
                                }
                                if (customOptionInputs.size < 6) {
                                    TextButton(onClick = { customOptionInputs.add("") }) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Noch eine Antwort")
                                    }
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = { addCurrentBet() },
                            enabled = currentPendingBet() != null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("quick_bet_add_button")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Wette dazupacken & nächste tippen", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = draftBets.isNotEmpty()) {
                    Text(
                        text = "Hinzugefügte Wetten (${draftBets.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
            }

            itemsIndexed(draftBets) { index, draft ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = draft.question,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                draft.options.forEach { opt ->
                                    Surface(
                                        shape = CircleShape,
                                        color = NeonMintContainer
                                    ) {
                                        Text(
                                            text = opt,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NeonMint,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(onClick = { draftBets.removeAt(index) }) {
                            Icon(Icons.Default.Close, contentDescription = "Entfernen", tint = TextMuted)
                        }
                    }
                }
            }
        }
    }
}
