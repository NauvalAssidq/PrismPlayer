package com.thingsplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.ui.components.AlbumCard
import com.thingsplayer.app.ui.components.SongListItem

@Composable
fun HomeScreen(
    state: HomeState,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    bottomPadding: Dp,
    onSongClick: (Song, List<Song>) -> Unit,
    onSeeAllSongs: () -> Unit = {},
    onOpenAlbums: () -> Unit = {},
    onOpenArtists: () -> Unit = {},
    onAlbumClick: (String) -> Unit,
    onSongMoreClick: (Song) -> Unit,
    onSettingsClick: () -> Unit,
    recentlyPlayedSongs: List<Song> = emptyList()
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { paddingValues ->
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 2.dp
                    )
                }
            } else {
                val displaySongs = remember(state.songs) { state.songs.take(5) }
                val displayAlbums = remember(state.albums) { state.albums.take(5) }
                val displayRecentlyPlayed = remember(recentlyPlayedSongs) { recentlyPlayedSongs.take(9) }
                val songCount = state.totalSongCount
                val albumCount = state.totalAlbumCount

                LazyColumn(
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {
                    item(key = "header") {
                        DashboardHeader(onSettingsClick)
                        FullWidthDivider()
                    }

                    item(key = "stats") {
                        SystemStatsRow(totalSongs = songCount, totalAlbums = albumCount)
                        FullWidthDivider()
                    }

                    if (displayRecentlyPlayed.isNotEmpty()) {
                        item(key = "recently_played_label") {
                            SectionLabel("RECENTLY_PLAYED", "PLAY_LOGS")
                        }
                        item(key = "recently_played_grid") {
                            val columns = if (displayRecentlyPlayed.size == 4) 2 else 3
                            val rows = remember(displayRecentlyPlayed, columns) { displayRecentlyPlayed.chunked(columns) }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rows.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rowItems.forEach { song ->
                                            Box(modifier = Modifier.weight(1f)) {
                                                RecentlyPlayedCard(
                                                    song = song,
                                                    onClick = { onSongClick(song, displayRecentlyPlayed) }
                                                )
                                            }
                                        }
                                        repeat(columns - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "recently_played_divider") {
                            FullWidthDivider()
                        }
                    }

                    if (displaySongs.isNotEmpty()) {
                        item(key = "songs_label") {
                            SectionLabel("NEW_ENTRIES", "AUDIO_FILES")
                            FullWidthDivider()
                        }

                        items(items = displaySongs, key = { it.id }) { song ->
                            val isCurrent = currentSong?.id == song.id
                            SongListItem(
                                song = song,
                                isActive = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                index = null,
                                showDuration = true,
                                onClick = { onSongClick(song, state.songs) },
                                onMoreClick = { onSongMoreClick(song) }
                            )
                            FullWidthDivider()
                        }
                    }

                    if (displayAlbums.isNotEmpty()) {
                        item(key = "albums_label") {
                            SectionLabel("RECENT_MOUNTS", "ALBUMS")
                        }
                        item(key = "albums_list") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(items = displayAlbums, key = { it.id }) { album ->
                                    AlbumCard(
                                        title = album.title,
                                        artist = album.artist,
                                        coverUri = album.coverUri,
                                        onClick = { onAlbumClick(album.title) },
                                        fixedWidth = 140.dp
                                    )
                                }
                            }
                        }
                        item(key = "albums_divider") {
                            FullWidthDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecentlyPlayedCard(
    song: Song,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val imageRequest = remember(song.songArtUri, song.path) {
        val modelData: Any? = when {
            !song.songArtUri.isNullOrBlank() -> song.songArtUri
            song.path.isNotBlank() -> java.io.File(song.path)
            else -> null
        }
        if (modelData != null) {
            ImageRequest.Builder(context)
                .data(modelData)
                .crossfade(true)
                .build()
        } else null
    }

    val gradientBrush = remember {
        Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Black.copy(0.85f)),
            startY = 60f
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(0.2f))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Audiotrack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.3f),
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        // Gradient overlay for bottom-left text readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gradientBrush)
        )

        // Song Title inside album cover bottom-left
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = song.title.uppercase(),
                style = TextStyle(
                    color = Color.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist.uppercase(),
                style = TextStyle(
                    color = Color.White.copy(0.7f),
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DashboardHeader(onSettingsClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "THINGS_SYSTEM_OS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                letterSpacing = 2.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "DASHBOARD",
                style = MaterialTheme.typography.headlineLarge,
                fontFamily = com.thingsplayer.app.ui.theme.DotFont,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }

        IconButton(onClick = onSettingsClick) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun SystemStatsRow(totalSongs: Int, totalAlbums: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatBox(label = "TOTAL_TRACKS", value = "$totalSongs")
        StatBox(label = "TOTAL_MOUNTS", value = "$totalAlbums")
        StatBox(label = "SYSTEM_STATUS", value = "ONLINE")
    }
}

@Composable
fun StatBox(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f),
            fontSize = 9.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun FullWidthDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.05f))
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun HomeScreenPreview() {
    val mockSongs = listOf(
        Song(id = 1L, title = "Midnight City", artist = "M83", albumName = "Hurry Up, We're Dreaming", albumId = 1L, duration = 240000L, path = "/sdcard/Music/song1.mp3", folderName = "Music", dateAdded = 1000L, songArtUri = null, year = 2011, trackNumber = 1),
        Song(id = 2L, title = "Starboy", artist = "The Weeknd", albumName = "Starboy", albumId = 2L, duration = 230000L, path = "/sdcard/Music/song2.mp3", folderName = "Music", dateAdded = 2000L, songArtUri = null, year = 2016, trackNumber = 2)
    )

    com.thingsplayer.app.ui.theme.PrismPlayerTheme {
        HomeScreen(
            state = HomeState(isLoading = false, songs = mockSongs, albums = emptyList()),
            currentSong = mockSongs.first(),
            isPlaying = false,
            bottomPadding = 0.dp,
            onSongClick = { _, _ -> },
            onSeeAllSongs = {},
            onOpenAlbums = {},
            onOpenArtists = {},
            onAlbumClick = {},
            onSongMoreClick = {},
            onSettingsClick = {}
        )
    }
}