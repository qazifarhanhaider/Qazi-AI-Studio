package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOutStudio
import com.example.data.model.StudioModuleRoute
import com.example.data.model.UiState
import com.example.data.preferences.SecureCredentialStore
import com.example.localization.StudioLang
import com.example.localization.studioStrings
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CharacterCreatorScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ImageGeneratorScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoryCreatorScreen
import com.example.ui.screens.VideoEditorExportScreen
import com.example.ui.screens.VideoGeneratorScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QaziAiStudioTheme
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure App Check with launch intent BEFORE setContent, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            StudioAppRoot()
        }
    }
}

@Composable
fun StudioAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val credStore = remember { SecureCredentialStore(context) }
    val preAuthLangCode by credStore.languageFlow.collectAsStateWithLifecycle(initialValue = "en")
    val preAuthLang = StudioLang.fromCode(preAuthLangCode)

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        QaziAiStudioTheme(isUrdu = preAuthLang == StudioLang.UR) {
            AuthScreen(
                language = preAuthLang,
                onLanguageChange = { lang -> scope.launch { credStore.setLanguage(lang.code) } },
                onAuthSuccess = {}
            )
        }
    } else {
        key(user.uid) {
            val vm: StudioViewModel = viewModel(
                key = user.uid,
                factory = StudioViewModel.provideFactory(
                    context = context,
                    userId = user.uid,
                    displayName = user.displayName ?: "Studio Creator"
                )
            )
            StudioAuthenticatedShell(
                viewModel = vm,
                userEmail = user.email.orEmpty(),
                onSignOut = {
                    signOutStudio(credentialManager, scope)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioAuthenticatedShell(
    viewModel: StudioViewModel,
    userEmail: String,
    onSignOut: () -> Unit
) {
    val language by viewModel.language.collectAsStateWithLifecycle()
    val strings = studioStrings(language)

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val scenesState by viewModel.scenesState.collectAsStateWithLifecycle()
    val charactersState by viewModel.charactersState.collectAsStateWithLifecycle()
    val modelsState by viewModel.modelsState.collectAsStateWithLifecycle()
    val jobsState by viewModel.jobsState.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val activeProjectId by viewModel.activeProjectId.collectAsStateWithLifecycle()

    val storyAnalysisState by viewModel.storyAnalysisState.collectAsStateWithLifecycle()
    val imageGenState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val voiceGenState by viewModel.voiceGenState.collectAsStateWithLifecycle()
    val videoGenState by viewModel.videoGenState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val exportProgress by viewModel.exportProgress.collectAsStateWithLifecycle()
    val timelineClips by viewModel.timelineClips.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val projects = (projectsState as? UiState.Success)?.data.orEmpty()
    val activeProject = projects.firstOrNull { it.id == activeProjectId } ?: projects.firstOrNull()
    val scenes = (scenesState as? UiState.Success)?.data.orEmpty()
    val characters = (charactersState as? UiState.Success)?.data.orEmpty()
    val models = (modelsState as? UiState.Success)?.data.orEmpty()
    val jobs = (jobsState as? UiState.Success)?.data.orEmpty()
    val profile = (profileState as? UiState.Success)?.data

    LaunchedEffect(projects, activeProjectId) {
        if (activeProjectId.isBlank() && projects.isNotEmpty()) {
            viewModel.selectActiveProject(projects.first().id)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(banner) {
        if (!banner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(banner!!)
            viewModel.clearBanner()
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: StudioModuleRoute.DASHBOARD.route

    val navigateTo: (StudioModuleRoute) -> Unit = { target ->
        navController.navigate(target.route) {
            launchSingleTop = true
        }
    }

    val navItems = listOf(
        Triple(StudioModuleRoute.DASHBOARD, strings.dashboardTab, Icons.Filled.Dashboard),
        Triple(StudioModuleRoute.STORY_CREATOR, strings.storyTab, Icons.Filled.AutoStories),
        Triple(StudioModuleRoute.IMAGE_GENERATOR, strings.studioTab, Icons.Filled.Brush),
        Triple(StudioModuleRoute.VIDEO_EDITOR, strings.editorTab, Icons.Filled.MovieFilter)
    )

    QaziAiStudioTheme(isUrdu = language == StudioLang.UR) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
        ) {
            val isWideScreen = maxWidth >= 680.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        contentColor = Color.White
                    ) {
                        navItems.forEach { (route, label, icon) ->
                            NavigationRailItem(
                                selected = currentRoute == route.route,
                                onClick = { navigateTo(route) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Scaffold(
                    containerColor = ObsidianBg,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = ObsidianSurface,
                                titleContentColor = Color.White
                            ),
                            navigationIcon = {
                                if (currentRoute != StudioModuleRoute.DASHBOARD.route) {
                                    IconButton(onClick = { navController.popBackStack() }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = ElectricBlue
                                        )
                                    }
                                }
                            },
                            title = {
                                Text(
                                    text = activeProject?.title ?: strings.appTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1
                                )
                            }
                        )
                    },
                    bottomBar = {
                        if (!isWideScreen) {
                            NavigationBar(
                                containerColor = ObsidianSurface,
                                modifier = Modifier.navigationBarsPadding()
                            ) {
                                navItems.forEach { (route, label, icon) ->
                                    NavigationBarItem(
                                        selected = currentRoute == route.route,
                                        onClick = { navigateTo(route) },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = StudioModuleRoute.DASHBOARD.route
                        ) {
                            composable(StudioModuleRoute.DASHBOARD.route) {
                                DashboardScreen(
                                    strings = strings,
                                    activeProject = activeProject,
                                    scenes = scenes,
                                    characters = characters,
                                    onNavigate = navigateTo,
                                    onQuickCreateProject = {
                                        viewModel.createProject("New AI Movie", language.code, "16:9", 60L) {
                                            navigateTo(StudioModuleRoute.STORY_CREATOR)
                                        }
                                    }
                                )
                            }
                            composable(StudioModuleRoute.STORY_CREATOR.route) {
                                StoryCreatorScreen(
                                    strings = strings,
                                    activeProject = activeProject,
                                    scenes = scenes,
                                    analysisState = storyAnalysisState,
                                    onCreateProject = { t, l, ar, dur, st ->
                                        viewModel.createProject(t, l, ar, dur, st)
                                    },
                                    onSaveDraft = viewModel::saveStoryDraft,
                                    onAnalyzeStory = viewModel::analyzeStory,
                                    onUpdateScene = viewModel::updateScene,
                                    onAddScene = viewModel::addBlankScene,
                                    onDeleteScene = viewModel::deleteScene,
                                    onExportJson = viewModel::exportScenesToJson
                                )
                            }
                            composable(StudioModuleRoute.CHARACTER_CREATOR.route) {
                                CharacterCreatorScreen(
                                    strings = strings,
                                    characters = characters,
                                    imageGenState = imageGenState,
                                    onSaveCharacter = viewModel::createOrUpdateCharacter,
                                    onApproveCharacter = viewModel::approveCharacter,
                                    onDeleteCharacter = viewModel::deleteCharacter,
                                    onGenerateReference = viewModel::generateCharacterReference,
                                    onAttachPickerPhoto = viewModel::attachCharacterPhotoFromPicker
                                )
                            }
                            composable(StudioModuleRoute.IMAGE_GENERATOR.route) {
                                ImageGeneratorScreen(
                                    strings = strings,
                                    activeProject = activeProject,
                                    scenes = scenes,
                                    imageProviders = models.filter { it.capability == "image" },
                                    imageGenState = imageGenState,
                                    onGenerateSceneFrame = viewModel::generateSceneImageWithContinuity,
                                    onRunSequentialContinuity = viewModel::runSequentialContinuity,
                                    onApproveScene = viewModel::setSceneApproval
                                )
                            }
                            composable(StudioModuleRoute.VIDEO_GENERATOR.route) {
                                VideoGeneratorScreen(
                                    strings = strings,
                                    activeProject = activeProject,
                                    scenes = scenes,
                                    videoProviders = models.filter { it.capability == "video" },
                                    jobs = jobs,
                                    videoGenState = videoGenState,
                                    onSubmitVideoJob = viewModel::submitSceneVideoJob
                                )
                            }
                            composable(StudioModuleRoute.VOICE_STUDIO.route) {
                                VoiceStudioScreen(
                                    strings = strings,
                                    activeProject = activeProject,
                                    scenes = scenes,
                                    characters = characters,
                                    voiceGenState = voiceGenState,
                                    onSynthesizeVoice = viewModel::synthesizeSceneVoice,
                                    onPlayPreview = viewModel::playAudioPreview
                                )
                            }
                            composable(StudioModuleRoute.VIDEO_EDITOR.route) {
                                VideoEditorExportScreen(
                                    strings = strings,
                                    activeProject = activeProject,
                                    scenes = scenes,
                                    timelineClips = timelineClips,
                                    exportState = exportState,
                                    exportProgress = exportProgress,
                                    onSyncFromScenes = viewModel::syncTimelineFromScenes,
                                    onUpdateClip = viewModel::updateTimelineClip,
                                    onMoveClip = viewModel::moveTimelineClip,
                                    onSplitClip = viewModel::splitTimelineClip,
                                    onMergeClip = viewModel::mergeWithNextClip,
                                    onRenderMp4 = viewModel::renderFinalMp4,
                                    onSaveToGallery = viewModel::saveExportToGallery
                                )
                            }
                            composable(StudioModuleRoute.MY_PROJECTS.route) {
                                ProjectsScreen(
                                    strings = strings,
                                    projects = projects,
                                    activeProjectId = activeProject?.id.orEmpty(),
                                    onSelectProject = { pid ->
                                        viewModel.selectActiveProject(pid)
                                        navigateTo(StudioModuleRoute.DASHBOARD)
                                    },
                                    onCreateProject = { t, l, ar, dur ->
                                        viewModel.createProject(t, l, ar, dur)
                                    },
                                    onDeleteProject = viewModel::deleteProject
                                )
                            }
                            composable(StudioModuleRoute.MODEL_MANAGER.route) {
                                ModelManagerScreen(
                                    strings = strings,
                                    models = models,
                                    allowPaidProviders = profile?.allowPaidProviders ?: false,
                                    getLocalApiKey = viewModel::getLocalApiKey,
                                    onSaveProvider = viewModel::saveProvider,
                                    onTestConnection = viewModel::testProviderConnection,
                                    onDeleteProvider = viewModel::deleteProvider
                                )
                            }
                            composable(StudioModuleRoute.SETTINGS.route) {
                                SettingsScreen(
                                    strings = strings,
                                    language = language,
                                    profile = profile,
                                    userEmail = userEmail,
                                    onLanguageChange = viewModel::setLanguage,
                                    onSaveSettings = viewModel::updateSettings,
                                    onSignOut = onSignOut
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
