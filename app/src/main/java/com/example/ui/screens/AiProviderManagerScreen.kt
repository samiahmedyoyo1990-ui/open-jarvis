package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.model.AiProviderConfig
import com.example.ai.model.AiProviderType
import com.example.ai.security.SecureApiKeyStorage
import com.example.ui.JarvisViewModel
import com.example.ui.components.CyberCard
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.RedAlert

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiProviderManagerScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val allConfigs by viewModel.allAiConfigs.collectAsStateWithLifecycle()
    val activeConfig by viewModel.activeAiConfig.collectAsStateWithLifecycle()

    val providerOptions = remember(allConfigs) {
        val defaults = AiProviderConfig.defaultConfigs()
        listOf(
            AiProviderType.GOOGLE_GEMINI,
            AiProviderType.OPEN_ROUTER,
            AiProviderType.FIREBASE_AI
        ).mapNotNull { type ->
            allConfigs.firstOrNull { it.type == type } ?: defaults.firstOrNull { it.type == type }
        }
    }

    var hasUserInteracted by remember { mutableStateOf(false) }
    var selectedProviderId by remember { mutableStateOf(activeConfig.id) }
    val selectedConfig = remember(providerOptions, selectedProviderId) {
        providerOptions.firstOrNull { it.id == selectedProviderId } ?: providerOptions.first()
    }

    var apiKeyInput by remember {
        mutableStateOf(viewModel.getSavedApiKey(selectedConfig.id).orEmpty())
    }
    var modelInput by remember {
        mutableStateOf(selectedConfig.selectedModel.ifBlank { selectedConfig.type.defaultModel })
    }
    var showApiKey by remember { mutableStateOf(false) }
    var providerDropdownExpanded by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var confirmationMessage by remember { mutableStateOf<String?>(null) }
    var maskedSavedKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeConfig.id, allConfigs) {
        if (!hasUserInteracted) {
            val initialConfig = providerOptions.firstOrNull { it.id == activeConfig.id }
                ?: providerOptions.first()
            selectedProviderId = initialConfig.id
            apiKeyInput = viewModel.getSavedApiKey(initialConfig.id).orEmpty()
            modelInput = initialConfig.selectedModel.ifBlank { initialConfig.type.defaultModel }
        }
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = JarvisTheme.config.primaryAccent,
        unfocusedBorderColor = JarvisTheme.config.borderGlow,
        focusedTextColor = JarvisTheme.config.textPrimary,
        unfocusedTextColor = JarvisTheme.config.textPrimary,
        focusedLabelColor = JarvisTheme.config.primaryAccent,
        unfocusedLabelColor = JarvisTheme.config.textSecondary
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisTheme.config.backgroundColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_providers_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = JarvisTheme.config.primaryAccent
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "AI PROVIDERS",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = JarvisTheme.config.primaryAccent,
                    letterSpacing = 1.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            CyberCard(
                glowColor = JarvisTheme.config.primaryAccent,
                backgroundColor = JarvisTheme.config.cardBg,
                cornerRadius = 14.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // (a) Provider selector dropdown
                    ExposedDropdownMenuBox(
                        expanded = providerDropdownExpanded,
                        onExpandedChange = { providerDropdownExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = providerDisplayName(selectedConfig.type),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("প্রোভাইডার") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = providerDropdownExpanded)
                            },
                            singleLine = true,
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                                .testTag("ai_provider_dropdown"),
                            colors = textFieldColors
                        )
                        ExposedDropdownMenu(
                            expanded = providerDropdownExpanded,
                            onDismissRequest = { providerDropdownExpanded = false }
                        ) {
                            providerOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(providerDisplayName(option.type)) },
                                    onClick = {
                                        hasUserInteracted = true
                                        selectedProviderId = option.id
                                        apiKeyInput = viewModel.getSavedApiKey(option.id).orEmpty()
                                        modelInput = option.selectedModel.ifBlank { option.type.defaultModel }
                                        errorMessage = null
                                        confirmationMessage = null
                                        maskedSavedKey = null
                                        providerDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // (b) API Key input (password-style)
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = {
                            hasUserInteracted = true
                            apiKeyInput = it
                            errorMessage = null
                        },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showApiKey) "Hide API Key" else "Show API Key",
                                    tint = JarvisTheme.config.primaryAccent
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_api_key_input"),
                        colors = textFieldColors
                    )

                    // (c) Model name input
                    OutlinedTextField(
                        value = modelInput,
                        onValueChange = {
                            hasUserInteracted = true
                            modelInput = it
                        },
                        label = { Text("Model Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_model_name_input"),
                        colors = textFieldColors
                    )

                    // (d) Save button
                    Button(
                        onClick = {
                            hasUserInteracted = true
                            val normalizedKey = SecureApiKeyStorage.normalizeKey(apiKeyInput)
                            if (SecureApiKeyStorage.hasInternalWhitespace(normalizedKey)) {
                                errorMessage = "API Key-এর ভেতরে স্পেস বা নতুন লাইন রয়েছে। অনুগ্রহ করে মাঝের স্পেস মুছে সঠিক কী দিন।"
                                confirmationMessage = null
                                maskedSavedKey = null
                                return@Button
                            }

                            val resolvedModel = modelInput.trim().ifBlank { selectedConfig.type.defaultModel }
                            val updatedConfig = selectedConfig.copy(selectedModel = resolvedModel)
                            apiKeyInput = normalizedKey
                            modelInput = resolvedModel

                            viewModel.saveAiProviderConfig(updatedConfig, normalizedKey)
                            viewModel.setActiveAiProvider(updatedConfig.id)

                            errorMessage = null
                            confirmationMessage = "সংরক্ষিত হয়েছে"
                            val persistedKey = viewModel.getSavedApiKey(updatedConfig.id) ?: normalizedKey
                            maskedSavedKey = persistedKey
                                .takeIf { it.isNotBlank() }
                                ?.let { SecureApiKeyStorage.maskKey(it) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisTheme.config.primaryAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ai_provider_save_button")
                    ) {
                        Text(
                            text = "সংরক্ষণ করুন",
                            fontWeight = FontWeight.Bold,
                            color = JarvisTheme.config.backgroundColor
                        )
                    }

                    if (errorMessage != null) {
                        Surface(
                            color = RedAlert.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                fontSize = 12.sp,
                                color = RedAlert,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (confirmationMessage != null) {
                        Surface(
                            color = NeonEmerald.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = confirmationMessage!!,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NeonEmerald
                                )
                                if (maskedSavedKey != null) {
                                    Text(
                                        text = "সংরক্ষিত Key: $maskedSavedKey",
                                        fontSize = 12.sp,
                                        color = JarvisTheme.config.textPrimary,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun providerDisplayName(type: AiProviderType): String = when (type) {
    AiProviderType.GOOGLE_GEMINI -> "Google Gemini"
    AiProviderType.OPEN_ROUTER -> "OpenRouter"
    AiProviderType.FIREBASE_AI -> "Firebase AI"
    AiProviderType.CUSTOM_OPENAI -> type.displayName
}
