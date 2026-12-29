package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppPreferences
import com.example.model.KeyTestStatus
import com.example.model.MediaSource
import com.example.model.ThemeMode
import com.example.model.toBengaliDigits
import com.example.ui.SettingsUiState
import com.example.ui.components.ApiErrorBanner
import com.example.ui.components.SourceBadge
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.PlusJakartaSansFontFamily

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    settingsState: SettingsUiState,
    cacheCount: Int,
    onSaveKey: (MediaSource, String) -> Unit,
    onDeleteKey: (MediaSource) -> Unit,
    onTestKey: (MediaSource, String) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            ApiKeyCard(
                source = MediaSource.PEXELS,
                title = stringResource(R.string.pexels_key_title),
                helper = stringResource(R.string.pexels_key_helper),
                savedKey = preferences.pexelsApiKey,
                testStatus = settingsState.pexelsTestStatus,
                onSave = { onSaveKey(MediaSource.PEXELS, it) },
                onDelete = { onDeleteKey(MediaSource.PEXELS) },
                onTest = { onTestKey(MediaSource.PEXELS, it) }
            )
        }

        item {
            ApiKeyCard(
                source = MediaSource.PIXABAY,
                title = stringResource(R.string.pixabay_key_title),
                helper = stringResource(R.string.pixabay_key_helper),
                savedKey = preferences.pixabayApiKey,
                testStatus = settingsState.pixabayTestStatus,
                onSave = { onSaveKey(MediaSource.PIXABAY, it) },
                onDelete = { onDeleteKey(MediaSource.PIXABAY) },
                onTest = { onTestKey(MediaSource.PIXABAY, it) }
            )
        }

        // Theme Selector
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_appearance_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isLight = preferences.themeMode == ThemeMode.LIGHT
                        Surface(
                            onClick = { onThemeModeSelected(ThemeMode.LIGHT) },
                            color = if (isLight) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(
                                if (isLight) 1.5.dp else 1.dp,
                                if (isLight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("theme_light_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LightMode,
                                    contentDescription = null,
                                    tint = if (isLight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.theme_light_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isLight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            onClick = { onThemeModeSelected(ThemeMode.DARK) },
                            color = if (!isLight) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(
                                if (!isLight) 1.5.dp else 1.dp,
                                if (!isLight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("theme_dark_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DarkMode,
                                    contentDescription = null,
                                    tint = if (!isLight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.theme_dark_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (!isLight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // 24h Cache Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cached,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_cache_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(
                                    R.string.settings_cache_count_format,
                                    cacheCount.toBengaliDigits()
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onClearCache,
                        enabled = cacheCount > 0,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("clear_cache_button")
                    ) {
                        Text(stringResource(R.string.action_clear_cache))
                    }
                }
            }
        }

        // Gemini Info Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.settings_ai_info_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = stringResource(R.string.settings_ai_info_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun ApiKeyCard(
    source: MediaSource,
    title: String,
    helper: String,
    savedKey: String,
    testStatus: KeyTestStatus,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onTest: (String) -> Unit
) {
    val semantic = LocalSemanticColors.current
    var draftKey by remember(source) { mutableStateOf(savedKey) }
    var visible by remember(source) { mutableStateOf(false) }

    LaunchedEffect(savedKey) {
        draftKey = savedKey
    }

    val hasSaved = savedKey.isNotBlank()

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourceBadge(source)
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Surface(
                    color = if (hasSaved) {
                        semantic.successContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    shape = CircleShape
                ) {
                    Text(
                        text = if (hasSaved) {
                            stringResource(R.string.key_status_saved)
                        } else {
                            stringResource(R.string.key_status_not_set)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasSaved) {
                            semantic.success
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            OutlinedTextField(
                value = draftKey,
                onValueChange = { draftKey = it },
                placeholder = { Text(stringResource(R.string.api_key_placeholder)) },
                supportingText = { Text(helper) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = PlusJakartaSansFontFamily
                ),
                visualTransformation = if (visible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(
                        onClick = { visible = !visible },
                        modifier = Modifier.testTag("${source.slug}_toggle_visibility")
                    ) {
                        Icon(
                            imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (visible) {
                                stringResource(R.string.action_hide_key)
                            } else {
                                stringResource(R.string.action_show_key)
                            }
                        )
                    }
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${source.slug}_api_key_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onSave(draftKey) },
                    enabled = draftKey.isNotBlank(),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${source.slug}_save_key_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save_key))
                }

                FilledTonalButton(
                    onClick = { onTest(draftKey) },
                    enabled = draftKey.isNotBlank() && testStatus !is KeyTestStatus.Testing,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${source.slug}_test_key_button")
                ) {
                    if (testStatus is KeyTestStatus.Testing) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_test_key))
                }

                IconButton(
                    onClick = {
                        draftKey = ""
                        onDelete()
                    },
                    enabled = hasSaved || draftKey.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("${source.slug}_delete_key_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete_key),
                        tint = if (hasSaved || draftKey.isNotBlank()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }
            }

            when (testStatus) {
                KeyTestStatus.Idle -> Unit
                KeyTestStatus.Testing -> {
                    Text(
                        text = stringResource(R.string.key_status_testing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                KeyTestStatus.Valid -> {
                    Surface(
                        color = semantic.successContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = semantic.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.key_status_valid),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.success
                            )
                        }
                    }
                }

                is KeyTestStatus.Failed -> {
                    ApiErrorBanner(error = testStatus.error)
                }
            }
        }
    }
}
