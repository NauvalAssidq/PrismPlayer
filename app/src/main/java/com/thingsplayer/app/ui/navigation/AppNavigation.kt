package com.thingsplayer.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.thingsplayer.app.PrismApplication
import com.thingsplayer.app.data.model.FolderItem
import com.thingsplayer.app.ui.MainLayout
import com.thingsplayer.app.ui.player.AudioViewModel
import com.thingsplayer.app.ui.screens.BatchTagRoute
import com.thingsplayer.app.ui.screens.EditTrackRoute
import com.thingsplayer.app.ui.screens.FolderSelectionScreen
import com.thingsplayer.app.ui.screens.GeminiSetupScreen
import com.thingsplayer.app.ui.screens.HomeViewModel
import com.thingsplayer.app.ui.screens.ManageFoldersScreen
import com.thingsplayer.app.ui.screens.PermissionScreen
import com.thingsplayer.app.ui.screens.SplashScreen
import com.thingsplayer.app.ui.utils.LibraryPreferences

@Composable
fun AppNavigation(
    expandPlayer: Boolean,
    onExpandConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val app = context.applicationContext as PrismApplication
    val audioViewModel: AudioViewModel = viewModel()
    val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)

    val permission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        android.Manifest.permission.READ_MEDIA_AUDIO
    } else {
        android.Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val hasPermission = androidx.core.content.ContextCompat.checkSelfPermission(
        context,
        permission
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED

    val initialDestination = if (PrismApplication.isColdStart) {
        "splash"
    } else if (hasPermission) {
        "main"
    } else {
        "permissions"
    }

    NavHost(
        navController = navController,
        startDestination = initialDestination
    ) {
        composable("splash") {
            SplashScreen(
                onPermissionsGranted = {
                    PrismApplication.isColdStart = false
                    navController.navigate("main") { popUpTo("splash") { inclusive = true } }
                },
                onPermissionsMissing = {
                    PrismApplication.isColdStart = false
                    navController.navigate("permissions") { popUpTo("splash") { inclusive = true } }
                }
            )
        }

        composable("permissions") {
            PermissionScreen(
                onAllPermissionsGranted = {
                    navController.navigate("folder_selection") { popUpTo("permissions") { inclusive = true } }
                }
            )
        }

        composable("folder_selection") {
            val scope = rememberCoroutineScope()
            val folderState = produceState<List<FolderItem>?>(initialValue = null) {
                value = app.repository.scanAudioFolders()
            }

            if (folderState.value == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                }
            } else {
                FolderSelectionScreen(
                    folders = folderState.value!!,
                    onFinish = { selectedPaths ->
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                LibraryPreferences(context).saveFolders(selectedPaths)
                            }
                            app.repository.importSongsFromFolders(selectedPaths)
                            navController.navigate("gemini_setup") {
                                popUpTo("folder_selection") { inclusive = true }
                                popUpTo("splash") { inclusive = true }
                            }
                        }
                    }
                )
            }
        }

        composable("gemini_setup") {
            val prefs = remember {
                context.getSharedPreferences("prism_config", android.content.Context.MODE_PRIVATE)
            }
            val existingKey = remember { prefs.getString("gemini_api_key", "") ?: "" }
            GeminiSetupScreen(
                initialApiKey = existingKey,
                onSaveAndContinue = { key ->
                    prefs.edit().putString("gemini_api_key", key.trim()).apply()
                    navController.navigate("main") {
                        popUpTo("gemini_setup") { inclusive = true }
                    }
                },
                onSkip = {
                    navController.navigate("main") {
                        popUpTo("gemini_setup") { inclusive = true }
                    }
                }
            )
        }

        composable("manage_library") {
            val scope = rememberCoroutineScope()
            val libraryPrefs = remember { LibraryPreferences(context) }
            val savedPaths by produceState<List<String>?>(initialValue = null) {
                value = withContext(Dispatchers.IO) {
                    libraryPrefs.getSavedFolders()
                }
            }

            if (savedPaths != null) {
                ManageFoldersScreen(
                    currentPaths = savedPaths!!,
                    onBack = { navController.popBackStack() },
                    onSave = { newPaths ->
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                libraryPrefs.saveFolders(newPaths)
                            }
                            app.repository.importSongsFromFolders(newPaths)
                            navController.popBackStack()
                        }
                    }
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        composable("main") {
            MainLayout(
                audioViewModel = audioViewModel,
                homeViewModel = homeViewModel,
                expandPlayer = expandPlayer,
                onExpandConsumed = onExpandConsumed,
                onEditSong = { songId -> navController.navigate("edit_track/$songId") },
                onReselectFolders = {
                    navController.navigate("manage_library")
                },
                onNavigateToBatchTag = {
                    navController.navigate("batch_tag")
                }
            )
        }

        composable(
            route = "edit_track/{songId}",
            arguments = listOf(navArgument("songId") { type = NavType.LongType })
        ) { backStackEntry ->
            val songId = backStackEntry.arguments?.getLong("songId") ?: -1L
            EditTrackRoute(
                songId = songId,
                onBack = { navController.popBackStack() },
                onShowToast = { msg -> audioViewModel.showToast(msg) }
            )
        }

        composable("batch_tag") {
            BatchTagRoute(
                onNavigateBack = { navController.popBackStack() },
                onShowToast = { msg -> audioViewModel.showToast(msg) }
            )
        }
    }
}
