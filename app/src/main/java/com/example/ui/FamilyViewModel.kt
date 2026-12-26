package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.graph.FamilyGraphStore
import com.example.data.local.VanshavaliDatabase
import com.example.data.media.ThumbnailStorage
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.FamilyRepository
import com.example.domain.model.CustomRelationDef
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.Gender
import com.example.domain.model.KinEdge
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import com.example.service.AutoLinkContext
import com.example.service.FamilyService
import com.example.service.KinshipDictionaryEntry
import com.example.service.MemberSearchHit
import com.example.service.ProfileComparisonResult
import com.example.service.ProfileDetailPresentation
import com.example.service.TreePresentation
import com.example.service.sync.DriveAuthOutcome
import com.example.service.sync.DriveSyncResult
import com.example.service.sync.GoogleAuthManager
import com.example.service.sync.GoogleDriveSyncService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MainTab {
    TREE,
    FIND_COMPARE,
    SYNC_RULES
}

enum class PendingDriveAction {
    SIGN_IN_ONLY,
    UPLOAD,
    DOWNLOAD
}

data class FamilyUiState(
    val isReady: Boolean = false,
    val activeTab: MainTab = MainTab.TREE,
    val allMembers: List<MemberProfile> = emptyList(),
    val autoLinkContexts: Map<String, AutoLinkContext> = emptyMap(),
    val customRelations: List<CustomRelationDef> = emptyList(),
    val dictionaryEntries: List<KinshipDictionaryEntry> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val selectedMemberId: String? = null,
    val treePresentation: TreePresentation = TreePresentation.empty(),
    val activeProfileDetail: ProfileDetailPresentation? = null,
    val profileRelativeSearchQuery: String = "",
    val profileRelativeHits: List<MemberSearchHit> = emptyList(),
    val findQuery: String = "",
    val findReferenceMemberId: String? = null,
    val findResults: List<MemberSearchHit> = emptyList(),
    val compareMemberAId: String? = null,
    val compareMemberBId: String? = null,
    val comparisonResult: ProfileComparisonResult? = null,
    val isDriveBusy: Boolean = false,
    val driveStatusMessage: String? = null
)

sealed class UiEvent {
    data class ShowMessage(val text: String) : UiEvent()
    data class LaunchDriveConsent(val intentSenderRequest: IntentSenderRequest) : UiEvent()
}

class FamilyViewModel(application: Application) : AndroidViewModel(application) {

    private val db = VanshavaliDatabase.getInstance(application)
    private val graphStore = FamilyGraphStore()
    private val repository = FamilyRepository(db.familyDao(), graphStore)
    private val prefsRepo = AppPreferencesRepository(application)
    private val thumbnailStorage = ThumbnailStorage(application)
    private val service = FamilyService(repository, prefsRepo, thumbnailStorage)
    private val authManager = GoogleAuthManager(application)
    private val driveSyncService = GoogleDriveSyncService()

    private val _activeTab = MutableStateFlow(MainTab.TREE)
    private val _selectedMemberId = MutableStateFlow<String?>(null)
    private val _openProfileMemberId = MutableStateFlow<String?>(null)
    private val _profileSearchQuery = MutableStateFlow("")
    private val _findQuery = MutableStateFlow("")
    private val _findReferenceId = MutableStateFlow<String?>(null)
    private val _compareAId = MutableStateFlow<String?>(null)
    private val _compareBId = MutableStateFlow<String?>(null)
    private val _isDriveBusy = MutableStateFlow(false)
    private val _driveMessage = MutableStateFlow<String?>(null)
    private val _collapsedBranchKeys = MutableStateFlow<Set<String>>(emptySet())

    private var pendingDriveAction: PendingDriveAction = PendingDriveAction.SIGN_IN_ONLY

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<FamilyUiState> = combine(
        service.snapshotFlow,
        service.preferencesFlow,
        _activeTab,
        _selectedMemberId,
        _openProfileMemberId,
        _profileSearchQuery,
        _findQuery,
        _findReferenceId,
        _compareAId,
        _compareBId,
        _isDriveBusy,
        _driveMessage,
        _collapsedBranchKeys
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val prefs = values[1] as AppPreferences
        val tab = values[2] as MainTab
        val selectedId = values[3] as String?
        val profileId = values[4] as String?
        val profileQuery = values[5] as String
        val findQ = values[6] as String
        val findRef = values[7] as String?
        val compA = values[8] as String?
        val compB = values[9] as String?
        val driveBusy = values[10] as Boolean
        val driveMsg = values[11] as String?
        @Suppress("UNCHECKED_CAST")
        val collapsedKeys = values[12] as Set<String>

        val members = service.getAllMembers()
        val effectiveAnchor = prefs.anchorMemberId?.takeIf { id -> members.any { it.id == id } }
            ?: members.firstOrNull()?.id
        val effectiveSelected = selectedId?.takeIf { id -> members.any { it.id == id } }
            ?: effectiveAnchor
        val effectiveFindRef = findRef?.takeIf { id -> members.any { it.id == id } }
            ?: effectiveAnchor
        val effectiveCompA = compA?.takeIf { id -> members.any { it.id == id } }
            ?: effectiveAnchor
        val effectiveCompB = compB?.takeIf { id -> members.any { it.id == id } }
            ?: members.firstOrNull { it.id != effectiveCompA }?.id

        val tree = service.buildTreePresentation(
            anchorId = effectiveAnchor,
            selectedId = effectiveSelected,
            language = prefs.languageMode,
            collapsedBranchKeys = collapsedKeys
        )
        val profileDetail = profileId?.let { service.getProfileDetail(it, effectiveAnchor, prefs.languageMode) }
        val profileHits = if (profileDetail != null && profileQuery.isNotBlank()) {
            service.findMembers(profileQuery, profileDetail.member.id, prefs.languageMode)
                .filter { it.member.id != profileDetail.member.id }
        } else {
            emptyList()
        }
        val findHits = service.findMembers(findQ, effectiveFindRef, prefs.languageMode)
        val comparison = if (effectiveCompA != null && effectiveCompB != null) {
            service.compareProfiles(effectiveCompA, effectiveCompB, prefs.languageMode)
        } else null

        FamilyUiState(
            isReady = true,
            activeTab = tab,
            allMembers = members,
            autoLinkContexts = service.getAutoLinkContextMap(),
            customRelations = service.getCustomRelations(),
            dictionaryEntries = service.getDictionary(),
            preferences = prefs.copy(anchorMemberId = effectiveAnchor),
            selectedMemberId = effectiveSelected,
            treePresentation = tree,
            activeProfileDetail = profileDetail,
            profileRelativeSearchQuery = profileQuery,
            profileRelativeHits = profileHits,
            findQuery = findQ,
            findReferenceMemberId = effectiveFindRef,
            findResults = findHits,
            compareMemberAId = effectiveCompA,
            compareMemberBId = effectiveCompB,
            comparisonResult = comparison,
            isDriveBusy = driveBusy,
            driveStatusMessage = driveMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FamilyUiState()
    )

    init {
        viewModelScope.launch {
            service.initialize()
        }
    }

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
    }

    fun selectNode(memberId: String) {
        _selectedMemberId.value = memberId
    }

    fun toggleBranchCollapse(branchKey: String) {
        val current = _collapsedBranchKeys.value.toMutableSet()
        if (!current.add(branchKey)) {
            current.remove(branchKey)
        }
        _collapsedBranchKeys.value = current
    }

    fun expandAllBranches() {
        _collapsedBranchKeys.value = emptySet()
    }

    fun openProfile(memberId: String) {
        _selectedMemberId.value = memberId
        _profileSearchQuery.value = ""
        _openProfileMemberId.value = memberId
    }

    fun closeProfile() {
        _openProfileMemberId.value = null
        _profileSearchQuery.value = ""
    }

    fun updateProfileRelativeSearch(query: String) {
        _profileSearchQuery.value = query
    }

    fun setAnchorMember(memberId: String) {
        viewModelScope.launch {
            service.setAnchorMember(memberId)
            _events.emit(UiEvent.ShowMessage("Perspective switched"))
        }
    }

    fun toggleLanguage(mode: LanguageMode) {
        viewModelScope.launch {
            service.setLanguageMode(mode)
        }
    }

    fun updateFindQuery(query: String) {
        _findQuery.value = query
    }

    fun setFindReference(memberId: String) {
        _findReferenceId.value = memberId
    }

    fun setCompareMembers(memberAId: String?, memberBId: String?) {
        _compareAId.value = memberAId
        _compareBId.value = memberBId
    }

    fun saveMemberAndOptionalRelation(
        existingId: String?,
        fullName: String,
        nickName: String,
        gender: Gender,
        birthDate: String,
        location: String,
        phone: String,
        email: String,
        notes: String,
        pickedPhotoUri: Uri?,
        existingPhotoPath: String?,
        linkToMemberId: String?,
        relationType: PrimitiveRelationType?,
        customRelationId: String?,
        elderOrderHint: ElderOrderHint,
        autoLinkFamilyContext: Boolean = true
    ) {
        viewModelScope.launch {
            val saved = service.addOrUpdateMember(
                existingId = existingId,
                fullName = fullName,
                nickName = nickName,
                gender = gender,
                birthDate = birthDate,
                location = location,
                phone = phone,
                email = email,
                notes = notes,
                pickedPhotoUri = pickedPhotoUri,
                existingPhotoPath = existingPhotoPath
            )
            if (linkToMemberId != null && relationType != null && linkToMemberId != saved.id) {
                // "saved is <relationType> of linkToMemberId"
                service.addRelation(
                    sourceMemberId = saved.id,
                    targetMemberId = linkToMemberId,
                    relationType = relationType,
                    customRelationId = customRelationId,
                    elderOrderHint = elderOrderHint,
                    autoLinkFamilyContext = autoLinkFamilyContext
                )
            }
            _selectedMemberId.value = saved.id
            _events.emit(
                UiEvent.ShowMessage(
                    if (existingId == null) "Added ${saved.fullName}" else "Updated ${saved.fullName}"
                )
            )
        }
    }

    fun addRelationBetweenExisting(
        sourceMemberId: String,
        targetMemberId: String,
        relationType: PrimitiveRelationType,
        customRelationId: String?,
        elderOrderHint: ElderOrderHint,
        autoLinkFamilyContext: Boolean = true
    ) {
        viewModelScope.launch {
            service.addRelation(
                sourceMemberId = sourceMemberId,
                targetMemberId = targetMemberId,
                relationType = relationType,
                customRelationId = customRelationId,
                elderOrderHint = elderOrderHint,
                autoLinkFamilyContext = autoLinkFamilyContext
            )
            _events.emit(UiEvent.ShowMessage("Relationship connected"))
        }
    }

    fun removeRelation(edge: KinEdge) {
        viewModelScope.launch {
            service.removeRelation(edge)
            _events.emit(UiEvent.ShowMessage("Relationship removed"))
        }
    }

    fun deleteMember(memberId: String) {
        viewModelScope.launch {
            val anchor = uiState.value.preferences.anchorMemberId
            service.deleteMember(memberId, anchor)
            if (_openProfileMemberId.value == memberId) {
                _openProfileMemberId.value = null
            }
            _events.emit(UiEvent.ShowMessage("Member removed"))
        }
    }

    fun addCustomRelationDefinition(
        hinglishLabel: String,
        englishLabel: String,
        inverseHinglishLabel: String,
        inverseEnglishLabel: String,
        maleVariantHinglish: String,
        femaleVariantHinglish: String,
        extraTranslations: Map<String, String> = emptyMap(),
        onCreated: (CustomRelationDef) -> Unit = {}
    ) {
        viewModelScope.launch {
            val def = service.addCustomRelation(
                hinglishLabel = hinglishLabel,
                englishLabel = englishLabel,
                inverseHinglishLabel = inverseHinglishLabel,
                inverseEnglishLabel = inverseEnglishLabel,
                maleVariantHinglish = maleVariantHinglish,
                femaleVariantHinglish = femaleVariantHinglish,
                extraTranslations = extraTranslations
            )
            onCreated(def)
            _events.emit(UiEvent.ShowMessage("Added relation '${def.hinglishLabel}'"))
        }
    }

    fun loadSampleFamily() {
        viewModelScope.launch {
            service.seedSampleExtendedFamily()
            _events.emit(UiEvent.ShowMessage("Loaded sample extended family tree"))
        }
    }

    suspend fun generateExportJson(): String {
        return service.exportToJson(uiState.value.preferences.anchorMemberId)
    }

    fun importFromJsonString(json: String) {
        viewModelScope.launch {
            try {
                val bundle = service.importFromJson(json)
                _selectedMemberId.value = bundle.anchorMemberId
                _events.emit(
                    UiEvent.ShowMessage("Imported ${bundle.snapshot.members.size} members & thumbnails")
                )
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage("Import failed: ${e.localizedMessage}"))
            }
        }
    }

    fun signInAndAuthorizeDrive(activity: Activity, action: PendingDriveAction) {
        viewModelScope.launch {
            pendingDriveAction = action
            _isDriveBusy.value = true
            _driveMessage.value = "Connecting with Google..."

            if (authManager.hasConfiguredWebClientId() &&
                uiState.value.preferences.googleUserEmail == null
            ) {
                val signInResult = authManager.signInWithCredentialManager(activity)
                signInResult.onSuccess { info ->
                    prefsRepo.setGoogleAccount(info.email, info.displayName)
                }
            }

            when (val authOutcome = authManager.authorizeDriveAccess(activity)) {
                is DriveAuthOutcome.Authorized -> {
                    executeDriveAction(authOutcome.accessToken, action)
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    _isDriveBusy.value = false
                    _events.emit(UiEvent.LaunchDriveConsent(authOutcome.intentSenderRequest))
                }
                is DriveAuthOutcome.Failed -> {
                    _isDriveBusy.value = false
                    _driveMessage.value = authOutcome.message
                    _events.emit(UiEvent.ShowMessage(authOutcome.message))
                }
            }
        }
    }

    fun handleDriveConsentResult(activity: Activity, data: Intent?) {
        viewModelScope.launch {
            _isDriveBusy.value = true
            val tokenResult = authManager.extractTokenFromIntent(activity, data)
            tokenResult.fold(
                onSuccess = { token ->
                    executeDriveAction(token, pendingDriveAction)
                },
                onFailure = { e ->
                    _isDriveBusy.value = false
                    val msg = e.localizedMessage ?: "Google Drive authorization cancelled"
                    _driveMessage.value = msg
                    _events.emit(UiEvent.ShowMessage(msg))
                }
            )
        }
    }

    private suspend fun executeDriveAction(accessToken: String, action: PendingDriveAction) {
        if (uiState.value.preferences.googleUserEmail == null) {
            val (email, name) = driveSyncService.fetchUserInfo(accessToken)
            if (email != null || name != null) {
                prefsRepo.setGoogleAccount(email ?: "Google Account", name)
            }
        }

        when (action) {
            PendingDriveAction.SIGN_IN_ONLY -> {
                _isDriveBusy.value = false
                val email = uiState.value.preferences.googleUserEmail ?: "Connected Google Account"
                _driveMessage.value = "Google Drive connected ($email)"
                _events.emit(UiEvent.ShowMessage("Signed in & Drive authorized"))
            }
            PendingDriveAction.UPLOAD -> {
                val json = generateExportJson()
                when (val res = driveSyncService.uploadFamilyJson(accessToken, json)) {
                    is DriveSyncResult.Success -> {
                        prefsRepo.setLastDriveSync(System.currentTimeMillis(), res.fileId)
                        _driveMessage.value = res.message
                        _events.emit(UiEvent.ShowMessage(res.message))
                    }
                    is DriveSyncResult.Error -> {
                        _driveMessage.value = res.message
                        _events.emit(UiEvent.ShowMessage(res.message))
                    }
                    is DriveSyncResult.Downloaded -> Unit
                }
                _isDriveBusy.value = false
            }
            PendingDriveAction.DOWNLOAD -> {
                when (val res = driveSyncService.downloadFamilyJson(accessToken)) {
                    is DriveSyncResult.Downloaded -> {
                        val bundle = service.importFromJson(res.jsonContent)
                        prefsRepo.setLastDriveSync(System.currentTimeMillis(), res.metadata.fileId)
                        _selectedMemberId.value = bundle.anchorMemberId
                        val msg = "Restored ${bundle.snapshot.members.size} members from Drive"
                        _driveMessage.value = msg
                        _events.emit(UiEvent.ShowMessage(msg))
                    }
                    is DriveSyncResult.Error -> {
                        _driveMessage.value = res.message
                        _events.emit(UiEvent.ShowMessage(res.message))
                    }
                    is DriveSyncResult.Success -> Unit
                }
                _isDriveBusy.value = false
            }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            authManager.signOut()
            prefsRepo.setGoogleAccount(null, null)
            _driveMessage.value = "Signed out of Google account"
            _events.emit(UiEvent.ShowMessage("Signed out"))
        }
    }
}
