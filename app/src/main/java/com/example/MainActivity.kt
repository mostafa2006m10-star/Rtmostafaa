package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LanguagePreferenceStore
import com.example.core.i18n.stringsFor
import com.example.data.firebase.AppRepository
import com.example.data.network.TciaRepository
import com.example.ui.components.ClinicalTopBar
import com.example.ui.components.OhifWebViewerDialog
import com.example.ui.components.PacsDicomViewerDialog
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

private enum class MainRoute {
    HOME, ANATOMY, ANATOMY_RESOURCES, IMAGING, CASES, LABS, PROFILE, SOURCES, ADMIN
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val langStore = remember(context) { LanguagePreferenceStore(context) }
            val language by langStore.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.ARABIC)
            val strings = remember(language) { stringsFor(language) }
            val isArabic = language == AppLanguage.ARABIC
            val scope = rememberCoroutineScope()

            val currentUser by produceState<FirebaseUser?>(initialValue = Firebase.auth.currentUser) {
                val flow = callbackFlow {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        trySend(auth.currentUser)
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    awaitClose { Firebase.auth.removeAuthStateListener(listener) }
                }
                flow.collect { value = it }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                RTMustafaaTheme(isArabic = isArabic) {
                    if (currentUser == null) {
                        AuthScreen(
                            strings = strings,
                            language = language,
                            onToggleLanguage = {
                                val next = if (isArabic) AppLanguage.ENGLISH else AppLanguage.ARABIC
                                scope.launch { langStore.setLanguage(next) }
                            },
                            onAuthSuccess = {}
                        )
                    } else {
                        val user = currentUser!!
                        key(user.uid) {
                            val appRepo = remember(context) {
                                val dbId = context.applicationContext.getString(R.string.firestore_database_id)
                                AppRepository(FirebaseFirestore.getInstance(dbId), Firebase.auth)
                            }
                            val tciaRepo = remember { TciaRepository() }
                            val vm: MainViewModel = viewModel(
                                key = user.uid,
                                factory = viewModelFactory {
                                    initializer {
                                        MainViewModel(
                                            repository = appRepo,
                                            tciaRepository = tciaRepo,
                                            currentUserId = user.uid,
                                            userEmail = user.email ?: "",
                                            userName = user.displayName ?: "Radiology Student"
                                        )
                                    }
                                }
                            )

                            RTMustafaaAuthenticatedShell(
                                vm = vm,
                                strings = strings,
                                language = language,
                                isArabic = isArabic,
                                onToggleLanguage = {
                                    val next = if (isArabic) AppLanguage.ENGLISH else AppLanguage.ARABIC
                                    scope.launch {
                                        langStore.setLanguage(next)
                                        vm.syncLanguageToProfile(next.code)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RTMustafaaAuthenticatedShell(
    vm: MainViewModel,
    strings: com.example.core.i18n.AppStrings,
    language: AppLanguage,
    isArabic: Boolean,
    onToggleLanguage: () -> Unit
) {
    var activeRoute by remember { mutableStateOf(MainRoute.HOME) }
    var activeLabTab by remember { mutableStateOf(LabSubTab.FLASHCARDS) }
    var activeCaseId by remember { mutableStateOf<String?>(null) }
    var imagingCollectionFilter by remember { mutableStateOf<String?>(null) }
    var imagingBodyPartFilter by remember { mutableStateOf<String?>(null) }
    var ohifStudyUid by remember { mutableStateOf<String?>(null) }

    val profileState by vm.userProfile.collectAsStateWithLifecycle()
    val isOwner by vm.isOwnerAdmin.collectAsStateWithLifecycle()
    val caseAttempts by vm.caseAttempts.collectAsStateWithLifecycle()
    val flashcardProgress by vm.flashcardProgress.collectAsStateWithLifecycle()
    val userSubscription by vm.userSubscription.collectAsStateWithLifecycle()
    val publishedSources by vm.publishedSources.collectAsStateWithLifecycle()
    val publishedCustomResources by vm.publishedCustomResources.collectAsStateWithLifecycle()
    val imagingStudies by vm.imagingStudies.collectAsStateWithLifecycle()
    val tciaCollections by vm.tciaCollections.collectAsStateWithLifecycle()
    val isFetchingTcia by vm.isFetchingTcia.collectAsStateWithLifecycle()
    val tciaError by vm.tciaError.collectAsStateWithLifecycle()
    val dicomViewerState by vm.dicomViewerState.collectAsStateWithLifecycle()
    val inlineDicomState by vm.inlineDicomState.collectAsStateWithLifecycle()
    val anatomyAssetStatus by vm.anatomyAssetStatus.collectAsStateWithLifecycle()
    val selectedAnatomyId by vm.selectedAnatomyId.collectAsStateWithLifecycle()
    val ownerStudents by vm.ownerStudents.collectAsStateWithLifecycle()
    val ownerSources by vm.ownerSources.collectAsStateWithLifecycle()
    val ownerResources by vm.ownerResources.collectAsStateWithLifecycle()
    val ownerErrorReports by vm.ownerErrorReports.collectAsStateWithLifecycle()
    val ownerSubscriptions by vm.ownerSubscriptions.collectAsStateWithLifecycle()
    val anatomySourcePolicies by vm.anatomySourcePolicies.collectAsStateWithLifecycle()
    val ownerAnatomyPolicies by vm.ownerAnatomyPolicies.collectAsStateWithLifecycle()
    val ownerIntegrations by vm.ownerIntegrations.collectAsStateWithLifecycle()
    val bioDigitalModels by vm.bioDigitalModels.collectAsStateWithLifecycle()
    val connectionTestReports by vm.connectionTestReports.collectAsStateWithLifecycle()
    val testingSourceKey by vm.testingSourceKey.collectAsStateWithLifecycle()
    val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        if (!actionMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(actionMessage!!)
            vm.clearMessage()
        }
    }

    // Back button behavior: secondary screens return to HOME/PROFILE
    BackHandler(enabled = activeRoute != MainRoute.HOME) {
        activeRoute = when (activeRoute) {
            MainRoute.SOURCES, MainRoute.ADMIN -> MainRoute.PROFILE
            MainRoute.ANATOMY_RESOURCES -> MainRoute.HOME
            else -> MainRoute.HOME
        }
    }

    val navItems: List<Triple<MainRoute, String, ImageVector>> = remember(strings) {
        listOf(
            Triple(MainRoute.HOME, strings.navHome, Icons.Filled.Home),
            Triple(MainRoute.ANATOMY, strings.navAnatomy, Icons.Filled.ViewInAr),
            Triple(MainRoute.IMAGING, strings.navImaging, Icons.Filled.MedicalServices),
            Triple(MainRoute.CASES, strings.navCases, Icons.Filled.Quiz),
            Triple(MainRoute.LABS, strings.navLabs, Icons.Filled.Science),
            Triple(MainRoute.PROFILE, strings.navProfile, Icons.Filled.Person)
        )
    }

    val navigateToDashboardDest: (DashboardDestination) -> Unit = { dest ->
        when (dest) {
            DashboardDestination.ANATOMY -> activeRoute = MainRoute.ANATOMY
            DashboardDestination.ANATOMY_RESOURCES -> activeRoute = MainRoute.ANATOMY_RESOURCES
            DashboardDestination.IMAGING -> {
                imagingCollectionFilter = null
                imagingBodyPartFilter = null
                activeRoute = MainRoute.IMAGING
            }
            DashboardDestination.CASES -> activeRoute = MainRoute.CASES
            DashboardDestination.FLASHCARDS -> {
                activeLabTab = LabSubTab.FLASHCARDS
                activeRoute = MainRoute.LABS
            }
            DashboardDestination.POSITIONING -> {
                activeLabTab = LabSubTab.POSITIONING
                activeRoute = MainRoute.LABS
            }
            DashboardDestination.CT_MRI -> {
                activeLabTab = LabSubTab.CT_MRI
                activeRoute = MainRoute.LABS
            }
            DashboardDestination.SOURCES -> activeRoute = MainRoute.SOURCES
            DashboardDestination.ADMIN -> activeRoute = MainRoute.ADMIN
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            topBar = {
                ClinicalTopBar(
                    strings = strings,
                    language = language,
                    isOwner = isOwner,
                    onToggleLanguage = onToggleLanguage,
                    onOpenSources = { activeRoute = MainRoute.SOURCES },
                    onOpenAdmin = if (isOwner) {
                        { activeRoute = MainRoute.ADMIN }
                    } else null
                )
            },
            bottomBar = {
                if (!useRail && activeRoute != MainRoute.SOURCES && activeRoute != MainRoute.ADMIN && activeRoute != MainRoute.ANATOMY_RESOURCES) {
                    NavigationBar(containerColor = Color.White) {
                        navItems.forEach { (route, label, icon) ->
                            val selected = activeRoute == route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeRoute = route },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NavyPrimary,
                                    selectedTextColor = NavyPrimary,
                                    indicatorColor = GoldSoftContainer
                                ),
                                modifier = Modifier.testTag("nav_bar_${route.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && activeRoute != MainRoute.SOURCES && activeRoute != MainRoute.ADMIN && activeRoute != MainRoute.ANATOMY_RESOURCES) {
                    NavigationRail(containerColor = Color.White) {
                        navItems.forEach { (route, label, icon) ->
                            val selected = activeRoute == route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeRoute = route },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NavyPrimary,
                                    selectedTextColor = NavyPrimary,
                                    indicatorColor = GoldSoftContainer
                                ),
                                modifier = Modifier.testTag("nav_rail_${route.name.lowercase()}")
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
                    val contentMod = Modifier
                        .fillMaxSize()
                        .widthIn(max = 980.dp)

                    Box(modifier = contentMod) {
                        when (activeRoute) {
                            MainRoute.HOME -> DashboardScreen(
                                strings = strings,
                                isArabic = isArabic,
                                profileState = profileState,
                                isOwner = isOwner,
                                onNavigate = navigateToDashboardDest,
                                onStartDailyChallenge = { caseId ->
                                    activeCaseId = caseId
                                    activeRoute = MainRoute.CASES
                                }
                            )

                            MainRoute.ANATOMY -> AnatomyLabScreen(
                                strings = strings,
                                isArabic = isArabic,
                                selectedId = selectedAnatomyId,
                                assetStatusMap = anatomyAssetStatus,
                                onSelectStructure = vm::selectAnatomyStructure,
                                onAssetStatusChanged = vm::updateAnatomyAssetStatus,
                                onOpenLinkedImaging = { collection, bodyPart ->
                                    imagingCollectionFilter = collection
                                    imagingBodyPartFilter = bodyPart
                                    activeRoute = MainRoute.IMAGING
                                },
                                onOpenExternalResources = { activeRoute = MainRoute.ANATOMY_RESOURCES }
                            )

                            MainRoute.ANATOMY_RESOURCES -> AnatomyResourcesScreen(
                                strings = strings,
                                isArabic = isArabic,
                                policies = anatomySourcePolicies,
                                bioDigitalModels = bioDigitalModels,
                                testReports = connectionTestReports,
                                testingSourceKey = testingSourceKey,
                                onBuildBioDigitalHtml = vm::buildAuthorizedBioDigitalHtml,
                                onTestTeachMeUrl = vm::testTeachMeAnatomyUrl,
                                onBack = { activeRoute = MainRoute.HOME }
                            )

                            MainRoute.IMAGING -> ImagingLibraryScreen(
                                strings = strings,
                                isArabic = isArabic,
                                studies = imagingStudies,
                                collections = tciaCollections,
                                bookmarkedIds = (profileState as? UiState.Success)?.data?.bookmarkedIds.orEmpty(),
                                isFetchingTcia = isFetchingTcia,
                                tciaError = tciaError,
                                initialCollectionFilter = imagingCollectionFilter,
                                initialBodyPartFilter = imagingBodyPartFilter,
                                onFetchCollection = vm::fetchLiveTciaSeries,
                                onOpenDicomViewer = { study -> vm.openDicomStudy(study) },
                                onOpenOhifViewer = { studyUid -> ohifStudyUid = studyUid },
                                onToggleBookmark = vm::toggleBookmark,
                                onReportIssue = vm::submitErrorReport
                            )

                            MainRoute.CASES -> CaseChallengeScreen(
                                strings = strings,
                                isArabic = isArabic,
                                initialCaseId = activeCaseId,
                                inlineDicomState = inlineDicomState,
                                caseAttempts = caseAttempts,
                                onLoadCaseDicom = vm::loadInlineDicomSeries,
                                onUpdateInlineWindow = vm::updateInlineWindow,
                                onToggleInlineInvert = vm::toggleInlineInvert,
                                onNavigateInlineSlice = vm::navigateInlineSlice,
                                onOpenFullscreenPacs = { study -> vm.openDicomStudy(study) },
                                onOpenOhif = { uid -> ohifStudyUid = uid },
                                onSubmitAttempt = vm::submitCaseAttempt
                            )

                            MainRoute.LABS -> LabsHubScreen(
                                strings = strings,
                                isArabic = isArabic,
                                initialTab = activeLabTab,
                                flashcardProgress = flashcardProgress,
                                onFlashcardReview = vm::submitFlashcardReview,
                                onOpenTciaSeriesInViewer = { study, sop -> vm.openDicomStudy(study, sop) },
                                onRecordLessonOpened = vm::recordLessonOpened
                            )

                            MainRoute.PROFILE -> ProfileScreen(
                                strings = strings,
                                isArabic = isArabic,
                                profileState = profileState,
                                subscription = userSubscription,
                                caseAttempts = caseAttempts,
                                flashcardProgress = flashcardProgress,
                                customResources = publishedCustomResources,
                                isOwner = isOwner,
                                onOpenSources = { activeRoute = MainRoute.SOURCES },
                                onOpenAdmin = { activeRoute = MainRoute.ADMIN },
                                onSubmitErrorReport = vm::submitErrorReport
                            )

                            MainRoute.SOURCES -> SourceRegistryScreen(
                                strings = strings,
                                isArabic = isArabic,
                                sources = publishedSources,
                                onBack = { activeRoute = MainRoute.HOME }
                            )

                            MainRoute.ADMIN -> OwnerAdminScreen(
                                strings = strings,
                                isArabic = isArabic,
                                isOwner = isOwner,
                                students = ownerStudents,
                                sources = ownerSources.ifEmpty { publishedSources },
                                resources = ownerResources,
                                errorReports = ownerErrorReports,
                                subscriptions = ownerSubscriptions,
                                anatomyPolicies = ownerAnatomyPolicies,
                                ownerIntegrations = ownerIntegrations,
                                connectionTestReports = connectionTestReports,
                                testingSourceKey = testingSourceKey,
                                bioDigitalModelsCount = bioDigitalModels.size,
                                onSaveSource = vm::adminSaveDataSource,
                                onDeleteSource = vm::adminDeleteDataSource,
                                onSaveResource = vm::adminSaveCustomResource,
                                onTogglePublishResource = vm::adminTogglePublishResource,
                                onUpdateSubscription = vm::adminUpdateSubscription,
                                onResolveReport = vm::adminResolveReport,
                                onSaveAnatomyPolicy = vm::adminSaveAnatomyPolicy,
                                onSaveOwnerIntegration = vm::adminSaveOwnerIntegration,
                                onTestExternalSource = { policy, cred -> vm.adminTestExternalSource(policy, cred) },
                                onBuildBioDigitalTestHtml = vm::adminBuildBioDigitalTestViewerHtml,
                                onReportBioDigitalViewerResult = vm::adminReportBioDigitalViewerResult,
                                onBack = { activeRoute = MainRoute.HOME }
                            )
                        }
                    }
                }
            }
        }
    }

    if (dicomViewerState.study != null) {
        PacsDicomViewerDialog(
            state = dicomViewerState,
            strings = strings,
            isArabic = isArabic,
            onWindowChange = vm::updateWindow,
            onToggleInvert = vm::toggleInvert,
            onSliceChange = vm::navigateDicomSlice,
            onOpenOhif = { studyUid -> ohifStudyUid = studyUid },
            onDismiss = vm::closeDicomViewer
        )
    }

    if (!ohifStudyUid.isNullOrBlank()) {
        OhifWebViewerDialog(
            studyInstanceUid = ohifStudyUid!!,
            onDismiss = { ohifStudyUid = null }
        )
    }
}
