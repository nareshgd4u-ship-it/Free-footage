package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.MediaItem
import com.example.model.MediaType
import com.example.model.OrientationFilter
import com.example.model.SourceFilter
import com.example.model.formatDuration
import com.example.model.toBengaliDigits
import com.example.ui.SearchUiState
import com.example.ui.components.ApiErrorBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SourceBadge
import com.example.ui.theme.PlusJakartaSansFontFamily

@Composable
fun SearchScreen(
    searchState: SearchUiState,
    hasAnyApiKey: Boolean,
    totalScenesCount: Int,
    onQueryChanged: (String) -> Unit,
    onSearchClick: (forceRefresh: Boolean) -> Unit,
    onMediaTypeChanged: (MediaType) -> Unit,
    onOrientationChanged: (OrientationFilter) -> Unit,
    onSourceFilterChanged: (SourceFilter) -> Unit,
    onPrevScene: () -> Unit,
    onNextScene: () -> Unit,
    onLoadMore: () -> Unit,
    onPreviewItem: (MediaItem) -> Unit,
    onToggleSelectItem: (MediaItem) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenBatchDownload: () -> Unit,
    onDownloadItem: (MediaItem) -> Unit,
    onOpenUrl: (String) -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = searchState.items.chunked(2)
    val selectedIds = searchState.selectedItemIds
    val hasSelection = selectedIds.isNotEmpty()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = if (hasSelection) 96.dp else 18.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!hasAnyApiKey) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Key,
                        title = stringResource(R.string.search_no_key_title),
                        description = stringResource(R.string.search_no_key_desc),
                        actionLabel = stringResource(R.string.action_go_to_settings),
                        onAction = onGoToSettings,
                        actionTestTag = "search_no_key_settings_button"
                    )
                }
            }

            // Active Scene & Query Box
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (searchState.activeSceneNumber != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.search_active_scene_label,
                                                searchState.activeSceneNumber.toBengaliDigits()
                                            ) + if (totalScenesCount > 0) {
                                                " / ${totalScenesCount.toBengaliDigits()}"
                                            } else "",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (totalScenesCount > 1) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                IconButton(
                                                    onClick = onPrevScene,
                                                    modifier = Modifier.testTag("prev_scene_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                        contentDescription = stringResource(R.string.action_prev_scene),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = onNextScene,
                                                    modifier = Modifier.testTag("next_scene_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                        contentDescription = stringResource(R.string.action_next_scene),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = searchState.activeSceneText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchState.query,
                                onValueChange = onQueryChanged,
                                label = { Text("কীওয়ার্ড (ইংরেজি বা বাংলা)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { onSearchClick(false) }
                                ),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = PlusJakartaSansFontFamily
                                ),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("search_query_field")
                            )

                            Button(
                                onClick = { onSearchClick(false) },
                                enabled = !searchState.isLoading,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("search_execute_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = stringResource(R.string.action_search_now),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { onSearchClick(true) },
                                enabled = !searchState.isLoading && searchState.query.isNotBlank(),
                                modifier = Modifier.testTag("search_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.action_refresh_no_cache)
                                )
                            }
                        }

                        // Filter Chips: Type
                        FilterChipRow(label = stringResource(R.string.filter_type_label)) {
                            FilterChip(
                                selected = searchState.mediaType == MediaType.VIDEO,
                                onClick = { onMediaTypeChanged(MediaType.VIDEO) },
                                label = { Text(stringResource(R.string.filter_video)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Videocam,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("filter_type_video")
                            )
                            FilterChip(
                                selected = searchState.mediaType == MediaType.PHOTO,
                                onClick = { onMediaTypeChanged(MediaType.PHOTO) },
                                label = { Text(stringResource(R.string.filter_photo)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("filter_type_photo")
                            )
                        }

                        // Filter Chips: Orientation (includes ALL first!)
                        FilterChipRow(label = stringResource(R.string.filter_orientation_label)) {
                            FilterChip(
                                selected = searchState.orientation == OrientationFilter.ALL,
                                onClick = { onOrientationChanged(OrientationFilter.ALL) },
                                label = { Text(stringResource(R.string.filter_orientation_all)) },
                                modifier = Modifier.testTag("filter_orientation_all")
                            )
                            FilterChip(
                                selected = searchState.orientation == OrientationFilter.LANDSCAPE,
                                onClick = { onOrientationChanged(OrientationFilter.LANDSCAPE) },
                                label = { Text(stringResource(R.string.filter_landscape)) },
                                modifier = Modifier.testTag("filter_orientation_landscape")
                            )
                            FilterChip(
                                selected = searchState.orientation == OrientationFilter.PORTRAIT,
                                onClick = { onOrientationChanged(OrientationFilter.PORTRAIT) },
                                label = { Text(stringResource(R.string.filter_portrait)) },
                                modifier = Modifier.testTag("filter_orientation_portrait")
                            )
                            FilterChip(
                                selected = searchState.orientation == OrientationFilter.SQUARE,
                                onClick = { onOrientationChanged(OrientationFilter.SQUARE) },
                                label = { Text(stringResource(R.string.filter_square)) },
                                modifier = Modifier.testTag("filter_orientation_square")
                            )
                        }

                        // Filter Chips: Source
                        FilterChipRow(label = stringResource(R.string.filter_source_label)) {
                            FilterChip(
                                selected = searchState.sourceFilter == SourceFilter.PEXELS,
                                onClick = { onSourceFilterChanged(SourceFilter.PEXELS) },
                                label = { Text(stringResource(R.string.filter_pexels)) },
                                modifier = Modifier.testTag("filter_source_pexels")
                            )
                            FilterChip(
                                selected = searchState.sourceFilter == SourceFilter.PIXABAY,
                                onClick = { onSourceFilterChanged(SourceFilter.PIXABAY) },
                                label = { Text(stringResource(R.string.filter_pixabay)) },
                                modifier = Modifier.testTag("filter_source_pixabay")
                            )
                            FilterChip(
                                selected = searchState.sourceFilter == SourceFilter.BOTH,
                                onClick = { onSourceFilterChanged(SourceFilter.BOTH) },
                                label = { Text(stringResource(R.string.filter_both)) },
                                modifier = Modifier.testTag("filter_source_both")
                            )
                        }

                        if (searchState.mediaType == MediaType.VIDEO &&
                            searchState.orientation != OrientationFilter.ALL &&
                            (searchState.sourceFilter == SourceFilter.PIXABAY ||
                                searchState.sourceFilter == SourceFilter.BOTH)
                        ) {
                            Text(
                                text = stringResource(R.string.pixabay_orientation_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Helpful translation / fallback notice
            searchState.infoNotice?.let { notice ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Loading State
            if (searchState.isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = if (searchState.isTranslatingQuery) {
                                    "বাংলা থেকে ইংরেজি কীওয়ার্ড বানানো হচ্ছে…"
                                } else {
                                    "আসল ফুটেজ খোঁজা হচ্ছে…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                searchState.error?.let { err ->
                    item {
                        ApiErrorBanner(
                            error = err,
                            onGoToSettings = onGoToSettings
                        )
                    }
                }

                if (searchState.partialErrors.isNotEmpty()) {
                    items(searchState.partialErrors) { partialErr ->
                        ApiErrorBanner(
                            error = partialErr,
                            onGoToSettings = onGoToSettings
                        )
                    }
                }

                if (searchState.items.isNotEmpty()) {
                    // Selection or summary bar
                    item {
                        if (hasSelection) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.selected_count_format,
                                            selectedIds.size.toBengaliDigits()
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = onSelectAll,
                                            modifier = Modifier.testTag("select_all_button")
                                        ) {
                                            Text(stringResource(R.string.action_select_all))
                                        }
                                        IconButton(
                                            onClick = onClearSelection,
                                            modifier = Modifier.testTag("clear_selection_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.action_clear_selection)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.results_count_format,
                                            searchState.items.size.toBengaliDigits()
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (searchState.fromCache) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = CircleShape
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Cached,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.cache_hit_badge),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.multiselect_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 2-Column Grid Rows
                    items(rows) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { mediaItem ->
                                val orderIndex = selectedIds.indexOf(mediaItem.id)
                                MediaResultCard(
                                    item = mediaItem,
                                    selectionOrder = if (orderIndex >= 0) orderIndex + 1 else null,
                                    onPreviewClick = { onPreviewItem(mediaItem) },
                                    onToggleSelect = { onToggleSelectItem(mediaItem) },
                                    onDownloadClick = { onDownloadItem(mediaItem) },
                                    onOpenSourcePage = { onOpenUrl(mediaItem.pageUrl) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    if (searchState.hasMore) {
                        item {
                            OutlinedButton(
                                onClick = onLoadMore,
                                enabled = !searchState.isLoadingMore,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("load_more_button")
                            ) {
                                if (searchState.isLoadingMore) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_loading_more))
                                } else {
                                    Text(
                                        text = stringResource(R.string.action_load_more),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                            }
                        }
                    }
                } else if (!searchState.hasSearchedOnce && hasAnyApiKey) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.Search,
                            title = stringResource(R.string.search_empty_prompt_title),
                            description = stringResource(R.string.search_empty_prompt_desc)
                        )
                    }
                }
            }
        }

        // Floating Batch Download Action Bar
        AnimatedVisibility(
            visible = hasSelection,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .widthIn(max = 560.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = MaterialTheme.shapes.large,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onClearSelection,
                            modifier = Modifier.testTag("floating_clear_selection")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_clear_selection),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Text(
                            text = "${selectedIds.size.toBengaliDigits()}টি সিলেক্ট",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Button(
                        onClick = onOpenBatchDownload,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onPrimary,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("batch_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                R.string.action_batch_download_format,
                                selectedIds.size.toBengaliDigits()
                            ),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipRow(
    label: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaResultCard(
    item: MediaItem,
    selectionOrder: Int?,
    onPreviewClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onDownloadClick: () -> Unit,
    onOpenSourcePage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSelected = selectionOrder != null
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .combinedClickable(
                        onClick = onPreviewClick,
                        onLongClick = onToggleSelect
                    )
                    .testTag("media_preview_${item.id}")
            ) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.creatorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    )
                }

                SourceBadge(
                    source = item.source,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )

                // Multi-select checkbox button (48dp touch target!)
                IconButton(
                    onClick = onToggleSelect,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("select_item_${item.id}")
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = selectionOrder.toBengaliDigits(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = "সিলেক্ট করুন",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (item.type == MediaType.VIDEO) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.action_preview),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    if (item.durationSeconds != null && item.durationSeconds > 0) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = formatDuration(item.durationSeconds),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.creator_label, item.creatorName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (item.width > 0 && item.height > 0) {
                        Text(
                            text = "${item.width}×${item.height}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = PlusJakartaSansFontFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    TextButton(
                        onClick = onOpenSourcePage,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("source_link_${item.id}")
                    ) {
                        Text(
                            text = stringResource(R.string.action_open_source_page),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Button(
                    onClick = onDownloadClick,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("download_item_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_download),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
