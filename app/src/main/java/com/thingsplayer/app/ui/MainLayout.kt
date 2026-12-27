package com.thingsplayer.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.os.bundleOf
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.thingsplayer.app.data.model.Playlist
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.ui.components.AddToPlaylistSheet
import com.thingsplayer.app.ui.components.CreatePlaylistDialog
import com.thingsplayer.app.ui.components.CustomBottomSheet
import com.thingsplayer.app.ui.components.DuplicateSongDialog
import com.thingsplayer.app.ui.components.PrismNavBar
import com.thingsplayer.app.ui.components.PrismTab
import com.thingsplayer.app.ui.components.PrismToast
import com.thingsplayer.app.ui.components.SongOptionSheet
import com.thingsplayer.app.ui.player.AudioViewModel
import com.thingsplayer.app.ui.player.FullPlayerScreen
import com.thingsplayer.app.ui.player.MiniPlayer
import com.thingsplayer.app.ui.screens.AlbumDetailScreen
import com.thingsplayer.app.ui.screens.AlbumViewModel
import com.thingsplayer.app.ui.screens.ArtistScreen
import com.thingsplayer.app.ui.screens.ArtistViewModel
import com.thingsplayer.app.ui.screens.EqualizerScreen
import com.thingsplayer.app.ui.screens.HomeScreen
import com.thingsplayer.app.ui.screens.HomeViewModel
import com.thingsplayer.app.ui.screens.LibraryScreen
import com.thingsplayer.app.ui.screens.PlaylistDetailScreen
import com.thingsplayer.app.ui.screens.SearchScreen
import com.thingsplayer.app.ui.components.GenerateAiPlaylistSheet
import com.thingsplayer.app.ui.screens.RecentlyPlayedViewModel
import com.thingsplayer.app.ui.screens.SearchHistoryViewModel
import com.thingsplayer.app.ui.screens.SettingsScreen
import com.thingsplayer.app.ui.screens.SettingsViewModel
import com.thingsplayer.app.ui.utils.formatTime

enum class SheetContext {
    HOME, LIBRARY, ALBUM, ARTIST, SEARCH, PLAYER, PLAYLIST
}



@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainLayout(
    audioViewModel: AudioViewModel,
    homeViewModel: HomeViewModel,
    onEditSong: (Long) -> Unit,
    onReselectFolders: () -> Unit,
    onNavigateToBatchTag: (() -> Unit)? = null,
    expandPlayer: Boolean,
    onExpandConsumed: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(PrismTab.HOME) }
    var isFullPlayerOpen by remember { mutableStateOf(false) }
    var libraryTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val homeState by homeViewModel.uiState.collectAsState()
    val currentSong by audioViewModel.currentSong.collectAsState()
    val queue by audioViewModel.queue.collectAsState()
    val isPlaying by audioViewModel.isPlaying.collectAsState()
    val progress by audioViewModel.progress.collectAsState()
    val currentTime by audioViewModel.currentTime.collectAsState()
    val repeatMode by audioViewModel.repeatMode.collectAsState()
    val isShuffleEnabled by audioViewModel.isShuffleEnabled.collectAsState()
    var optionsState by remember { mutableStateOf<Pair<Song, SheetContext>?>(null) }
    val searchQuery by homeViewModel.searchQuery.collectAsState()
    val searchResults by homeViewModel.searchResults.collectAsState()
    var selectedArtist by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAlbumName by rememberSaveable { mutableStateOf<String?>(null) }
    var playlistTargetSong by remember { mutableStateOf<Song?>(null) }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    val playlists by audioViewModel.playlists.collectAsState()
    var isEqualizerOpen by rememberSaveable { mutableStateOf(false) }
    val systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val globalBottomPadding = remember(currentSong != null, systemBottomInset) {
        (if (currentSong != null) 178.dp else 88.dp) + systemBottomInset
    }
    val allSongs by homeViewModel.allSongs.collectAsState()
    val backdrop = rememberLayerBackdrop()
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var pendingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showAiGeneratorSheet by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)
    val searchHistoryViewModel: SearchHistoryViewModel = viewModel(factory = SearchHistoryViewModel.Factory)
    val recentlyPlayedViewModel: RecentlyPlayedViewModel = viewModel(factory = RecentlyPlayedViewModel.Factory)
    val recentSearches by searchHistoryViewModel.recentSearches.collectAsState()
    val recentlyPlayedSongs by recentlyPlayedViewModel.recentlyPlayedSongs.collectAsState()

    LaunchedEffect(expandPlayer) {
        if (expandPlayer) {
            isFullPlayerOpen = true
            onExpandConsumed()
        }
    }

    LaunchedEffect(allSongs) {
        if (allSongs.isNotEmpty()) {
            audioViewModel.setLibrary(allSongs)
            audioViewModel.setRepository(homeViewModel.repository)
        }
    }

    val activeToast = toastMessage ?: audioViewModel.toastMessage

    LaunchedEffect(activeToast) {
        if (activeToast != null) {
            delay(2000)
            toastMessage = null
            audioViewModel.clearToast()
        }
    }

    BackHandler(enabled = isFullPlayerOpen) { isFullPlayerOpen = false }
    BackHandler(enabled = !isFullPlayerOpen && isEqualizerOpen) { isEqualizerOpen = false }
    BackHandler(enabled = !isFullPlayerOpen && !isEqualizerOpen && selectedAlbumName != null) { selectedAlbumName = null }
    BackHandler(enabled = !isFullPlayerOpen && !isEqualizerOpen && selectedAlbumName == null && selectedArtist != null) { selectedArtist = null }
    BackHandler(enabled = !isFullPlayerOpen && !isEqualizerOpen && selectedAlbumName == null && selectedArtist == null && currentTab != PrismTab.HOME) { currentTab = PrismTab.HOME }
    BackHandler(enabled = !isFullPlayerOpen && !isEqualizerOpen && selectedAlbumName == null && selectedPlaylist != null) {
        selectedPlaylist = null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {}
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                when (currentTab) {
                    PrismTab.HOME -> HomeScreen(
                        state = homeState,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onSongClick = { song, list -> audioViewModel.playSong(song, list) },
                        onSeeAllSongs = {
                            libraryTabIndex = 0
                            currentTab = PrismTab.LIBRARY
                        },
                        onOpenAlbums = {
                            libraryTabIndex = 1
                            currentTab = PrismTab.LIBRARY
                        },
                        onOpenArtists = {
                            libraryTabIndex = 2
                            currentTab = PrismTab.LIBRARY
                        },
                        onAlbumClick = { selectedAlbumName = it },
                        onSongMoreClick = { song -> optionsState = song to SheetContext.HOME },
                        onSettingsClick = { currentTab = PrismTab.SETTING },
                        bottomPadding = globalBottomPadding,
                        recentlyPlayedSongs = recentlyPlayedSongs
                    )

                    PrismTab.SEARCH -> SearchScreen(
                        query = searchQuery,
                        results = searchResults,
                        onQueryChange = { homeViewModel.onSearchQueryChanged(it) },
                        onSongClick = { song ->
                            if (searchQuery.isNotBlank()) searchHistoryViewModel.saveSearchQuery(searchQuery)
                            audioViewModel.playSong(
                                song,
                                searchResults.songs
                            )
                        },
                        onAlbumClick = {
                            if (searchQuery.isNotBlank()) searchHistoryViewModel.saveSearchQuery(searchQuery)
                            selectedAlbumName = it
                        },
                        onArtistClick = {
                            if (searchQuery.isNotBlank()) searchHistoryViewModel.saveSearchQuery(searchQuery)
                            selectedArtist = it
                        },
                        onSongMoreClick = { song -> optionsState = song to SheetContext.SEARCH },
                        bottomPadding = globalBottomPadding,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onOpenAiCurator = { showAiGeneratorSheet = true },
                        recentSearches = recentSearches,
                        onDeleteSearchHistoryItem = {
                            searchHistoryViewModel.deleteSearchQuery(it)
                            toastMessage = "SEARCH LOG ERASED"
                        },
                        onClearSearchHistory = {
                            searchHistoryViewModel.clearAllHistory()
                            toastMessage = "SEARCH CACHE PURGED"
                        },
                        onSaveSearchQuery = { searchHistoryViewModel.saveSearchQuery(it) }
                    )

                    PrismTab.LIBRARY -> LibraryScreen(
                        state = homeState,
                        songs = allSongs,
                        playlists = playlists,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onSongClick = { song, list -> audioViewModel.playSong(song, list) },
                        onAlbumClick = { selectedAlbumName = it },
                        onArtistClick = { selectedArtist = it },
                        onSongMoreClick = { song -> optionsState = song to SheetContext.LIBRARY },
                        onPlaylistClick = { playlist ->
                            selectedPlaylist = playlist
                        },
                        bottomPadding = globalBottomPadding,
                        initialPage = libraryTabIndex,
                        onPageChanged = { newIndex ->
                            libraryTabIndex = newIndex
                        },
                        audioViewModel = audioViewModel,
                        onOpenAiCurator = { showAiGeneratorSheet = true }
                    )

                    PrismTab.SETTING -> SettingsScreen(
                        onBack = { currentTab = PrismTab.HOME },
                        onOpenEqualizer = { isEqualizerOpen = true },
                        bottomPadding = globalBottomPadding,
                        onReselectFolders = onReselectFolders,
                        onNavigateToBatchTag = { onNavigateToBatchTag?.invoke() },
                        onShowToast = { msg -> toastMessage = msg }
                    )
                }
            }

            if (selectedArtist != null) {
                val owner = LocalViewModelStoreOwner.current
                val defaultExtras = (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras
                    ?: CreationExtras.Empty

                val artistViewModel: ArtistViewModel = viewModel(
                    key = "artist_$selectedArtist",
                    factory = ArtistViewModel.Factory,
                    extras = MutableCreationExtras(defaultExtras).apply {
                        set(DEFAULT_ARGS_KEY, bundleOf("artistName" to selectedArtist))
                    }
                )
                val artistState by artistViewModel.uiState.collectAsState()

                ArtistScreen(
                    state = artistState,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    onBack = { selectedArtist = null },
                    onSongClick = { song, list -> audioViewModel.playSong(song, list) },
                    onAlbumClick = { selectedAlbumName = it },
                    onShufflePlay = { list ->
                        if (list.isNotEmpty()) {
                            val shuffled = list.shuffled()
                            audioViewModel.playSong(shuffled.first(), shuffled)
                        }
                    },
                    onSongMoreClick = { song -> optionsState = song to SheetContext.ARTIST },
                    bottomPadding = globalBottomPadding,
                )
            }

            if (selectedAlbumName != null) {
                val owner = LocalViewModelStoreOwner.current
                val defaultExtras = (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras
                    ?: CreationExtras.Empty

                val albumViewModel: AlbumViewModel = viewModel(
                    key = "album_$selectedAlbumName",
                    factory = AlbumViewModel.Factory,
                    extras = MutableCreationExtras(defaultExtras).apply {
                        // Pass albumName instead of albumId
                        set(DEFAULT_ARGS_KEY, bundleOf("albumName" to selectedAlbumName))
                    }
                )
                val albumState by albumViewModel.uiState.collectAsState()

                AlbumDetailScreen(
                    albumId = 0L,
                    albumName = albumState.albumName,
                    artistName = albumState.artistName,
                    artUri = albumState.artUri,
                    songs = albumState.songs,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    onBack = { selectedAlbumName = null },
                    onPlayAlbum = { list -> audioViewModel.playSong(list.first(), list) },
                    onSongClick = { song, list -> audioViewModel.playSong(song, list) },
                    onSongMoreClick = { song -> optionsState = song to SheetContext.ALBUM },
                    bottomPadding = globalBottomPadding,
                    onAddToQueue = { songsToAdd ->
                        songsToAdd.forEach { song ->
                            audioViewModel.addToQueue(song)
                        }
                    },
                )
            }

            if (selectedPlaylist != null) {
                val currentPlaylistId = selectedPlaylist!!.playlistId
                val playlistSongs by remember(currentPlaylistId, allSongs) {
                    audioViewModel.getPlaylistSongs(currentPlaylistId, allSongs)
                }.collectAsState(initial = emptyList())

                PlaylistDetailScreen(
                    playlist = selectedPlaylist!!,
                    songs = playlistSongs,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    onBack = { selectedPlaylist = null },
                    onPlayPlaylist = { list ->
                        if (list.isNotEmpty()) audioViewModel.playSong(list.first(), list)
                    },
                    onSongClick = { song ->
                        audioViewModel.playSong(song, playlistSongs)
                    },
                    onSongMoreClick = { song ->
                        optionsState = song to SheetContext.PLAYLIST
                    },

                    onDeletePlaylist = {
                        audioViewModel.deletePlaylist(selectedPlaylist!!)
                        selectedPlaylist = null
                    },
                    bottomPadding = globalBottomPadding
                )
            }

            AnimatedVisibility(
                visible = isEqualizerOpen,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                EqualizerScreen(
                    viewModel = audioViewModel,
                    onBack = { isEqualizerOpen = false },
                    onShowToast = { msg -> toastMessage = msg }
                )
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .pointerInput(Unit) {
                        detectTapGestures { /* Do nothing */ }
                    }
                    .navigationBarsPadding()
            ) {
                AnimatedVisibility(
                    visible = currentSong != null && !isFullPlayerOpen && !isEqualizerOpen,
                    enter = slideInVertically { it },
                    exit = slideOutVertically { it }
                ) {
                    if (currentSong != null) {
                        MiniPlayer(
                            song = currentSong!!,
                            isPlaying = isPlaying,
                            progress = progress,
                            onTogglePlay = { audioViewModel.togglePlayPause() },
                            onSkipNext = { audioViewModel.skipNext() },
                            onClick = { isFullPlayerOpen = true }
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !isFullPlayerOpen && !isEqualizerOpen,
                    enter = slideInVertically { it },
                    exit = slideOutVertically { it }
                ) {
                    PrismNavBar(
                        currentTab = currentTab,
                        onTabSelected = {
                            currentTab = it
                            selectedPlaylist = null
                            selectedArtist = null
                            selectedAlbumName = null
                            optionsState = null
                            playlistTargetSong = null
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = isFullPlayerOpen,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it })
            ) {
                if (currentSong != null) {
                    FullPlayerScreen(
                      song = currentSong!!,
                      queue = queue,
                      isPlaying = isPlaying,
                      progress = progress,
                      currentTime = formatTime(currentTime),
                      totalTime = formatTime(currentSong!!.duration),
                      repeatMode = repeatMode,
                      isShuffleEnabled = isShuffleEnabled,
                      onPlayPause = { audioViewModel.togglePlayPause() },
                      onNext = { audioViewModel.skipNext() },
                      onPrev = { audioViewModel.skipPrev() },
                      onToggleRepeat = { audioViewModel.toggleRepeat() },
                      onToggleShuffle = { audioViewModel.toggleShuffle() },
                      onClose = { isFullPlayerOpen = false },
                      onQueueItemClick = { clickedSong -> audioViewModel.playQueueItem(clickedSong) },
                      onRemoveFromQueue = { songToRemove ->
                        audioViewModel.removeSongFromQueue(
                          songToRemove
                        )
                      },
                      onQueueReorder = { from, to ->
                        audioViewModel.moveQueueItem(from, to)
                      },
                      audioViewModel = audioViewModel,
                      onGoToAlbum = { albumName ->
                        isFullPlayerOpen = false
                        selectedAlbumName = albumName
                      },
                      onGoToArtist = { artistName ->
                        isFullPlayerOpen = false
                        selectedArtist = artistName
                      },
                      onAddToQueue = { audioViewModel.addToQueue(it) },
                      onAddToPlaylist = {
                        playlistTargetSong = it
                      },
                    )
                }
            }

            if (optionsState != null) {
                BackHandler {
                    optionsState = null
                }
                val song = optionsState!!.first
                val source = optionsState!!.second

                CustomBottomSheet(
                    visible = true,
                    onDismiss = { optionsState = null }
                ) {
                    SongOptionSheet(
                        song = song,
                        onPlayNext = { optionsState = null },
                        onAddToQueue = { optionsState = null },
                        onAddToPlaylist = {
                            optionsState = null
                            playlistTargetSong = song
                        },
                        onRemoveFromPlaylist = if (source == SheetContext.PLAYLIST && selectedPlaylist != null) {
                            {
                                audioViewModel.removeSongFromPlaylist(selectedPlaylist!!.playlistId, song.id)
                                optionsState = null
                            }
                        } else null,
                        onGoToAlbum = if (source != SheetContext.ALBUM) {
                            {
                                val albumName = song.albumName
                                optionsState = null
                                selectedAlbumName = albumName
                            }
                        } else null,
                        onGoToArtist = if (source != SheetContext.ARTIST) {
                            {
                                val artistName = song.artist
                                optionsState = null
                                selectedAlbumName = null
                                selectedArtist = artistName
                            }
                        } else null,
                        onShare = {
                            val shareIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                type = "audio/*"
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(song.path))
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Song"))
                            optionsState = null
                        },
                        onEdit = {
                            val songId = song.id
                            optionsState = null
                            onEditSong(songId)
                        },
                        bottomPadding = systemBottomInset
                    )
                }
            }

            if (playlistTargetSong != null) {
                BackHandler { playlistTargetSong = null }
                val scope = rememberCoroutineScope()
                CustomBottomSheet(
                    visible = true,
                    onDismiss = { playlistTargetSong = null }
                ) {
                    AddToPlaylistSheet(
                        playlists = playlists,
                        onPlaylistSelected = { playlist ->
                            scope.launch {
                                val isDuplicate = audioViewModel.isSongInPlaylist(playlist.playlistId, playlistTargetSong!!.id)

                                if (isDuplicate) {
                                    pendingPlaylist = playlist
                                    showDuplicateDialog = true
                                } else {
                                    audioViewModel.addSongToPlaylist(playlist.playlistId, playlistTargetSong!!.id)
                                    toastMessage = "ADDED TO ${playlist.name}"
                                    playlistTargetSong = null
                                }
                            }
                        },
                        onCreateNew = {
                            showCreatePlaylistDialog = true
                        },
                        onDismiss = { playlistTargetSong = null },
                        bottomPadding = systemBottomInset
                    )
                }
            }

            CustomBottomSheet(
                visible = showDuplicateDialog && pendingPlaylist != null && playlistTargetSong != null,
                onDismiss = {
                    showDuplicateDialog = false
                    pendingPlaylist = null
                }
            ) {
                if (pendingPlaylist != null && playlistTargetSong != null) {
                    DuplicateSongDialog(
                        playlistName = pendingPlaylist!!.name,
                        songTitle = playlistTargetSong!!.title,
                        onDismiss = {
                            showDuplicateDialog = false
                            pendingPlaylist = null
                        }
                    )
                }
            }

            CustomBottomSheet(
                visible = showCreatePlaylistDialog,
                onDismiss = { showCreatePlaylistDialog = false }
            ) {
                CreatePlaylistDialog(
                    onDismiss = { showCreatePlaylistDialog = false },
                    onCreate = { newName ->
                        audioViewModel.createPlaylist(newName)
                        toastMessage = "INDEX CREATED: $newName"
                        showCreatePlaylistDialog = false
                    }
                )
            }

            CustomBottomSheet(
                visible = showAiGeneratorSheet,
                onDismiss = { showAiGeneratorSheet = false }
            ) {
                GenerateAiPlaylistSheet(
                    allSongs = allSongs,
                    onCurate = { prompt, songs ->
                        settingsViewModel.curateLibraryWithAi(prompt, songs)
                    },
                    onCreatePlaylistWithSongs = { playlistName, curatedSongs ->
                        audioViewModel.createPlaylistWithSongs(playlistName, curatedSongs)
                        toastMessage = "AI PLAYLIST GENERATED: $playlistName (${curatedSongs.size} SONGS)"
                    },
                    onDismiss = { showAiGeneratorSheet = false }
                )
            }

            AnimatedVisibility(
                visible = activeToast != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .zIndex(9999f)
            ) {
                if (activeToast != null) {
                    PrismToast(message = activeToast)
                }
            }
        }
    }
}