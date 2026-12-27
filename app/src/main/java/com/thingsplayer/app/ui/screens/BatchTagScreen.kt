package com.thingsplayer.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thingsplayer.app.data.model.Song

private val BgDark = Color(0xFF050505)
private val BgCard = Color(0xFF121212)
private val CardItem = Color(0xFF181818)
private val BorderDark = Color(0xFF242424)
private val BorderLight = Color(0xFF333333)
private val TextWhite = Color(0xFFFFFFFF)
private val TextMuted = Color(0xFF888888)
private val TextDim = Color(0xFF555555)
private val RedCyber = Color(0xFFFF3B30)
private val RedGlow = Color(0x1AFF3B30)
private val GreenCyber = Color(0xFF34C759)

@Composable
fun BatchTagRoute(
    onNavigateBack: () -> Unit,
    onShowToast: (String) -> Unit,
    bottomPadding: Dp = 0.dp,
    viewModel: BatchTagViewModel = viewModel(factory = BatchTagViewModel.Factory)
) {
    val context = LocalContext.current

    fun checkWritePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.os.Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    var hasStoragePermission by remember { mutableStateOf(checkWritePermission()) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasStoragePermission = checkWritePermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasStoragePermission = checkWritePermission()
        if (!isGranted) {
            onShowToast("EXTERNAL WRITE PERMISSION DENIED")
        }
    }

    val songs by viewModel.allSongs.collectAsState()
    val selectedIds by viewModel.selectedSongIds.collectAsState()
    val method by viewModel.activeMethod.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val processedCount by viewModel.processedCount.collectAsState()
    val statusText by viewModel.statusText.collectAsState()

    var showInfoDialog by remember { mutableStateOf(false) }
    var showApiKeyModal by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is BatchTagEvent.Success -> {
                    onShowToast("RETAG COMPLETE: ${event.updatedCount} FILES UPDATED")
                }
                is BatchTagEvent.Error -> {
                    if (event.message == "GEMINI_API_KEY_REQUIRED") {
                        showApiKeyModal = true
                    } else {
                        onShowToast(event.message)
                    }
                }
            }
        }
    }

    if (!hasStoragePermission) {
        StoragePermissionGateScreen(
            onNavigateBack = onNavigateBack,
            onRequestPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        val intent = android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            android.net.Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        val fallback = android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        context.startActivity(fallback)
                    }
                } else {
                    permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        )
        return
    }

    BatchTagScreen(
        songs = songs,
        selectedIds = selectedIds,
        method = method,
        isProcessing = isProcessing,
        processedCount = processedCount,
        statusText = statusText,
        onNavigateBack = onNavigateBack,
        onSelectMethod = { viewModel.setMethod(it) },
        onToggleSong = { viewModel.toggleSongSelection(it) },
        onExecuteBatch = {
            if (viewModel.getGeminiApiKey().isBlank()) {
                showApiKeyModal = true
            } else {
                viewModel.startBatchAutoTag()
            }
        },
        isSongUntagged = { viewModel.isSongUntagged(it) },
        onShowInfo = { showInfoDialog = true },
        bottomPadding = bottomPadding
    )

    if (showInfoDialog) {
        RetagInfoModal(onDismiss = { showInfoDialog = false })
    }

    if (showApiKeyModal) {
        GeminiApiKeySetupModal(
            currentApiKey = viewModel.getGeminiApiKey(),
            onDismiss = { showApiKeyModal = false },
            onSaveAndExecute = { key ->
                viewModel.saveGeminiApiKey(key)
                showApiKeyModal = false
                viewModel.startBatchAutoTag()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoragePermissionGateScreen(
    onNavigateBack: () -> Unit,
    onRequestPermission: () -> Unit
) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "AI RETAG",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        fontSize = 15.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = TextWhite
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgCard)
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(0.15f), RoundedCornerShape(4.dp))
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(5) {
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height(1.dp)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(0.15f))
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "SYS_SECURITY // PERMISSION_REQUIRED",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.secondary,
                            letterSpacing = 2.sp,
                            fontSize = 11.sp
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.1f))

                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "> STORAGE_ACCESS_REQUIRED:",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.4f)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "PrismPlayer requires audio storage permission to scan tracks, parse ID3 tags, and apply AI metadata curation to your library.",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.6f),
                            lineHeight = 15.sp
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "[ GRANT PERMISSION ]",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .clickable { onRequestPermission() }
                                    .padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchTagScreen(
    songs: List<Song>,
    selectedIds: Set<Long>,
    method: BatchMethod,
    isProcessing: Boolean,
    processedCount: Int,
    statusText: String,
    onNavigateBack: () -> Unit,
    onSelectMethod: (BatchMethod) -> Unit,
    onToggleSong: (Long) -> Unit,
    onExecuteBatch: () -> Unit,
    isSongUntagged: (Song) -> Boolean,
    onShowInfo: () -> Unit,
    bottomPadding: Dp = 0.dp
) {
    var showConfirmModal by remember { mutableStateOf(false) }

    val missingCount = remember(songs) { songs.count { isSongUntagged(it) } }
    val totalToProcess = selectedIds.size
    val progressPercent = if (totalToProcess > 0) ((processedCount.toFloat() / totalToProcess.toFloat()) * 100).toInt() else 0
    val animatedProgress by animateFloatAsState(
        targetValue = if (totalToProcess > 0) processedCount.toFloat() / totalToProcess.toFloat() else 0f,
        label = "progress"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "BATCH_TAG_STUDIO",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "RETURN",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onShowInfo) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "INFO",
                                tint = MaterialTheme.colorScheme.onSurface.copy(0.6f)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.1f))
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(bottom = bottomPadding)
                    .navigationBarsPadding()
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(0.1f))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (selectedIds.isNotEmpty() && !isProcessing) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(0.dp)
                        )
                        .clickable(enabled = selectedIds.isNotEmpty() && !isProcessing) {
                            showConfirmModal = true
                        }
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = if (selectedIds.isNotEmpty() && !isProcessing) Color.White else MaterialTheme.colorScheme.onSurface.copy(0.3f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isProcessing) "PROCESSING..." else "START AI RETAG",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedIds.isNotEmpty() && !isProcessing) Color.White else MaterialTheme.colorScheme.onSurface.copy(0.3f),
                        fontSize = 12.sp,
                        letterSpacing = 1.5.sp
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    SectionHeader(title = "SCOPE", icon = Icons.Outlined.CropFree)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(0.1f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ScopeButton(
                                title = "MISSING ONLY",
                                isActive = method == BatchMethod.UNTAGGED_ONLY,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectMethod(BatchMethod.UNTAGGED_ONLY) }
                            )

                            ScopeButton(
                                title = "SELECTIVE",
                                isActive = method == BatchMethod.SELECTIVE,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectMethod(BatchMethod.SELECTIVE) }
                            )

                            ScopeButton(
                                title = "ENTIRE LIBRARY",
                                isActive = method == BatchMethod.AUTO_TAG_ALL,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectMethod(BatchMethod.AUTO_TAG_ALL) }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.1f))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "TARGET",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = when (method) {
                                    BatchMethod.UNTAGGED_ONLY -> "$missingCount files missing tags"
                                    BatchMethod.AUTO_TAG_ALL -> "${songs.size} files in library"
                                    BatchMethod.SELECTIVE -> "${selectedIds.size} selected of ${songs.size} files"
                                },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.1f))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "METADATA TO FETCH",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "All Tags (Title, Artist, Album, Genre, Year, Track #)",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    SectionHeader(title = "QUEUE", icon = Icons.Outlined.FormatListNumbered)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(0.1f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isProcessing) statusText.ifBlank { "ANALYZING AUDIO..." } else if (processedCount > 0 && processedCount == totalToProcess) "RETAG COMPLETE" else "READY TO PROCESS",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "$processedCount / $totalToProcess FILES",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
                                )
                            }

                            Text(
                                text = "$progressPercent%",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(0.1f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress)
                                    .height(2.dp)
                                    .background(MaterialTheme.colorScheme.secondary)
                            )
                        }
                    }
                }

                items(
                    items = songs,
                    key = { it.id }
                ) { song ->
                    val isSelected = selectedIds.contains(song.id)
                    val untagged = isSongUntagged(song)

                    if (method != BatchMethod.UNTAGGED_ONLY || untagged || isProcessing) {
                        SongQueueRowItem(
                            song = song,
                            isSelected = isSelected,
                            isUntagged = untagged,
                            isProcessing = isProcessing && isSelected,
                            onToggleSelect = { onToggleSong(song.id) }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(100.dp))
                }
            }
        }
    }

    if (showConfirmModal) {
        ConfirmRetagModal(
            totalCount = totalToProcess,
            onDismiss = { showConfirmModal = false },
            onConfirm = {
                showConfirmModal = false
                onExecuteBatch()
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = title,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.secondary,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ScopeButton(
    title: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val activeBorderColor = MaterialTheme.colorScheme.secondary
    val activeBgColor = activeBorderColor.copy(alpha = 0.12f)
    val inactiveBgColor = MaterialTheme.colorScheme.background
    val inactiveBorderColor = MaterialTheme.colorScheme.onSurface.copy(0.1f)

    Box(
        modifier = modifier
            .background(if (isActive) activeBgColor else inactiveBgColor)
            .border(1.dp, if (isActive) activeBorderColor else inactiveBorderColor)
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
            color = if (isActive) activeBorderColor else MaterialTheme.colorScheme.onSurface.copy(0.5f),
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun SongQueueRowItem(
    song: Song,
    isSelected: Boolean,
    isUntagged: Boolean,
    isProcessing: Boolean,
    onToggleSelect: () -> Unit
) {
    val isDone = !isUntagged && !isProcessing
    val activeAccent = MaterialTheme.colorScheme.secondary
    val selectedBg = activeAccent.copy(alpha = 0.08f)
    val successColor = Color(0xFF34C759)

    val boxBg = when {
        isProcessing -> activeAccent.copy(alpha = 0.15f)
        isDone -> successColor
        isSelected -> activeAccent
        else -> Color.Transparent
    }

    val boxBorderColor = when {
        isProcessing -> activeAccent
        isDone -> successColor
        isSelected -> activeAccent
        else -> MaterialTheme.colorScheme.onSurface.copy(0.25f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isProcessing) selectedBg else if (isSelected) selectedBg else MaterialTheme.colorScheme.background)
            .clickable { onToggleSelect() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(boxBg, RoundedCornerShape(2.dp))
                .border(1.dp, boxBorderColor, RoundedCornerShape(2.dp)),
            contentAlignment = Alignment.Center
        ) {
            when {
                isProcessing -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        color = activeAccent,
                        strokeWidth = 1.5.dp
                    )
                }
                isDone -> {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
                isSelected -> {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (isProcessing) "FETCHING TAGS..." else if (isDone) "TAGS APPLIED" else if (isSelected) "READY FOR RETAG" else "SKIPPED",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = if (isProcessing) activeAccent else if (isDone) successColor else if (isSelected) activeAccent else MaterialTheme.colorScheme.onSurface.copy(0.3f),
                letterSpacing = 1.sp
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.08f))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmRetagModal(
    totalCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.15f),
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                )
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(5) {
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(0.15f))
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "SYS_AI // CONFIRM_RETAG",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary,
                    letterSpacing = 2.sp,
                    fontSize = 11.sp
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.1f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Text(
                    text = "> TARGET_SCOPE:",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.4f)
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "$totalCount SELECTED TRACKS",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "AI will automatically fetch and apply ALL metadata (Genre, Mood, Year, Track #) in chunked batches. Existing tags on these files may be updated.",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.6f),
                    lineHeight = 15.sp
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ ABORT ]",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.4f),
                        modifier = Modifier
                            .clickable { onDismiss() }
                            .padding(8.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = "[ EXECUTE RETAG ]",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .clickable { onConfirm() }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RetagInfoModal(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.15f),
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                )
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(5) {
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(0.15f))
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "SYS_AI // RETAG_INFO",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary,
                    letterSpacing = 2.sp,
                    fontSize = 11.sp
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.1f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Text(
                    text = "> CAPABILITY_OVERVIEW:",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.4f)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "PrismPlayer AI Retag utilizes Google Gemini to automatically clean filename noise (e.g. 'ytmp3', 'Official Video', '[HQ]'), infer complete album metadata, genres, release years, and track numbers for your music library.",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.6f),
                    lineHeight = 15.sp
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ DISMISS ]",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .clickable { onDismiss() }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeminiApiKeySetupModal(
    currentApiKey: String,
    onDismiss: () -> Unit,
    onSaveAndExecute: (String) -> Unit
) {
    var apiKeyText by remember { mutableStateOf(currentApiKey) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.15f),
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                )
                .navigationBarsPadding()
                .imePadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(5) {
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(0.15f))
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "SYS_CONFIG // GEMINI_API",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary,
                    letterSpacing = 2.sp,
                    fontSize = 11.sp
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.1f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Text(
                    text = "> ENTER_API_KEY:",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.4f)
                )

                Spacer(modifier = Modifier.height(12.dp))

                BasicTextField(
                    value = apiKeyText,
                    onValueChange = { apiKeyText = it },
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (apiKeyText.isNotBlank()) onSaveAndExecute(apiKeyText.trim()) }
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
                    singleLine = true,
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(0.3f), RoundedCornerShape(4.dp))
                                .border(1.dp, MaterialTheme.colorScheme.secondary.copy(0.4f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (apiKeyText.isEmpty()) {
                                Text(
                                    text = "AIzaSy...",
                                    style = TextStyle(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                        fontSize = 14.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                )
                            }
                            innerTextField()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ ABORT ]",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.4f),
                        modifier = Modifier
                            .clickable { onDismiss() }
                            .padding(8.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = "[ SAVE & EXECUTE ]",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (apiKeyText.isNotBlank()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface.copy(0.2f),
                        modifier = Modifier
                            .clickable(enabled = apiKeyText.isNotBlank()) {
                                onSaveAndExecute(apiKeyText.trim())
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun BatchTagScreenPreview() {
    val mockSongs = listOf(
        Song(id = 1L, title = "A Little Piece of Heaven [ytmp3]", artist = "", albumName = "<unknown>", albumId = 1L, duration = 240000L, path = "/sdcard/Music/song1.mp3", folderName = "Music", dateAdded = 1000L, songArtUri = null, year = 2007, trackNumber = 1),
        Song(id = 2L, title = "Midnight City", artist = "M83", albumName = "Hurry Up, We're Dreaming", albumId = 2L, duration = 240000L, path = "/sdcard/Music/song2.mp3", folderName = "Music", dateAdded = 2000L, songArtUri = null, year = 2011, trackNumber = 2),
        Song(id = 3L, title = "Starboy", artist = "The Weeknd", albumName = "Starboy", albumId = 3L, duration = 230000L, path = "/sdcard/Music/song3.mp3", folderName = "Music", dateAdded = 3000L, songArtUri = null, year = 2016, trackNumber = 3)
    )

    com.thingsplayer.app.ui.theme.PrismPlayerTheme {
        BatchTagScreen(
            songs = mockSongs,
            selectedIds = setOf(1L),
            method = BatchMethod.UNTAGGED_ONLY,
            isProcessing = false,
            processedCount = 0,
            statusText = "READY TO PROCESS",
            onNavigateBack = {},
            onSelectMethod = {},
            onToggleSong = {},
            onExecuteBatch = {},
            isSongUntagged = { it.artist.isBlank() || it.title.contains("ytmp3") },
            onShowInfo = {}
        )
    }
}
