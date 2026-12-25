package com.creuzerm.thermalbanner.icons.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.creuzerm.thermalbanner.icons.ai.AiBackendMode
import com.creuzerm.thermalbanner.icons.ai.AiModelRegistry
import com.creuzerm.thermalbanner.icons.ai.LanApiType
import com.creuzerm.thermalbanner.icons.ai.LanUrlPolicy
import com.creuzerm.thermalbanner.icons.data.IndexedIcon

private val CompanionColorScheme = lightColorScheme(
    primary = Color(0xFF143D59),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E6F2),
    onPrimaryContainer = Color(0xFF0A2233),
    secondary = Color(0xFFD9910D),
    onSecondary = Color.White,
    background = Color(0xFFF6F7F9),
    surface = Color.White,
    surfaceVariant = Color(0xFFEAEFF4)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanionApp(
    viewModel: CompanionViewModel,
    onPickZipPack: () -> Unit,
    onPickCustomModel: () -> Unit,
    onConfirmPickedIcon: (IndexedIcon) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    MaterialTheme(colorScheme = CompanionColorScheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = Color.White
                    ),
                    title = {
                        Column {
                            Text(
                                if (state.isPickerMode) "Pick Icon for Thermal Banner" else "Thermal Banner Icons",
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${state.totalIndexedIcons} icons indexed • ${state.cachedIcons.size} cached",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFBFD7EA)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Rounded.Search, null) },
                        label = { Text("Browse") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Rounded.Storage, null) },
                        label = { Text("Cache") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Rounded.Memory, null) },
                        label = { Text("Local AI") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Rounded.Info, null) },
                        label = { Text("Licenses") }
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                state.statusMessage?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            Text(
                                msg,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp)
                            )
                            IconButton(
                                onClick = viewModel::dismissStatusMessage,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss message",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                when (selectedTab) {
                    0 -> BrowseTab(
                        state = state,
                        onQueryChange = viewModel::updateSearchQuery,
                        onRunRegularSearch = viewModel::runRegularSearchNow,
                        onSelectLibrary = viewModel::selectLibraryFilter,
                        onExpandThemeAi = { viewModel.expandSearchWithAi() },
                        onSelectAiKeyword = viewModel::selectAiKeyword,
                        onSelectIcon = viewModel::selectIcon,
                        onClearSelected = viewModel::clearSelectedIcon,
                        onTogglePin = viewModel::togglePinned,
                        onInspectAi = viewModel::inspectSelectedIconWithAi,
                        onConfirmPick = onConfirmPickedIcon
                    )
                    1 -> CacheTab(
                        state = state,
                        onSelectIcon = {
                            viewModel.selectIcon(it)
                            selectedTab = 0
                        },
                        onTogglePin = viewModel::togglePinned,
                        onClearUnpinned = viewModel::clearUnpinnedCache,
                        onImportZip = onPickZipPack
                    )
                    2 -> LocalAiTab(
                        state = state,
                        onModeChange = viewModel::updateAiMode,
                        onAutoInspectChange = viewModel::updateAutoInspect,
                        onDownloadPreset = viewModel::downloadPresetModel,
                        onSelectModel = viewModel::selectModelFile,
                        onDeleteModel = viewModel::deleteModel,
                        onPickCustomModel = onPickCustomModel,
                        onUpdateLanConfig = viewModel::updateLanConfig
                    )
                    3 -> LicensesTab(state = state)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowseTab(
    state: CompanionUiState,
    onQueryChange: (String) -> Unit,
    onRunRegularSearch: () -> Unit,
    onSelectLibrary: (String?) -> Unit,
    onExpandThemeAi: () -> Unit,
    onSelectAiKeyword: (String) -> Unit,
    onSelectIcon: (IndexedIcon) -> Unit,
    onClearSelected: () -> Unit,
    onTogglePin: (String) -> Unit,
    onInspectAi: () -> Unit,
    onConfirmPick: (IndexedIcon) -> Unit
) {
    val focusManager = LocalFocusManager.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQueryChange,
            label = { Text("Search icons or banner theme (e.g. dog, crown, party)") },
            singleLine = false,
            maxLines = 3,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Keyword search") },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    onRunRegularSearch()
                }
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            SearchActionButton(
                active = !state.isAiSearchActive,
                enabled = true,
                onClick = {
                    focusManager.clearFocus()
                    onRunRegularSearch()
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Regular Search", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SearchActionButton(
                active = state.isAiSearchActive,
                enabled = !state.isExpandingTheme && state.searchQuery.isNotBlank(),
                onClick = {
                    focusManager.clearFocus()
                    onExpandThemeAi()
                },
                modifier = Modifier.weight(1f)
            ) {
                if (state.isExpandingTheme) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("AI Search", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.selectedLibraryId == null,
                onClick = { onSelectLibrary(null) },
                label = { Text("All (${state.totalIndexedIcons})") }
            )
            state.libraries.forEach { lib ->
                FilterChip(
                    selected = state.selectedLibraryId == lib.libraryId,
                    onClick = { onSelectLibrary(lib.libraryId) },
                    label = { Text("${lib.displayName} (${lib.iconCount})") }
                )
            }
        }

        if (state.isSearching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (state.searchQuery.isNotBlank()) {
            val summaryText = when {
                state.isAiSearchActive ->
                    "${state.searchResults.size} results (Regular + AI: ${state.aiExpandedKeywords.joinToString(", ")})"
                state.offlineRelatedTerms.isNotEmpty() ->
                    "${state.searchResults.size} offline results for \"${state.searchQuery}\" (related: ${state.offlineRelatedTerms.joinToString(", ")})"
                state.usedBroadMatch ->
                    "${state.searchResults.size} offline results matching words in \"${state.searchQuery}\""
                else ->
                    "${state.searchResults.size} offline keyword match(es) for \"${state.searchQuery}\""
            }
            Text(
                text = summaryText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.isAiSearchActive && state.aiExpandedKeywords.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.aiExpandedKeywords.forEach { kw ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                focusManager.clearFocus()
                                onSelectAiKeyword(kw)
                            },
                            label = { Text(kw) }
                        )
                    }
                }
            }
        }

        state.selectedIcon?.let { selected ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                state.isFetchingIcon -> CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                state.selectedPreviewBitmap != null -> Image(
                                    bitmap = state.selectedPreviewBitmap.asImageBitmap(),
                                    contentDescription = selected.displayName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(selected.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${selected.libraryId} • ${selected.licenseSpdx}", style = MaterialTheme.typography.bodySmall)
                            selected.author?.let { auth ->
                                Text("Author: $auth", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "Category: ${selected.category}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(onClick = { onTogglePin(selected.iconId) }) {
                            Icon(
                                if (selected.cached?.pinned == true) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Pin favorite"
                            )
                        }
                        IconButton(onClick = onClearSelected) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                        }
                    }

                    state.aiReview?.let { review ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    "AI Printability: ${review.thermalScore}/100 • Style: ${review.recommendedStyle} • ${review.safetyFlag}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(review.summary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onInspectAi,
                            enabled = !state.isFetchingIcon && !state.isInspectingAi && selected.cached != null
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isInspectingAi) "Inspecting..." else "Inspect with AI")
                        }
                        Button(
                            onClick = { onConfirmPick(selected) },
                            enabled = !state.isFetchingIcon && selected.cached != null
                        ) {
                            Icon(Icons.Rounded.Check, null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isPickerMode) "Use in Banner Printer" else "Share Icon")
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (!state.isSearching && state.searchResults.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (state.searchQuery.isNotBlank()) {
                                "No icons matched \"${state.searchQuery}\""
                            } else {
                                "No icons found"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Regular search works offline across icon names and tags. Try a simpler word (e.g. dog, paw, star, cake) or tap AI Search.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.selectedLibraryId != null) {
                                OutlinedButton(onClick = { onSelectLibrary(null) }) {
                                    Text("Search All Libraries")
                                }
                            }
                            if (state.searchQuery.isNotBlank()) {
                                OutlinedButton(onClick = { onQueryChange("") }) {
                                    Text("Clear Search")
                                }
                                Button(
                                    onClick = {
                                        focusManager.clearFocus()
                                        onExpandThemeAi()
                                    },
                                    enabled = !state.isExpandingTheme
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Try AI Search")
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.searchResults, key = { it.iconId }) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectIcon(item) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${item.libraryId} • ${item.category} • ${item.licenseSpdx}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.cached != null) {
                                    Text(
                                        if (item.cached.pinned) "PINNED" else "CACHED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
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

@Composable
private fun SearchActionButton(
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    if (active) {
        Button(onClick = onClick, enabled = enabled, modifier = modifier, content = content)
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier, content = content)
    }
}

@Composable
private fun CacheTab(
    state: CompanionUiState,
    onSelectIcon: (IndexedIcon) -> Unit,
    onTogglePin: (String) -> Unit,
    onClearUnpinned: () -> Unit,
    onImportZip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onImportZip, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.FolderOpen, null)
                Spacer(Modifier.width(6.dp))
                Text("Import .zip Pack")
            }
            OutlinedButton(onClick = onClearUnpinned, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Delete, null)
                Spacer(Modifier.width(6.dp))
                Text("Clear Unpinned")
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(state.cachedIcons, key = { it.iconId }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectIcon(item) }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.displayName, fontWeight = FontWeight.SemiBold)
                            Text("${item.libraryId} • ${item.iconId}", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onTogglePin(item.iconId) }) {
                            Icon(
                                if (item.cached?.pinned == true) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Pin"
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalAiTab(
    state: CompanionUiState,
    onModeChange: (AiBackendMode) -> Unit,
    onAutoInspectChange: (Boolean) -> Unit,
    onDownloadPreset: (com.creuzerm.thermalbanner.icons.ai.AiModelPreset) -> Unit,
    onSelectModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onPickCustomModel: () -> Unit,
    onUpdateLanConfig: ((com.creuzerm.thermalbanner.icons.ai.LanVisionConfig) -> com.creuzerm.thermalbanner.icons.ai.LanVisionConfig) -> Unit
) {
    val ai = state.aiSettings
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("AI Inspector Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiBackendMode.entries.forEach { mode ->
                FilterChip(
                    selected = ai.mode == mode,
                    onClick = { onModeChange(mode) },
                    label = { Text(mode.displayName) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-Inspect Unreviewed Icons", style = MaterialTheme.typography.titleSmall)
                Text("Runs thermal printability & sanity check when an icon is first fetched.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = ai.autoInspectOnFetch, onCheckedChange = onAutoInspectChange)
        }

        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("On-Device LiteRT-LM Models", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = onPickCustomModel) {
                Icon(Icons.Rounded.FolderOpen, null)
                Spacer(Modifier.width(6.dp))
                Text("Pick .litertlm")
            }
        }

        if (state.downloadingPresetId != null) {
            LinearProgressIndicator(
                progress = { state.downloadProgressFraction },
                modifier = Modifier.fillMaxWidth()
            )
        }

        AiModelRegistry.PRESETS.forEach { preset ->
            val installed = state.installedModels.firstOrNull { it.fileName == preset.fileName }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${preset.displayName} (${preset.approxSizeLabel})", fontWeight = FontWeight.SemiBold)
                    Text(preset.description, style = MaterialTheme.typography.bodySmall)
                    if (installed != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onSelectModel(installed.fileName) }) {
                                Text(if (ai.selectedModelFileName == installed.fileName) "Selected" else "Use Model")
                            }
                            OutlinedButton(onClick = { onDeleteModel(installed.fileName) }) {
                                Text("Delete")
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onDownloadPreset(preset) },
                            enabled = state.downloadingPresetId == null
                        ) {
                            Icon(Icons.Rounded.Download, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Download")
                        }
                    }
                }
            }
        }

        val customModels = state.installedModels.filter { m -> AiModelRegistry.PRESETS.none { it.fileName == m.fileName } }
        customModels.forEach { custom ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(custom.fileName, fontWeight = FontWeight.SemiBold)
                        Text("${custom.sizeBytes / (1024 * 1024)} MB", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { onSelectModel(custom.fileName) }) {
                        Text(if (ai.selectedModelFileName == custom.fileName) "Selected" else "Use")
                    }
                    IconButton(onClick = { onDeleteModel(custom.fileName) }) {
                        Icon(Icons.Rounded.Delete, "Delete")
                    }
                }
            }
        }

        HorizontalDivider()
        Text("Optional Local LAN Vision Server", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Disabled and blank by default. Enter your own local server URL (e.g. Ollama or OpenAI-compatible vision endpoint) if you prefer workstation inference.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Enable LAN Endpoint", style = MaterialTheme.typography.titleSmall)
            Switch(
                checked = ai.lanConfig.enabled,
                onCheckedChange = { checked -> onUpdateLanConfig { it.copy(enabled = checked) } }
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LanApiType.entries.forEach { api ->
                FilterChip(
                    selected = ai.lanConfig.apiType == api,
                    onClick = { onUpdateLanConfig { it.copy(apiType = api) } },
                    label = { Text(api.displayName) }
                )
            }
        }
        OutlinedTextField(
            value = ai.lanConfig.baseUrl,
            onValueChange = { v -> onUpdateLanConfig { it.copy(baseUrl = v) } },
            label = { Text("Base URL (http://host:port)") },
            singleLine = true,
            isError = LanUrlPolicy.problemWith(ai.lanConfig.baseUrl) != null,
            supportingText = {
                val problem = LanUrlPolicy.problemWith(ai.lanConfig.baseUrl)
                Text(
                    problem ?: if (ai.lanConfig.baseUrl.trim().startsWith("http://", ignoreCase = true)) {
                        "Not encrypted: anyone on your network can see the API key and icons."
                    } else {
                        "Plain http:// works only for a server on your own network."
                    }
                )
            },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = ai.lanConfig.modelName,
            onValueChange = { v -> onUpdateLanConfig { it.copy(modelName = v) } },
            label = { Text("Vision Model Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = ai.lanConfig.apiKey,
            onValueChange = { v -> onUpdateLanConfig { it.copy(apiKey = v) } },
            label = { Text("Optional API Key") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun LicensesTab(state: CompanionUiState) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "Icon Libraries & Attribution",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Metadata is indexed offline; individual SVGs are fetched on-demand under their upstream open licenses.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        items(state.libraries, key = { it.libraryId }) { lib ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${lib.displayName} (${lib.iconCount} icons)", fontWeight = FontWeight.SemiBold)
                    Text("License: ${lib.licenseSpdx} • ${lib.attributionTemplate}", style = MaterialTheme.typography.bodySmall)
                    Text(lib.upstreamRepo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
