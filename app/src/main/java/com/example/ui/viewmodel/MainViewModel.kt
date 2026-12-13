@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.catalog.VerifiedAnatomyCatalog
import com.example.data.catalog.VerifiedClinicalCatalog
import com.example.data.catalog.VerifiedExternalAnatomyCatalog
import com.example.data.dicom.ParsedDicom
import com.example.data.firebase.AppRepository
import com.example.data.model.*
import com.example.data.network.ExternalAnatomyIntegrationService
import com.example.data.network.ExternalUrlValidator
import com.example.data.network.TciaRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DicomViewerState(
    val study: ImagingStudyRecord? = null,
    val sopUids: List<String> = emptyList(),
    val currentSliceIndex: Int = 0,
    val parsedDicom: ParsedDicom? = null,
    val windowWidth: Float = 400f,
    val windowLevel: Float = 40f,
    val invert: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class MainViewModel(
    private val repository: AppRepository,
    private val tciaRepository: TciaRepository,
    val currentUserId: String,
    private val userEmail: String,
    private val userName: String,
    private val externalAnatomyService: ExternalAnatomyIntegrationService = ExternalAnatomyIntegrationService()
) : ViewModel() {

    private val _isOwnerAdmin = MutableStateFlow(repository.isVerifiedOwnerSession())
    val isOwnerAdmin: StateFlow<Boolean> = _isOwnerAdmin.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    // Student Profile & Progress
    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { err -> emit(unwrapError(err, "Failed to load profile")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val caseAttempts: StateFlow<List<CaseAttemptRecord>> = repository.observeCaseAttempts(currentUserId)
        .catch { err ->
            if (isPureCancellation(err)) throw err
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val flashcardProgress: StateFlow<List<FlashcardProgressRecord>> = repository.observeFlashcardProgress(currentUserId)
        .catch { err ->
            if (isPureCancellation(err)) throw err
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userSubscription: StateFlow<SubscriptionRecord?> = repository.observeUserSubscription(currentUserId)
        .catch { err ->
            if (isPureCancellation(err)) throw err
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val publishedSources: StateFlow<List<DataSourceRegistryEntry>> = repository.observePublishedDataSources()
        .map { list -> if (list.isEmpty()) VerifiedClinicalCatalog.defaultDataSources else list }
        .catch { err ->
            if (isPureCancellation(err)) throw err
            emit(VerifiedClinicalCatalog.defaultDataSources)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VerifiedClinicalCatalog.defaultDataSources)

    val publishedCustomResources: StateFlow<List<CustomResourceRecord>> = repository.observePublishedCustomResources()
        .catch { err ->
            if (isPureCancellation(err)) throw err
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Owner Admin Streams (gated by isOwnerAdmin)
    val ownerStudents: StateFlow<List<UserProfile>> = _isOwnerAdmin
        .flatMapLatest { owner ->
            if (!owner) flowOf(emptyList())
            else repository.observeAllStudentsForOwner().catch { err ->
                if (isPureCancellation(err)) throw err
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerSources: StateFlow<List<DataSourceRegistryEntry>> = _isOwnerAdmin
        .flatMapLatest { owner ->
            if (!owner) flowOf(emptyList())
            else repository.observeAllDataSourcesForOwner().catch { err ->
                if (isPureCancellation(err)) throw err
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerResources: StateFlow<List<CustomResourceRecord>> = _isOwnerAdmin
        .flatMapLatest { owner ->
            if (!owner) flowOf(emptyList())
            else repository.observeAllCustomResourcesForOwner().catch { err ->
                if (isPureCancellation(err)) throw err
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerErrorReports: StateFlow<List<ErrorReportRecord>> = _isOwnerAdmin
        .flatMapLatest { owner ->
            repository.observeErrorReports(currentUserId, asOwner = owner).catch { err ->
                if (isPureCancellation(err)) throw err
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerSubscriptions: StateFlow<List<SubscriptionRecord>> = _isOwnerAdmin
        .flatMapLatest { owner ->
            if (!owner) flowOf(emptyList())
            else repository.observeAllSubscriptionsForOwner().catch { err ->
                if (isPureCancellation(err)) throw err
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // TCIA Live Imaging Library State
    private val _imagingStudies = MutableStateFlow<List<ImagingStudyRecord>>(VerifiedClinicalCatalog.featuredTciaStudies)
    val imagingStudies: StateFlow<List<ImagingStudyRecord>> = _imagingStudies.asStateFlow()

    private val _tciaCollections = MutableStateFlow<List<String>>(
        listOf("LIDC-IDRI", "COVID-19-NY-SBU", "TCGA-KIRC", "UPENN-GBM", "Prostate-MRI-US-Biopsy", "CMMD")
    )
    val tciaCollections: StateFlow<List<String>> = _tciaCollections.asStateFlow()

    private val _isFetchingTcia = MutableStateFlow(false)
    val isFetchingTcia: StateFlow<Boolean> = _isFetchingTcia.asStateFlow()

    private val _tciaError = MutableStateFlow<String?>(null)
    val tciaError: StateFlow<String?> = _tciaError.asStateFlow()

    private val _dicomViewerState = MutableStateFlow(DicomViewerState())
    val dicomViewerState: StateFlow<DicomViewerState> = _dicomViewerState.asStateFlow()

    private val _inlineDicomState = MutableStateFlow(DicomViewerState())
    val inlineDicomState: StateFlow<DicomViewerState> = _inlineDicomState.asStateFlow()

    // External Anatomy Resources (Zygote Body, BioDigital Human, TeachMeAnatomy)
    val anatomySourcePolicies: StateFlow<List<AnatomySourcePolicyRecord>> = repository.observePublishedAnatomyPolicies()
        .map { remote ->
            if (remote.isEmpty()) VerifiedExternalAnatomyCatalog.defaultSourcePolicies
            else {
                val byKey = remote.associateBy { it.sourceKey }
                VerifiedExternalAnatomyCatalog.defaultSourcePolicies.map { def -> byKey[def.sourceKey] ?: def } +
                    remote.filter { r -> VerifiedExternalAnatomyCatalog.defaultSourcePolicies.none { it.sourceKey == r.sourceKey } }
            }
        }
        .catch { err ->
            if (isPureCancellation(err)) throw err
            emit(VerifiedExternalAnatomyCatalog.defaultSourcePolicies)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VerifiedExternalAnatomyCatalog.defaultSourcePolicies)

    val ownerAnatomyPolicies: StateFlow<List<AnatomySourcePolicyRecord>> = _isOwnerAdmin
        .flatMapLatest { owner ->
            if (!owner) flowOf(emptyList())
            else repository.observeAllAnatomyPoliciesForOwner()
                .map { remote -> if (remote.isEmpty()) VerifiedExternalAnatomyCatalog.defaultSourcePolicies else remote }
                .catch { err ->
                    if (isPureCancellation(err)) throw err
                    emit(VerifiedExternalAnatomyCatalog.defaultSourcePolicies)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VerifiedExternalAnatomyCatalog.defaultSourcePolicies)

    val ownerIntegrations: StateFlow<List<OwnerIntegrationCredentialRecord>> = _isOwnerAdmin
        .flatMapLatest { owner ->
            if (!owner) flowOf(emptyList())
            else repository.observeOwnerIntegrations()
                .map { remote -> if (remote.isEmpty()) VerifiedExternalAnatomyCatalog.defaultOwnerIntegrations else remote }
                .catch { err ->
                    if (isPureCancellation(err)) throw err
                    emit(VerifiedExternalAnatomyCatalog.defaultOwnerIntegrations)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VerifiedExternalAnatomyCatalog.defaultOwnerIntegrations)

    private val _bioDigitalModels = MutableStateFlow<List<BioDigitalModelItem>>(emptyList())
    val bioDigitalModels: StateFlow<List<BioDigitalModelItem>> = _bioDigitalModels.asStateFlow()

    private val _connectionTestReports = MutableStateFlow<Map<String, ConnectionTestReport>>(emptyMap())
    val connectionTestReports: StateFlow<Map<String, ConnectionTestReport>> = _connectionTestReports.asStateFlow()

    private val _testingSourceKey = MutableStateFlow<String?>(null)
    val testingSourceKey: StateFlow<String?> = _testingSourceKey.asStateFlow()

    // 3D Anatomy Lab Asset Status
    private val _anatomyAssetStatus = MutableStateFlow<Map<String, String>>(emptyMap())
    val anatomyAssetStatus: StateFlow<Map<String, String>> = _anatomyAssetStatus.asStateFlow()

    private val _selectedAnatomyId = MutableStateFlow<String?>("FMA7394")
    val selectedAnatomyId: StateFlow<String?> = _selectedAnatomyId.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, userName, userEmail)
            val owner = repository.checkOwnerAdminAccess(currentUserId)
            _isOwnerAdmin.value = owner
            if (owner) {
                repository.seedInitialDataSourcesIfOwner()
                repository.seedInitialExternalAnatomyPoliciesIfOwner()
            }
        }
        refreshTciaCollectionsList()
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun selectAnatomyStructure(fmaId: String) {
        _selectedAnatomyId.value = fmaId
    }

    fun updateAnatomyAssetStatus(fmaId: String, status: String) {
        _anatomyAssetStatus.update { it + (fmaId to status) }
    }

    fun refreshTciaCollectionsList() {
        viewModelScope.launch {
            tciaRepository.fetchPublicCollectionNames().onSuccess { cols ->
                if (cols.isNotEmpty()) {
                    _tciaCollections.value = cols
                }
            }
        }
    }

    fun fetchLiveTciaSeries(collection: String, modality: String? = null) {
        viewModelScope.launch {
            _isFetchingTcia.value = true
            _tciaError.value = null
            tciaRepository.fetchSeriesForCollection(collection, modality, limit = 20)
                .onSuccess { fetched ->
                    val merged = (fetched + _imagingStudies.value).distinctBy { it.seriesInstanceUid }
                    _imagingStudies.value = merged
                }
                .onFailure { err ->
                    _tciaError.value = err.localizedMessage ?: "Failed to query TCIA NBIA API"
                }
            _isFetchingTcia.value = false
        }
    }

    fun openDicomStudy(study: ImagingStudyRecord, initialSopUid: String? = study.defaultSopInstanceUid) {
        viewModelScope.launch {
            _dicomViewerState.value = DicomViewerState(study = study, isLoading = true)
            val sopsResult = tciaRepository.fetchSopUids(study.seriesInstanceUid)
            val sops = sopsResult.getOrElse {
                listOfNotNull(initialSopUid?.takeIf { s -> s.isNotBlank() })
            }
            if (sops.isEmpty()) {
                _dicomViewerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = sopsResult.exceptionOrNull()?.localizedMessage
                            ?: "No SOPInstanceUIDs returned by TCIA for this series."
                    )
                }
                return@launch
            }
            val startIdx = initialSopUid?.let { uid -> sops.indexOf(uid).takeIf { it >= 0 } } ?: (sops.size / 2).coerceAtLeast(0)
            _dicomViewerState.update { it.copy(sopUids = sops, currentSliceIndex = startIdx) }
            loadDicomSlice(study.seriesInstanceUid, sops[startIdx], resetWindow = true)
        }
    }

    fun navigateDicomSlice(index: Int) {
        val state = _dicomViewerState.value
        val study = state.study ?: return
        if (index !in state.sopUids.indices || index == state.currentSliceIndex) return
        _dicomViewerState.update { it.copy(currentSliceIndex = index, isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            loadDicomSlice(study.seriesInstanceUid, state.sopUids[index], resetWindow = false)
        }
    }

    private suspend fun loadDicomSlice(seriesUid: String, sopUid: String, resetWindow: Boolean) {
        tciaRepository.fetchAndParseDicom(seriesUid, sopUid)
            .onSuccess { parsed ->
                _dicomViewerState.update { current ->
                    current.copy(
                        parsedDicom = parsed,
                        windowWidth = if (resetWindow) parsed.defaultWindowWidth else current.windowWidth,
                        windowLevel = if (resetWindow) parsed.defaultWindowCenter else current.windowLevel,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            }
            .onFailure { err ->
                _dicomViewerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Failed to download DICOM frame from TCIA"
                    )
                }
            }
    }

    fun updateWindow(width: Float, level: Float) {
        _dicomViewerState.update { it.copy(windowWidth = width.coerceAtLeast(1f), windowLevel = level) }
    }

    fun toggleInvert() {
        _dicomViewerState.update { it.copy(invert = !it.invert) }
    }

    fun closeDicomViewer() {
        _dicomViewerState.value = DicomViewerState()
    }

    fun loadInlineDicomSeries(
        study: ImagingStudyRecord,
        initialSopUid: String? = study.defaultSopInstanceUid
    ) {
        if (_inlineDicomState.value.study?.seriesInstanceUid == study.seriesInstanceUid &&
            _inlineDicomState.value.parsedDicom != null
        ) {
            return
        }
        viewModelScope.launch {
            _inlineDicomState.value = DicomViewerState(study = study, isLoading = true)
            val sopsResult = tciaRepository.fetchSopUids(study.seriesInstanceUid)
            val sops = sopsResult.getOrElse {
                listOfNotNull(initialSopUid?.takeIf { s -> s.isNotBlank() })
            }
            if (sops.isEmpty()) {
                _inlineDicomState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = sopsResult.exceptionOrNull()?.localizedMessage
                            ?: "No SOPInstanceUIDs returned by TCIA for this series."
                    )
                }
                return@launch
            }
            val startIdx = initialSopUid?.takeIf { it.isNotBlank() }?.let { uid ->
                sops.indexOf(uid).takeIf { it >= 0 }
            } ?: (sops.size / 2).coerceAtLeast(0)
            _inlineDicomState.update { it.copy(sopUids = sops, currentSliceIndex = startIdx) }
            loadInlineDicomSlice(study.seriesInstanceUid, sops[startIdx], resetWindow = true)
        }
    }

    fun navigateInlineSlice(index: Int) {
        val state = _inlineDicomState.value
        val study = state.study ?: return
        if (index !in state.sopUids.indices || index == state.currentSliceIndex) return
        _inlineDicomState.update { it.copy(currentSliceIndex = index, isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            loadInlineDicomSlice(study.seriesInstanceUid, state.sopUids[index], resetWindow = false)
        }
    }

    private suspend fun loadInlineDicomSlice(seriesUid: String, sopUid: String, resetWindow: Boolean) {
        tciaRepository.fetchAndParseDicom(seriesUid, sopUid)
            .onSuccess { parsed ->
                _inlineDicomState.update { current ->
                    current.copy(
                        parsedDicom = parsed,
                        windowWidth = if (resetWindow) parsed.defaultWindowWidth else current.windowWidth,
                        windowLevel = if (resetWindow) parsed.defaultWindowCenter else current.windowLevel,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            }
            .onFailure { err ->
                _inlineDicomState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Failed to download DICOM frame from TCIA"
                    )
                }
            }
    }

    fun updateInlineWindow(width: Float, level: Float) {
        _inlineDicomState.update { it.copy(windowWidth = width.coerceAtLeast(1f), windowLevel = level) }
    }

    fun toggleInlineInvert() {
        _inlineDicomState.update { it.copy(invert = !it.invert) }
    }

    // Student Progress Persistence
    fun recordLessonOpened(lessonTitle: String, markCompleted: Boolean) {
        viewModelScope.launch {
            val profile = (userProfile.value as? UiState.Success)?.data
            repository.recordLessonActivity(
                userId = currentUserId,
                lessonTitle = lessonTitle,
                currentRecent = profile?.recentLessons ?: emptyList(),
                incrementCount = markCompleted
            )
        }
    }

    fun toggleBookmark(itemId: String) {
        viewModelScope.launch {
            val profile = (userProfile.value as? UiState.Success)?.data
            repository.toggleBookmark(currentUserId, itemId, profile?.bookmarkedIds ?: emptyList())
        }
    }

    fun syncLanguageToProfile(langCode: String) {
        viewModelScope.launch {
            repository.updatePreferredLanguage(currentUserId, langCode)
        }
    }

    fun submitCaseAttempt(
        case: RadiologyCase,
        selectedIndex: Int,
        hintsUsed: Int,
        responseTimeSec: Int
    ) {
        viewModelScope.launch {
            val profile = (userProfile.value as? UiState.Success)?.data
            val isCorrect = selectedIndex == case.correctIndex
            repository.recordCaseAttempt(
                userId = currentUserId,
                caseId = case.id,
                caseTitle = case.titleEn,
                selectedIndex = selectedIndex,
                correct = isCorrect,
                hintsUsed = hintsUsed,
                responseTimeSec = responseTimeSec,
                currentRecentCases = profile?.recentCases ?: emptyList(),
                currentAchievements = profile?.achievements ?: emptyList(),
                currentSolvedCount = profile?.casesSolvedCount ?: 0L
            ).onFailure { err ->
                _actionMessage.value = err.localizedMessage
            }
        }
    }

    fun submitFlashcardReview(cardId: String, knowIt: Boolean, saved: Boolean) {
        viewModelScope.launch {
            val current = flashcardProgress.value.firstOrNull { it.cardId == cardId }
            val nextIntervalDays = if (knowIt) {
                val count = (current?.reviewCount ?: 0L).toInt()
                when {
                    count <= 0 -> 1
                    count == 1 -> 3
                    else -> 7
                }
            } else {
                0
            }
            repository.saveFlashcardProgress(
                userId = currentUserId,
                cardId = cardId,
                confidence = if (knowIt) "know" else "review",
                saved = saved,
                nextIntervalDays = nextIntervalDays
            ).onFailure { err ->
                _actionMessage.value = err.localizedMessage
            }
        }
    }

    fun submitErrorReport(targetId: String, targetType: String, description: String) {
        viewModelScope.launch {
            repository.submitErrorReport(currentUserId, targetId, targetType, description)
                .onSuccess { _actionMessage.value = "Report submitted to RT.Mustafaa admin review." }
                .onFailure { err -> _actionMessage.value = err.localizedMessage }
        }
    }

    // Owner Admin Actions
    fun adminSaveDataSource(entry: DataSourceRegistryEntry) {
        viewModelScope.launch {
            repository.upsertDataSource(entry)
                .onSuccess { _actionMessage.value = "Source saved." }
                .onFailure { _actionMessage.value = it.localizedMessage }
        }
    }

    fun adminDeleteDataSource(sourceId: String) {
        viewModelScope.launch {
            repository.deleteDataSource(sourceId)
                .onSuccess { _actionMessage.value = "Source removed." }
                .onFailure { _actionMessage.value = it.localizedMessage }
        }
    }

    fun adminSaveCustomResource(resource: CustomResourceRecord) {
        viewModelScope.launch {
            repository.upsertCustomResource(resource)
                .onSuccess { _actionMessage.value = "Resource published." }
                .onFailure { _actionMessage.value = it.localizedMessage }
        }
    }

    fun adminTogglePublishResource(resourceId: String, published: Boolean) {
        viewModelScope.launch {
            repository.toggleCustomResourcePublish(resourceId, published)
                .onFailure { _actionMessage.value = it.localizedMessage }
        }
    }

    fun adminUpdateSubscription(targetUid: String, tier: String, status: String) {
        viewModelScope.launch {
            repository.setStudentSubscription(targetUid, tier, status)
                .onSuccess { _actionMessage.value = "Subscription updated." }
                .onFailure { _actionMessage.value = it.localizedMessage }
        }
    }

    fun adminResolveReport(reportId: String) {
        viewModelScope.launch {
            repository.resolveErrorReport(reportId)
                .onSuccess { _actionMessage.value = "Report marked resolved." }
                .onFailure { _actionMessage.value = it.localizedMessage }
        }
    }

    // --- External Anatomy Resource Policy & Credential Management ---

    fun buildAuthorizedBioDigitalHtml(embedUrl: String): String? {
        val policy = anatomySourcePolicies.value.firstOrNull {
            it.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL
        } ?: return null
        if (!policy.commercialUsePermitted || !policy.embeddingPermitted) return null
        if (!ExternalUrlValidator.isAllowedEmbedUrl(policy.sourceKey, embedUrl)) return null
        val ownerCred = ownerIntegrations.value.firstOrNull {
            it.sourceKey == VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL
        }
        val devKey = externalAnatomyService.resolveBioDigitalDeveloperKey(ownerCred)
        if (devKey.isBlank() && !embedUrl.contains("dk=")) return null
        return externalAnatomyService.buildBioDigitalViewerHtml(embedUrl, devKey)
    }

    fun adminBuildBioDigitalTestViewerHtml(
        policy: AnatomySourcePolicyRecord,
        cred: OwnerIntegrationCredentialRecord?
    ): String? {
        if (!policy.commercialUsePermitted) return null
        val devKey = externalAnatomyService.resolveBioDigitalDeveloperKey(cred)
        val modelId = cred?.biodigitalModelId?.trim().orEmpty()
        val candidateUrl = policy.embedUrl.trim().ifBlank {
            if (modelId.isNotBlank()) "https://human.biodigital.com/viewer/?id=${java.net.URLEncoder.encode(modelId, "UTF-8")}"
            else ""
        }
        if (candidateUrl.isBlank() || !ExternalUrlValidator.isAllowedEmbedUrl(policy.sourceKey, candidateUrl)) return null
        if (devKey.isBlank() && !candidateUrl.contains("dk=")) return null
        return externalAnatomyService.buildBioDigitalViewerHtml(candidateUrl, devKey)
    }

    fun adminReportBioDigitalViewerResult(
        policy: AnatomySourcePolicyRecord,
        cred: OwnerIntegrationCredentialRecord?,
        loadedSuccessfully: Boolean,
        detail: String
    ) {
        viewModelScope.launch {
            val apiVerified = cred?.apiAuthVerified == true
            val newStatus = when {
                !policy.commercialUsePermitted -> ConnectionHealthStatus.LICENSE_RESTRICTED
                !loadedSuccessfully -> ConnectionHealthStatus.VIEWER_LOAD_FAILED
                apiVerified -> ConnectionHealthStatus.API_AUTH_SUCCESS
                else -> ConnectionHealthStatus.NOT_CONFIGURED
            }
            val combinedDetail = if (loadedSuccessfully) {
                if (apiVerified) {
                    "Connected: 3D WebView HumanAPI ready + Server-side Content API auth both verified. ($detail)"
                } else {
                    "3D WebView HumanAPI loaded ($detail), but server-side Content API auth is NOT yet verified."
                }
            } else {
                "3D Viewer load failed: $detail"
            }
            val nowUtc = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
            val report = ConnectionTestReport(
                sourceKey = policy.sourceKey,
                sourceName = policy.sourceName,
                status = newStatus,
                detailMessage = combinedDetail,
                testedAtUtc = nowUtc,
                apiAuthSucceeded = apiVerified,
                viewerLoadSucceeded = loadedSuccessfully
            )
            _connectionTestReports.update { it + (policy.sourceKey to report) }
            if (_isOwnerAdmin.value) {
                repository.upsertAnatomySourcePolicy(
                    policy.copy(
                        connectionStatus = newStatus.name,
                        connectionDetail = combinedDetail.take(600),
                        lastVerifiedAt = report.testedAtUtc
                    )
                )
                cred?.let {
                    repository.upsertOwnerIntegration(
                        it.copy(
                            viewerLoadVerified = loadedSuccessfully,
                            lastTestStatus = newStatus.name,
                            lastTestDetail = combinedDetail.take(800)
                        )
                    )
                }
            }
            _actionMessage.value = "${policy.sourceName}: ${newStatus.labelEn}"
        }
    }

    fun testTeachMeAnatomyUrl(url: String) {
        viewModelScope.launch {
            _testingSourceKey.value = VerifiedExternalAnatomyCatalog.SOURCE_KEY_TEACHME
            val report = externalAnatomyService.testTeachMeAnatomyLink(url)
            _connectionTestReports.update { it + (url to report) + (report.sourceKey to report) }
            _testingSourceKey.value = null
        }
    }

    fun adminSaveAnatomyPolicy(policy: AnatomySourcePolicyRecord) {
        viewModelScope.launch {
            if (policy.sourceName.isBlank() || policy.resourceCategory.isBlank() || policy.licenseStatus.isBlank()) {
                _actionMessage.value = "Source name, category, and license status are required."
                return@launch
            }
            if (!ExternalUrlValidator.isSafeExternalHttpsUrl(policy.originalUrl)) {
                _actionMessage.value = "Rejected: Original URL must be a valid public HTTPS URL."
                return@launch
            }
            if (policy.embedUrl.isNotBlank() && !ExternalUrlValidator.isAllowedEmbedUrl(policy.sourceKey, policy.embedUrl)) {
                _actionMessage.value = "Rejected: Embed URL must be HTTPS from the official source domain."
                return@launch
            }
            if (policy.embeddingPermitted && !policy.commercialUsePermitted) {
                _actionMessage.value = "Commercial permission must be verified before enabling in-app embedding."
                return@launch
            }
            repository.upsertAnatomySourcePolicy(policy)
                .onSuccess { _actionMessage.value = "${policy.sourceName} policy saved." }
                .onFailure { _actionMessage.value = it.localizedMessage }
        }
    }

    fun adminSaveOwnerIntegration(cred: OwnerIntegrationCredentialRecord) {
        viewModelScope.launch {
            if (cred.backendProxyUrl.isNotBlank() && !ExternalUrlValidator.isSafeExternalHttpsUrl(cred.backendProxyUrl)) {
                _actionMessage.value = "Rejected: Server-side proxy URL must be a valid public HTTPS URL."
                return@launch
            }
            repository.upsertOwnerIntegration(cred)
                .onSuccess { _actionMessage.value = "Integration config saved (owner-only; secrets stay server-side)." }
                .onFailure { _actionMessage.value = it.localizedMessage }
        }
    }

    fun adminTestExternalSource(
        policyOverride: AnatomySourcePolicyRecord? = null,
        credOverride: OwnerIntegrationCredentialRecord? = null
    ) {
        val targetPolicy = policyOverride ?: return
        viewModelScope.launch {
            _testingSourceKey.value = targetPolicy.sourceKey
            val (report, models) = when (targetPolicy.sourceKey) {
                VerifiedExternalAnatomyCatalog.SOURCE_KEY_ZYGOTE ->
                    externalAnatomyService.testZygoteBodyIntegration(targetPolicy) to emptyList()
                VerifiedExternalAnatomyCatalog.SOURCE_KEY_BIODIGITAL -> {
                    val idToken = repository.getCurrentUserIdToken()
                    externalAnatomyService.testBioDigitalIntegration(targetPolicy, credOverride, idToken)
                }
                else ->
                    externalAnatomyService.testTeachMeAnatomyLink(targetPolicy.originalUrl) to emptyList()
            }
            _connectionTestReports.update { it + (targetPolicy.sourceKey to report) }
            if (models.isNotEmpty()) {
                _bioDigitalModels.value = models
            }

            // Persist real verified test outcome (never fake connected)
            if (_isOwnerAdmin.value) {
                repository.upsertAnatomySourcePolicy(
                    targetPolicy.copy(
                        connectionStatus = report.status.name,
                        connectionDetail = report.detailMessage.take(600),
                        lastVerifiedAt = report.testedAtUtc
                    )
                )
                credOverride?.let {
                    repository.upsertOwnerIntegration(
                        it.copy(
                            apiAuthVerified = report.apiAuthSucceeded,
                            viewerLoadVerified = report.viewerLoadSucceeded,
                            lastTestStatus = report.status.name,
                            lastTestHttpCode = (report.httpCode ?: 0).toLong(),
                            lastTestDetail = report.detailMessage.take(800)
                        )
                    )
                }
            }
            _actionMessage.value = "${report.sourceName}: ${report.status.labelEn}"
            _testingSourceKey.value = null
        }
    }

    private fun isPureCancellation(error: Throwable): Boolean {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return firestoreError == null && error is CancellationException
    }

    private fun <T> unwrapError(error: Throwable, fallback: String): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("MainViewModel", fallback, root)
        return UiState.Error(root.localizedMessage ?: fallback)
    }
}
