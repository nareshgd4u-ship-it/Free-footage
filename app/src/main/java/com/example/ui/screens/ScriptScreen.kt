package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SceneEntity
import com.example.model.SceneListFilter
import com.example.model.ScriptInputMode
import com.example.model.toBengaliDigits
import com.example.ui.ScriptUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.PlusJakartaSansFontFamily

@Composable
fun ScriptScreen(
    scriptState: ScriptUiState,
    scenes: List<SceneEntity>,
    onInputModeChanged: (ScriptInputMode) -> Unit,
    onSceneFilterChanged: (SceneListFilter) -> Unit,
    onInputChanged: (String) -> Unit,
    onSplitReplace: () -> Unit,
    onAppendScenes: () -> Unit,
    onGenerateAllKeywords: () -> Unit,
    onGenerateKeywordForScene: (SceneEntity) -> Unit,
    onUpdateSceneQuery: (Long, String) -> Unit,
    onToggleDone: (SceneEntity) -> Unit,
    onDeleteScene: (Long) -> Unit,
    onClearAllScenes: () -> Unit,
    onSearchScene: (SceneEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    val semantic = LocalSemanticColors.current

    val pendingCount = remember(scenes) { scenes.count { !it.isDone } }
    val doneCount = remember(scenes) { scenes.count { it.isDone } }
    val filteredScenes = remember(scenes, scriptState.sceneFilter) {
        when (scriptState.sceneFilter) {
            SceneListFilter.ALL -> scenes
            SceneListFilter.PENDING -> scenes.filter { !it.isDone }
            SceneListFilter.DONE -> scenes.filter { it.isDone }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.confirm_clear_scenes_title)) },
            text = { Text(stringResource(R.string.confirm_clear_scenes_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearAllScenes()
                    },
                    modifier = Modifier.testTag("confirm_clear_scenes_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val isKeywordMode = scriptState.inputMode == ScriptInputMode.MULTI_KEYWORDS

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Mode switcher: Bengali Story vs Batch Keywords
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isKeywordMode,
                            onClick = { onInputModeChanged(ScriptInputMode.BENGALI_SCRIPT) },
                            label = { Text(stringResource(R.string.input_mode_script)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("mode_bengali_script")
                        )
                        FilterChip(
                            selected = isKeywordMode,
                            onClick = { onInputModeChanged(ScriptInputMode.MULTI_KEYWORDS) },
                            label = { Text(stringResource(R.string.input_mode_keywords)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.PlaylistAddCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("mode_multi_keywords")
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isKeywordMode) {
                                stringResource(R.string.keywords_header_title)
                            } else {
                                stringResource(R.string.script_header_title)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isKeywordMode) {
                                stringResource(R.string.keywords_header_subtitle)
                            } else {
                                stringResource(R.string.script_header_subtitle)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = scriptState.inputText,
                        onValueChange = onInputChanged,
                        label = {
                            Text(
                                if (isKeywordMode) {
                                    "ইংরেজি বা বাংলা কীওয়ার্ড তালিকা"
                                } else {
                                    stringResource(R.string.script_input_label)
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                if (isKeywordMode) {
                                    stringResource(R.string.keywords_input_placeholder)
                                } else {
                                    stringResource(R.string.script_input_placeholder)
                                }
                            )
                        },
                        minLines = 4,
                        maxLines = 9,
                        isError = scriptState.scriptError != null,
                        supportingText = scriptState.scriptError?.let { err -> { Text(err) } },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("script_input_field")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onSplitReplace,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("split_scenes_button")
                        ) {
                            Icon(
                                imageVector = if (isKeywordMode) {
                                    Icons.Outlined.PlaylistAddCheck
                                } else {
                                    Icons.Outlined.Splitscreen
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isKeywordMode) {
                                    stringResource(R.string.action_create_keyword_list)
                                } else {
                                    stringResource(R.string.action_split_scenes)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (scenes.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onAppendScenes,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("append_scenes_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.action_append_scenes),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("যোগ")
                            }
                        }
                    }
                }
            }
        }

        if (scenes.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(
                                R.string.scenes_section_title,
                                scenes.size.toBengaliDigits()
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        IconButton(
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.testTag("clear_all_scenes_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.action_clear_all_scenes),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    // Filter chips: All / Pending / Done
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = scriptState.sceneFilter == SceneListFilter.ALL,
                            onClick = { onSceneFilterChanged(SceneListFilter.ALL) },
                            label = {
                                Text(
                                    "${stringResource(R.string.scene_filter_all)} (${scenes.size.toBengaliDigits()})"
                                )
                            }
                        )
                        FilterChip(
                            selected = scriptState.sceneFilter == SceneListFilter.PENDING,
                            onClick = { onSceneFilterChanged(SceneListFilter.PENDING) },
                            label = {
                                Text(
                                    "${stringResource(R.string.scene_filter_pending)} (${pendingCount.toBengaliDigits()})"
                                )
                            }
                        )
                        FilterChip(
                            selected = scriptState.sceneFilter == SceneListFilter.DONE,
                            onClick = { onSceneFilterChanged(SceneListFilter.DONE) },
                            label = {
                                Text(
                                    "${stringResource(R.string.scene_filter_done)} (${doneCount.toBengaliDigits()})"
                                )
                            }
                        )
                    }

                    FilledTonalButton(
                        onClick = onGenerateAllKeywords,
                        enabled = !scriptState.isGeneratingAll,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("generate_all_keywords_button")
                    ) {
                        if (scriptState.isGeneratingAll) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ইংরেজি কীওয়ার্ড তৈরি হচ্ছে…")
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_generate_all_keywords))
                        }
                    }

                    AnimatedVisibility(visible = scriptState.aiNoticeError != null) {
                        Surface(
                            color = semantic.warningContainer,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = semantic.warning,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp)
                                )
                                Text(
                                    text = scriptState.aiNoticeError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.warning
                                )
                            }
                        }
                    }
                }
            }

            if (filteredScenes.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.CheckCircle,
                        title = "এই তালিকায় কোনো দৃশ্য নেই",
                        description = "অন্য ফিল্টার বেছে নিয়ে বাকি দৃশ্যগুলো দেখুন।"
                    )
                }
            } else {
                items(items = filteredScenes, key = { it.id }) { scene ->
                    SceneCard(
                        scene = scene,
                        isGenerating = scene.id in scriptState.generatingSceneIds,
                        hasAiFailure = scene.id in scriptState.failedSceneIds,
                        onQueryChanged = { onUpdateSceneQuery(scene.id, it) },
                        onSuggestKeyword = { onGenerateKeywordForScene(scene) },
                        onToggleDone = { onToggleDone(scene) },
                        onDelete = { onDeleteScene(scene.id) },
                        onSearchClick = { onSearchScene(scene) }
                    )
                }
            }
        } else {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Description,
                    title = stringResource(R.string.empty_scenes_title),
                    description = if (isKeywordMode) {
                        "উপরের বক্সে একাধিক ইংরেজি বা বাংলা কীওয়ার্ড কমা (,) বা নতুন লাইনে লিখে \"কীওয়ার্ড তালিকা তৈরি করুন\" বোতামে ট্যাপ করুন।"
                    } else {
                        stringResource(R.string.empty_scenes_desc)
                    }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SceneCard(
    scene: SceneEntity,
    isGenerating: Boolean,
    hasAiFailure: Boolean,
    onQueryChanged: (String) -> Unit,
    onSuggestKeyword: () -> Unit,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit,
    onSearchClick: () -> Unit
) {
    val semantic = LocalSemanticColors.current
    var localQuery by remember(scene.id) { mutableStateOf(scene.englishQuery) }
    LaunchedEffect(scene.englishQuery) {
        if (scene.englishQuery != localQuery) {
            localQuery = scene.englishQuery
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            width = if (scene.isDone) 1.5.dp else 1.dp,
            color = if (scene.isDone) {
                semantic.success.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scene_card_${scene.sceneNumber}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape
                    ) {
                        Text(
                            text = stringResource(
                                R.string.scene_badge_format,
                                scene.sceneNumber.toBengaliDigits()
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Surface(
                        onClick = onToggleDone,
                        color = if (scene.isDone) {
                            semantic.successContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("scene_done_toggle_${scene.sceneNumber}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (scene.isDone) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.RadioButtonUnchecked
                                },
                                contentDescription = if (scene.isDone) {
                                    stringResource(R.string.action_mark_pending)
                                } else {
                                    stringResource(R.string.action_mark_done)
                                },
                                tint = if (scene.isDone) {
                                    semantic.success
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (scene.isDone) {
                                    stringResource(R.string.scene_status_done)
                                } else {
                                    stringResource(R.string.scene_status_pending)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (scene.isDone) {
                                    semantic.success
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_scene_${scene.sceneNumber}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "দৃশ্য মুছুন",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = scene.bengaliText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = localQuery,
                onValueChange = {
                    localQuery = it
                    onQueryChanged(it)
                },
                label = { Text(stringResource(R.string.scene_query_label)) },
                placeholder = { Text(stringResource(R.string.scene_query_placeholder)) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = PlusJakartaSansFontFamily
                ),
                singleLine = true,
                isError = hasAiFailure && localQuery.isBlank(),
                supportingText = if (hasAiFailure && localQuery.isBlank()) {
                    { Text("কীওয়ার্ড তৈরি করা যায়নি — নিজে ইংরেজি কীওয়ার্ড লিখুন।") }
                } else null,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scene_query_input_${scene.sceneNumber}")
            )

            if (scene.lastDownloadedFile.isNotBlank()) {
                Text(
                    text = "ডাউনলোড: ${scene.lastDownloadedFile}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = PlusJakartaSansFontFamily
                    ),
                    color = semantic.success,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onSuggestKeyword,
                    enabled = !isGenerating,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("suggest_scene_keyword_${scene.sceneNumber}")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_suggest_keyword))
                }

                Button(
                    onClick = onSearchClick,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("search_scene_button_${scene.sceneNumber}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_search_scene),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
