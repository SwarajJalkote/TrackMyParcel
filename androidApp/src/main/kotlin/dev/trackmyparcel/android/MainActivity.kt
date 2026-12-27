package dev.trackmyparcel.android

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.trackmyparcel.android.notification.NotificationChannels
import dev.trackmyparcel.android.settings.ThemeMode
import dev.trackmyparcel.android.ui.MainViewModel
import dev.trackmyparcel.android.ui.add.AddParcelSheet
import dev.trackmyparcel.android.ui.components.LocalCourierLogoStore
import dev.trackmyparcel.android.ui.detail.ParcelDetailScreen
import dev.trackmyparcel.android.ui.fix.FixTrackingScreen
import dev.trackmyparcel.android.ui.home.HomeScreen
import dev.trackmyparcel.android.ui.settings.SettingsScreen
import dev.trackmyparcel.android.ui.theme.AppMotion
import dev.trackmyparcel.android.ui.theme.TrackMyParcelTheme
import dev.trackmyparcel.core.model.ParcelId

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as TrackMyParcelApp).container)
    }

    private var pendingSharedText by mutableStateOf<String?>(null)
    private var pendingOpenParcelId by mutableStateOf<String?>(null)
    private var pendingOpenAdd by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
                onDispose {}
            }

            TrackMyParcelTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.useDynamicColor
            ) {
                val navController = rememberNavController()
                val homeState by viewModel.homeState.collectAsStateWithLifecycle()
                val message by viewModel.message.collectAsStateWithLifecycle()
                val pendingUndoParcel by viewModel.pendingUndoParcel.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                var showAddSheet by remember { mutableStateOf(false) }
                var addSheetPrefill by remember { mutableStateOf("") }
                var pendingExportJson by remember { mutableStateOf<String?>(null) }

                val appContainer = (application as TrackMyParcelApp).container
                var hasNotifPerm by remember { mutableStateOf(appContainer.notifier.hasPermission()) }

                CompositionLocalProvider(LocalCourierLogoStore provides appContainer.logoStore) {

                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    hasNotifPerm = granted
                    if (granted) viewModel.checkTodayNotifications()
                }

                val createBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    val json = pendingExportJson ?: return@rememberLauncherForActivityResult
                    if (uri != null) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        }
                    }
                    pendingExportJson = null
                }

                val openBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        val raw = runCatching {
                            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.getOrNull()
                        if (raw != null) viewModel.importBackup(raw)
                    }
                }

                LaunchedEffect(message) {
                    message?.let {
                        snackbarHostState.showSnackbar(it)
                        viewModel.consumeMessage()
                    }
                }

                LaunchedEffect(pendingUndoParcel) {
                    val removed = pendingUndoParcel ?: return@LaunchedEffect
                    val result = snackbarHostState.showSnackbar(
                        message = "Removed ${removed.title}",
                        actionLabel = "Undo",
                        duration = androidx.compose.material3.SnackbarDuration.Short
                    )
                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                        viewModel.undoDelete()
                    } else {
                        viewModel.consumePendingUndo()
                    }
                }

                LaunchedEffect(pendingSharedText) {
                    val shared = pendingSharedText ?: return@LaunchedEffect
                    addSheetPrefill = shared
                    showAddSheet = true
                    pendingSharedText = null
                }

                LaunchedEffect(pendingOpenParcelId) {
                    val id = pendingOpenParcelId ?: return@LaunchedEffect
                    navController.navigate("detail/$id")
                    pendingOpenParcelId = null
                }

                LaunchedEffect(pendingOpenAdd) {
                    if (pendingOpenAdd) {
                        addSheetPrefill = ""
                        showAddSheet = true
                        pendingOpenAdd = false
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = "home",
                    enterTransition = AppMotion.enterTransition,
                    exitTransition = AppMotion.exitTransition,
                    popEnterTransition = AppMotion.popEnterTransition,
                    popExitTransition = AppMotion.popExitTransition
                ) {
                    composable("home") {
                        HomeScreen(
                            state = homeState,
                            snackbarHostState = snackbarHostState,
                            courierName = viewModel::courierDisplayName,
                            isClosedEcosystem = viewModel::isClosedEcosystem,
                            onSelectSection = viewModel::selectSection,
                            onSearchChange = viewModel::setSearchQuery,
                            onRefresh = viewModel::refreshAllManual,
                            onAddClick = {
                                addSheetPrefill = ""
                                showAddSheet = true
                            },
                            onParcelClick = { id -> navController.navigate("detail/${id.value}") },
                            onFixTrackingClick = { id -> navController.navigate("fix/${id.value}") },
                            onSettingsClick = { navController.navigate("settings") }
                        )
                    }
                    composable("detail/{parcelId}") { entry ->
                        val id = entry.arguments?.getString("parcelId") ?: return@composable
                        val liveParcel = homeState.allParcels.firstOrNull { it.id == ParcelId(id) }
                        var cachedParcel by remember(id) { mutableStateOf(liveParcel) }
                        if (liveParcel != null) cachedParcel = liveParcel
                        val parcel = liveParcel ?: cachedParcel
                        if (parcel != null) {
                            ParcelDetailScreen(
                                parcel = parcel,
                                courierLabel = viewModel.courierDisplayName(parcel.courierId),
                                isClosedEcosystem = viewModel.isClosedEcosystem(parcel.courierId),
                                onBack = { navController.popBackStack() },
                                onShare = { text -> shareText(text) },
                                onRefresh = { viewModel.refreshParcel(parcel.id) },
                                onOpenUrl = { url -> openHttpsUrl(url) },
                                onFixTracking = { navController.navigate("fix/${parcel.id.value}") },
                                onMarkStage = { stage -> viewModel.markStage(parcel.id, stage) },
                                onUpdateUserFields = { title, storeName, trackingUrl, trackingNumber, courierId, stage, dest, orderedIso, etaIso, notes ->
                                    viewModel.updateParcel(parcel.id, title, storeName, trackingUrl, trackingNumber, courierId, stage, dest, orderedIso, etaIso, notes)
                                },
                                courierRules = remember { viewModel.allCourierRules() },
                                parseInput = viewModel::parseInput,
                                searchCities = viewModel::searchCities,
                                onBrowserSyncExtract = { pageUrl, visibleText ->
                                    val parsed = viewModel.parseBrowserPageText(
                                        pageUrl = pageUrl,
                                        visibleText = visibleText,
                                        fallbackUrl = parcel.canonicalUrl ?: parcel.trackingUrl
                                    )
                                    viewModel.applyBrowserExtractToParcel(parcel.id, parsed)
                                },
                                onDelete = {
                                    navController.popBackStack("home", inclusive = false)
                                    viewModel.deleteParcel(parcel.id)
                                }
                            )
                        }
                    }
                    composable("fix/{parcelId}") { entry ->
                        val id = entry.arguments?.getString("parcelId") ?: return@composable
                        val parcel = homeState.allParcels.firstOrNull { it.id == ParcelId(id) }
                        if (parcel != null) {
                            FixTrackingScreen(
                                parcel = parcel,
                                courierLabel = viewModel.courierDisplayName(parcel.courierId),
                                isClosedEcosystem = viewModel.isClosedEcosystem(parcel.courierId),
                                onBack = { navController.popBackStack() },
                                onRetryFetch = { newInput ->
                                    viewModel.updateTrackingAndRetry(parcel.id, newInput)
                                },
                                onOpenCourierPage = { url -> openHttpsUrl(url) },
                                onSaveManualStage = { stage ->
                                    viewModel.markStage(parcel.id, stage)
                                    navController.popBackStack()
                                }
                            )
                        }
                    }
                    composable("settings") {
                        SettingsScreen(
                            settings = settings,
                            hasNotificationPermission = hasNotifPerm,
                            onRequestNotificationPermission = {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            onUpdateSettings = viewModel::updateSettings,
                            onSaveApiKey = viewModel::setApiKey,
                            getApiKey = viewModel::getApiKey,
                            onExportClick = {
                                viewModel.exportBackup { json ->
                                    pendingExportJson = json
                                    createBackupLauncher.launch("trackmyparcel-backup.json")
                                }
                            },
                            onImportClick = {
                                openBackupLauncher.launch(arrayOf("application/json"))
                            },
                            onClearDelivered = viewModel::clearDelivered,
                            onClearAll = viewModel::clearAllData,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                if (showAddSheet) {
                    AddParcelSheet(
                        initialInput = addSheetPrefill,
                        defaultDestination = settings.defaultDestination,
                        courierRules = remember { viewModel.allCourierRules() },
                        parseInput = viewModel::parseInput,
                        previewFetch = viewModel::previewFetch,
                        parseBrowserPageText = viewModel::parseBrowserPageText,
                        searchCities = viewModel::searchCities,
                        onDismiss = { showAddSheet = false },
                        onSubmit = { raw, title, dest, eta, notes, orderedIso, overrideCourierId, overrideStoreName, prefetchedParsed, prefetchedCap, prefetchedSnap, browserStage ->
                            viewModel.addParcel(
                                rawInput = raw,
                                titleOverride = title,
                                destinationText = dest,
                                expectedDateText = eta,
                                notes = notes,
                                orderedDateText = orderedIso,
                                overrideCourierId = overrideCourierId,
                                overrideStoreName = overrideStoreName,
                                prefetchedParsed = prefetchedParsed,
                                prefetchedCapability = prefetchedCap,
                                prefetchedSnapshot = prefetchedSnap,
                                browserExtractedStage = browserStage
                            ) { parcelId, created ->
                                showAddSheet = false
                                if (created && !hasNotifPerm && !settings.notificationPromptShown) {
                                    viewModel.updateSettings { it.copy(notificationPromptShown = true) }
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                navController.navigate("detail/${parcelId.value}")
                            }
                        }
                    )
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.take(4096)
            if (!shared.isNullOrBlank()) {
                pendingSharedText = shared
            }
        }
        intent.getStringExtra(NotificationChannels.EXTRA_PARCEL_ID)?.let { parcelId ->
            pendingOpenParcelId = parcelId
        }
        if (intent.getBooleanExtra(dev.trackmyparcel.android.widget.ParcelWidgetProvider.EXTRA_OPEN_ADD, false)) {
            pendingOpenAdd = true
        }
    }

    private fun openHttpsUrl(url: String) {
        if (!url.startsWith("https://")) return
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { startActivity(Intent.createChooser(send, "Share tracking link")) }
    }
}
