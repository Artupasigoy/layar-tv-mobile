package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppDatabase
import com.example.data.local.DisplayPreferencesDataStore
import com.example.data.repository.SignageRepository
import com.example.ui.navigation.LayarTvRoute
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LiveDisplayScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MediaManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.LayarTvTheme
import com.example.ui.theme.RoseDangerFill
import com.example.ui.viewmodel.LayarTvViewModel
import com.example.ui.viewmodel.LayarTvViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = AppDatabase.getInstance(applicationContext)
        val prefs = DisplayPreferencesDataStore(applicationContext)
        val repository = SignageRepository(
            context = applicationContext,
            mediaDao = db.mediaDao(),
            preferences = prefs,
        )
        val factory = LayarTvViewModelFactory(repository)

        setContent {
            LayarTvTheme {
                val viewModel: LayarTvViewModel = viewModel(factory = factory)
                LayarTvApp(viewModel = viewModel)
            }
        }
    }
}

private data class TopLevelDestination(
    val route: LayarTvRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

@Composable
private fun LayarTvApp(
    viewModel: LayarTvViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isLiveDisplay = currentDestination?.hasRoute<LayarTvRoute.LiveDisplay>() == true
    val isSplash = currentDestination?.hasRoute<LayarTvRoute.Splash>() == true
    val isLogin = currentDestination?.hasRoute<LayarTvRoute.Login>() == true
    val showNavigationChrome = !isLiveDisplay && !isSplash && !isLogin && currentDestination != null

    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.isAuthenticated, isLogin) {
        if (isLogin && uiState.isAuthenticated) {
            navController.navigate(LayarTvRoute.Dashboard) {
                popUpTo<LayarTvRoute.Login> { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    val topDestinations = remember {
        listOf(
            TopLevelDestination(
                route = LayarTvRoute.Dashboard,
                labelRes = R.string.nav_dashboard,
                selectedIcon = Icons.Rounded.Dashboard,
                unselectedIcon = Icons.Outlined.Dashboard,
                testTag = "nav_dashboard",
            ),
            TopLevelDestination(
                route = LayarTvRoute.MediaManager,
                labelRes = R.string.nav_media,
                selectedIcon = Icons.Rounded.PermMedia,
                unselectedIcon = Icons.Outlined.PermMedia,
                testTag = "nav_media",
            ),
            TopLevelDestination(
                route = LayarTvRoute.Settings,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings",
            ),
        )
    }

    val navigateTopLevel: (LayarTvRoute) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo<LayarTvRoute.Dashboard> {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = if (isLiveDisplay || isSplash) WindowInsets(0) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                AnimatedVisibility(
                    visible = showNavigationChrome && !useRail,
                    enter = fadeIn(animationSpec = tween(220)) + expandVertically(animationSpec = tween(220)),
                    exit = fadeOut(animationSpec = tween(150)) + shrinkVertically(animationSpec = tween(150)),
                ) {
                    NavigationBar {
                        topDestinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                AnimatedVisibility(
                    visible = showNavigationChrome && useRail,
                    enter = fadeIn(animationSpec = tween(220)) + expandHorizontally(animationSpec = tween(220)),
                    exit = fadeOut(animationSpec = tween(150)) + shrinkHorizontally(animationSpec = tween(150)),
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        NavigationRail(
                            header = {
                                Spacer(modifier = Modifier.padding(top = 8.dp))
                                FloatingActionButton(
                                    onClick = { navController.navigate(LayarTvRoute.LiveDisplay) },
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("rail_live_display_fab"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tv,
                                        contentDescription = stringResource(R.string.nav_live_display),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            topDestinations.forEach { dest ->
                                val selected = currentDestination?.hasRoute(dest.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = { showLogoutDialog = true },
                                modifier = Modifier
                                    .padding(bottom = 12.dp)
                                    .testTag("rail_logout_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = stringResource(R.string.logout_button),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = LayarTvRoute.Splash,
                        enterTransition = { fadeIn(animationSpec = tween(220)) },
                        exitTransition = { fadeOut(animationSpec = tween(150)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(220)) },
                        popExitTransition = { fadeOut(animationSpec = tween(150)) },
                    ) {
                        composable<LayarTvRoute.Splash>(
                            exitTransition = { fadeOut(animationSpec = tween(120)) },
                        ) {
                            SplashScreen(
                                isAuthResolved = uiState.isAuthResolved,
                                isAuthenticated = uiState.isAuthenticated,
                                onNavigateToLogin = {
                                    navController.navigate(LayarTvRoute.Login) {
                                        popUpTo<LayarTvRoute.Splash> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onNavigateToDashboard = {
                                    navController.navigate(LayarTvRoute.Dashboard) {
                                        popUpTo<LayarTvRoute.Splash> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }
                        composable<LayarTvRoute.Login> {
                            LoginScreen(
                                uiState = uiState,
                                onLogin = viewModel::login,
                                onClearError = viewModel::clearAuthError,
                            )
                        }
                        composable<LayarTvRoute.Dashboard> {
                            DashboardScreen(
                                uiState = uiState,
                                onTogglePreviewMute = viewModel::togglePreviewMute,
                                onOpenFullscreenDisplay = {
                                    navController.navigate(LayarTvRoute.LiveDisplay)
                                },
                                onNavigateToMedia = {
                                    navigateTopLevel(LayarTvRoute.MediaManager)
                                },
                                onNavigateToSettings = {
                                    navigateTopLevel(LayarTvRoute.Settings)
                                },
                                onRequestLogout = { showLogoutDialog = true },
                            )
                        }
                        composable<LayarTvRoute.MediaManager> {
                            MediaManagerScreen(
                                uiState = uiState,
                                onPickMedia = viewModel::importMedia,
                                onFilterChange = viewModel::setFilter,
                                onToggleActive = viewModel::toggleMediaActive,
                                onMoveUp = viewModel::moveMediaUp,
                                onMoveDown = viewModel::moveMediaDown,
                                onOpenPreview = viewModel::openPreviewModal,
                                onClosePreview = viewModel::closePreviewModal,
                                onRequestDelete = viewModel::requestDeleteMedia,
                                onCancelDelete = viewModel::cancelDeleteMedia,
                                onConfirmDelete = viewModel::confirmDeleteMedia,
                                onRequestEditTitle = viewModel::requestEditTitle,
                                onCancelEditTitle = viewModel::cancelEditTitle,
                                onConfirmEditTitle = viewModel::confirmEditTitle,
                                onDismissError = viewModel::clearMediaError,
                            )
                        }
                        composable<LayarTvRoute.Settings> {
                            SettingsScreen(
                                uiState = uiState,
                                onImportLogo = viewModel::importLogo,
                                onRemoveLogo = viewModel::removeLogo,
                                onUpdateDisplayControls = viewModel::updateDisplayControls,
                                onSaveSettings = viewModel::saveDisplaySettings,
                                onRequestLogout = { showLogoutDialog = true },
                                onDismissLogoError = viewModel::clearLogoError,
                            )
                        }
                        composable<LayarTvRoute.LiveDisplay> {
                            LiveDisplayScreen(
                                uiState = uiState,
                                onExit = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(stringResource(R.string.logout_dialog_title)) },
            text = { Text(stringResource(R.string.logout_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        viewModel.logout()
                        navController.navigate(LayarTvRoute.Login) {
                            popUpTo(navController.graph.id) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoseDangerFill,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.testTag("confirm_logout_button"),
                ) {
                    Text(stringResource(R.string.logout_confirm))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showLogoutDialog = false },
                    modifier = Modifier.testTag("cancel_logout_button"),
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
