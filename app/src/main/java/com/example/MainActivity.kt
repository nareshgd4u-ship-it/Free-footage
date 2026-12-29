package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.model.ThemeMode
import com.example.ui.FootageFinderViewModel
import com.example.ui.components.DownloadFallbackDialog
import com.example.ui.components.FootageTopBar
import com.example.ui.components.MediaPreviewDialog
import com.example.ui.components.QualityDownloadSheet
import com.example.ui.screens.ScriptScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FootageFinderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val vm: FootageFinderViewModel = viewModel()
            val preferences by vm.preferences.collectAsStateWithLifecycle()
            val isDark = preferences.themeMode == ThemeMode.DARK

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.Transparent.toArgb())
                    } else {
                        SystemBarStyle.light(
                            Color.Transparent.toArgb(),
                            Color.Transparent.toArgb()
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.Transparent.toArgb())
                    } else {
                        SystemBarStyle.light(
                            Color.Transparent.toArgb(),
                            Color.Transparent.toArgb()
                        )
                    }
                )
            }

            FootageFinderTheme(darkTheme = isDark) {
                FootageFinderApp(vm = vm, isDarkMode = isDark)
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val Destinations = listOf(
    NavDestination(
        tab = AppTab.SCRIPT,
        labelRes = R.string.nav_script,
        selectedIcon = Icons.Rounded.Description,
        unselectedIcon = Icons.Outlined.Description,
        testTag = "nav_tab_script"
    ),
    NavDestination(
        tab = AppTab.SEARCH,
        labelRes = R.string.nav_search,
        selectedIcon = Icons.Rounded.Search,
        unselectedIcon = Icons.Outlined.Search,
        testTag = "nav_tab_search"
    ),
    NavDestination(
        tab = AppTab.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
)

@Composable
private fun FootageFinderApp(
    vm: FootageFinderViewModel,
    isDarkMode: Boolean
) {
    val currentTab by vm.currentTab.collectAsStateWithLifecycle()
    val preferences by vm.preferences.collectAsStateWithLifecycle()
    val scenes by vm.scenes.collectAsStateWithLifecycle()
    val cacheCount by vm.cacheCount.collectAsStateWithLifecycle()
    val scriptState by vm.scriptState.collectAsStateWithLifecycle()
    val searchState by vm.searchState.collectAsStateWithLifecycle()
    val settingsState by vm.settingsState.collectAsStateWithLifecycle()
    val previewItem by vm.previewItem.collectAsStateWithLifecycle()
    val downloadItem by vm.downloadItem.collectAsStateWithLifecycle()
    val showBatchSheet by vm.showBatchSheet.collectAsStateWithLifecycle()
    val downloadFallback by vm.downloadFallback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.toastMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back gesture clears multi-select first, then returns to Script tab.
    BackHandler(enabled = currentTab == AppTab.SEARCH && searchState.selectedItemIds.isNotEmpty()) {
        vm.clearSelection()
    }
    BackHandler(enabled = currentTab != AppTab.SCRIPT && searchState.selectedItemIds.isEmpty()) {
        vm.selectTab(AppTab.SCRIPT)
    }

    val doneCount = remember(scenes) { scenes.count { it.isDone } }
    val hasAnyApiKey = preferences.pexelsApiKey.isNotBlank() || preferences.pixabayApiKey.isNotBlank()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                )
            },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    FootageTopBar(
                        isDarkMode = isDarkMode,
                        doneCount = doneCount,
                        totalCount = scenes.size,
                        onToggleTheme = vm::toggleThemeMode
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        Destinations.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Destinations.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { vm.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Crossfade(targetState = currentTab, label = "tab_crossfade") { tab ->
                        when (tab) {
                            AppTab.SCRIPT -> ScriptScreen(
                                scriptState = scriptState,
                                scenes = scenes,
                                onInputModeChanged = vm::onScriptInputModeChanged,
                                onSceneFilterChanged = vm::onSceneFilterChanged,
                                onInputChanged = vm::onScriptInputChanged,
                                onSplitReplace = vm::splitAndReplaceScenes,
                                onAppendScenes = vm::appendScenesFromInput,
                                onGenerateAllKeywords = vm::generateKeywordsForAllPending,
                                onGenerateKeywordForScene = vm::generateKeywordForScene,
                                onUpdateSceneQuery = vm::updateSceneQuery,
                                onToggleDone = vm::toggleSceneDone,
                                onDeleteScene = vm::deleteScene,
                                onClearAllScenes = vm::clearAllScenes,
                                onSearchScene = vm::openSearchForScene
                            )

                            AppTab.SEARCH -> SearchScreen(
                                searchState = searchState,
                                hasAnyApiKey = hasAnyApiKey,
                                totalScenesCount = scenes.size,
                                onQueryChanged = vm::onSearchQueryChanged,
                                onSearchClick = vm::triggerSearch,
                                onMediaTypeChanged = vm::onMediaTypeChanged,
                                onOrientationChanged = vm::onOrientationChanged,
                                onSourceFilterChanged = vm::onSourceFilterChanged,
                                onPrevScene = vm::goToPreviousScene,
                                onNextScene = vm::goToNextScene,
                                onLoadMore = vm::loadMoreResults,
                                onPreviewItem = vm::openPreview,
                                onToggleSelectItem = vm::toggleSelectItem,
                                onSelectAll = vm::selectAllVisibleItems,
                                onClearSelection = vm::clearSelection,
                                onOpenBatchDownload = vm::openBatchDownloadSheet,
                                onDownloadItem = vm::openDownloadSheet,
                                onOpenUrl = vm::openExternalUrl,
                                onGoToSettings = { vm.selectTab(AppTab.SETTINGS) }
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                preferences = preferences,
                                settingsState = settingsState,
                                cacheCount = cacheCount,
                                onSaveKey = vm::saveApiKey,
                                onDeleteKey = vm::deleteApiKey,
                                onTestKey = vm::testApiKey,
                                onThemeModeSelected = vm::setThemeMode,
                                onClearCache = vm::clearCache
                            )
                        }
                    }
                }
            }
        }
    }

    previewItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = vm::closePreview,
            onDownloadClick = {
                vm.closePreview()
                vm.openDownloadSheet(item)
            },
            onOpenUrl = vm::openExternalUrl
        )
    }

    downloadItem?.let { item ->
        QualityDownloadSheet(
            item = item,
            activeSceneNumber = searchState.activeSceneNumber,
            activeKeyword = searchState.query,
            onDismiss = vm::closeDownloadSheet,
            onConfirmDownload = { option -> vm.startDownload(item, option) }
        )
    }

    if (showBatchSheet) {
        com.example.ui.components.BatchDownloadSheet(
            buildPreview = vm::buildBatchDownloadPreview,
            onDismiss = vm::closeBatchDownloadSheet,
            onConfirmBatchDownload = vm::startBatchDownload
        )
    }

    downloadFallback?.let { info ->
        DownloadFallbackDialog(
            info = info,
            onOpenInBrowser = { vm.openFallbackInBrowserAndMarkDone(info) },
            onDismiss = vm::dismissDownloadFallback
        )
    }
}
