package my.edu.um.floodwatch.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import my.edu.um.floodwatch.domain.model.ChatMessage
import my.edu.um.floodwatch.ui.components.PredictiveRiskBanner
import my.edu.um.floodwatch.ui.theme.UmGoldAccent
import my.edu.um.floodwatch.ui.theme.UmNavyDark
import my.edu.um.floodwatch.ui.theme.UmNavyPrimary

@Composable
fun AiAdvisorScreen(
    uiState: FloodWatchUiState,
    onRefreshSummary: () -> Unit,
    onAskQuestion: (String) -> Unit,
    onSetSimulatedRainfall: (Double) -> Unit
) {
    var inputQuestion by rememberSaveable { mutableStateOf("") }

    val quickQueries = listOf(
        "Is KL Gate passable for a sedan right now?",
        "Safest route from FSKTM to KK10?",
        "Is PASUM parking safe for motorcycles?",
        "Which UM gate is safest to exit right now?"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            // FR4.2 Smart Storm Summary Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = UmNavyDark),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(15.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = UmGoldAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Smart UM Storm Advisory",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (uiState.isGeminiConfigured && uiState.isOnline) {
                                            "Gemini 2.5 Flash Live • ${uiState.profile.commuteMode.shortLabel} Profile"
                                        } else {
                                            "Campus-Grounded NLP Fallback • ${uiState.profile.commuteMode.shortLabel} Profile"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = UmGoldAccent
                                    )
                                }
                            }
                            IconButton(onClick = onRefreshSummary) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh storm summary",
                                    tint = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        if (uiState.isSummaryLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    color = UmGoldAccent,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Synthesizing live UM campus reports...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFE2E8F0)
                                )
                            }
                        } else {
                            Text(
                                text = uiState.stormSummaryText.ifBlank {
                                    "• Monitoring 18 Universiti Malaya gates, faculties, and residential colleges."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFF1F5F9)
                            )
                        }
                    }
                }
            }

            // FR4.3 Predictive Flood Risk Alert & Demo Weather Trigger
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Thunderstorm,
                                contentDescription = null,
                                tint = UmNavyPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Predictive Rainfall Risk Trigger (Demo Weather)",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(
                            text = "Combines live Pantai Valley rainfall intensity with historical UM flood hotspots (30-min early warning threshold >= 18 mm/hr).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "Drizzle (4 mm/h)" to 4.0,
                                "Storm (22 mm/h)" to 22.0,
                                "Cloudburst (45 mm/h)" to 45.0
                            ).forEach { (label, mm) ->
                                val active = kotlin.math.abs(uiState.predictiveAdvisory.rainfallMmPerHour - mm) < 3.0
                                FilterChip(
                                    selected = active,
                                    onClick = { onSetSimulatedRainfall(mm) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = UmNavyPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        PredictiveRiskBanner(
                            advisory = uiState.predictiveAdvisory,
                            onClickDetails = {}
                        )
                    }
                }
            }

            // Quick Prompt Suggestion Chips
            item {
                Column {
                    Text(
                        text = "ASK UM FLOODWATCH Q&A ASSISTANT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        quickQueries.forEach { prompt ->
                            AssistChip(
                                onClick = { onAskQuestion(prompt) },
                                label = { Text(prompt) }
                            )
                        }
                    }
                }
            }

            // Chat Messages
            items(uiState.chatMessages, key = { it.id }) { msg ->
                ChatBubble(message = msg)
            }

            if (uiState.isChatResponding) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Checking live UM gates, road depths & sheltered walkways...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Bottom Chat Input Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                OutlinedTextField(
                    value = inputQuestion,
                    onValueChange = { inputQuestion = it },
                    placeholder = { Text("Ask e.g. 'Is KL Gate passable for a sedan?'") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = UmNavyPrimary,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (inputQuestion.isNotBlank()) {
                                onAskQuestion(inputQuestion)
                                inputQuestion = ""
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send question",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.isUser
    Column(
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = if (isUser) UmNavyPrimary else MaterialTheme.colorScheme.surface,
            border = if (isUser) null else BorderStroke(1.dp, Color(0xFFCBD5E1)),
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isUser) 14.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 14.dp
            ),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = message.sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) UmGoldAccent else UmNavyPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
