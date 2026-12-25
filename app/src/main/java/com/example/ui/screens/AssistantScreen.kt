package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CatatTheme
import com.example.ui.viewmodel.AssistantUiState

@Composable
fun AssistantScreen(
    assistantState: AssistantUiState,
    onSendMessage: (String) -> Unit,
    onNavigateRoute: (String) -> Unit,
    onPrepareSmartDraft: (String) -> Unit,
    onRefreshAiSessionAndRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val semantic = CatatTheme.semantic
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val quickPrompts = listOf(
        "Cara atur saldo awal bulan baru?",
        "Bedanya App Assistant & AI Auditor?",
        "Cara ekspor laporan PDF formal?",
        "Catat makan siang 30 ribu hari ini",
    )

    LaunchedEffect(assistantState.messages.size, assistantState.streamingText) {
        if (assistantState.messages.isNotEmpty()) {
            listState.animateScrollToItem(assistantState.messages.size - 1)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header distinguishing App Assistant from AI Financial Auditor (PRD 15.1)
        Surface(
            color = semantic.infoContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.SupportAgent,
                    contentDescription = "App Assistant",
                    tint = semantic.onInfoContainer,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Assistant (Panduan Aplikasi)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = semantic.onInfoContainer,
                    )
                    Text(
                        text = "Ditenagai Gemini 3.5 Flash-Lite cepat. Membantu navigasi, penjelasan fitur, & draf input (tidak mengubah data tanpa konfirmasi).",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.onInfoContainer,
                    )
                }
            }
        }

        // Chat messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(assistantState.messages, key = { it.id }) { msg ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start,
                ) {
                    Card(
                        modifier = Modifier.widthIn(max = 320.dp),
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (msg.isUser) 18.dp else 4.dp,
                            bottomEnd = if (msg.isUser) 4.dp else 18.dp,
                        ),
                        colors = CardDefaults.cardColors(
                            containerColor = if (msg.isUser) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (msg.isUser) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )

                            if (!msg.isUser && (msg.suggestedRoute != null || msg.draftPromptText != null)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                ) {
                                    msg.draftPromptText?.let { draftPrompt ->
                                        OutlinedButton(onClick = { onPrepareSmartDraft(draftPrompt) }) {
                                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Buka Pratinjau Transaksi", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    msg.suggestedRoute?.let { route ->
                                        val routeLabel = when (route) {
                                            "analisis" -> "Buka Analisis"
                                            "transaksi" -> "Buka Transaksi"
                                            "profil" -> "Buka Pengaturan"
                                            else -> "Buka Dashboard"
                                        }
                                        OutlinedButton(onClick = { onNavigateRoute(route) }) {
                                            Text(routeLabel, style = MaterialTheme.typography.labelSmall)
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (assistantState.isLoading) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (assistantState.streamingText.isBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text("Mengetik jawaban...", style = MaterialTheme.typography.bodySmall)
                                }
                            } else {
                                Text(assistantState.streamingText, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            assistantState.errorMessage?.let { err ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = semantic.expenseContainer),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onExpenseContainer,
                            )
                            if (assistantState.isAppCheckError) {
                                TextButton(
                                    onClick = onRefreshAiSessionAndRetry,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("refresh_appcheck_assistant_button"),
                                ) {
                                    Text(
                                        text = "Segarkan Sesi AI & Coba Lagi",
                                        color = semantic.onExpenseContainer,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick prompt chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickPrompts.forEach { prompt ->
                AssistChip(
                    onClick = { onSendMessage(prompt) },
                    label = { Text(prompt, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        // Message input bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Tanya panduan fitur atau siapkan transaksi...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("assistant_input_field"),
                )
                IconButton(
                    enabled = inputText.isNotBlank() && !assistantState.isLoading,
                    onClick = {
                        onSendMessage(inputText)
                        inputText = ""
                    },
                    modifier = Modifier.testTag("assistant_send_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Kirim pesan ke App Assistant",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
