package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.model.MemberProfile
import com.example.ui.FamilyViewModel
import com.example.ui.MainTab
import com.example.ui.UiEvent
import com.example.ui.VanshavaliContent
import com.example.ui.screens.AddOrEditMemberSheet
import com.example.ui.screens.MemberProfileSheet
import com.example.ui.theme.VanshavaliTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VanshavaliTheme {
                val viewModel: FamilyViewModel = viewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val context = LocalContext.current
                val activity = context as? Activity

                var showAddSheet by remember { mutableStateOf(false) }
                var editingMember by remember { mutableStateOf<MemberProfile?>(null) }
                var defaultLinkTargetId by remember { mutableStateOf<String?>(null) }

                val driveConsentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    activity?.let { act ->
                        viewModel.handleDriveConsentResult(act, result.data)
                    }
                }

                val exportJsonLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) {
                        scope.launch {
                            try {
                                val json = viewModel.generateExportJson()
                                withContext(Dispatchers.IO) {
                                    context.contentResolver.openOutputStream(uri)?.use { out ->
                                        out.write(json.toByteArray(Charsets.UTF_8))
                                    }
                                }
                                snackbarHostState.showSnackbar("Exported Vanshavali JSON with thumbnails")
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar("Export failed: ${e.localizedMessage}")
                            }
                        }
                    }
                }

                val importJsonLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        scope.launch {
                            try {
                                val json = withContext(Dispatchers.IO) {
                                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                                        it.readText()
                                    }.orEmpty()
                                }
                                if (json.isNotBlank()) {
                                    viewModel.importFromJsonString(json)
                                } else {
                                    snackbarHostState.showSnackbar("Selected file is empty")
                                }
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar("Import failed: ${e.localizedMessage}")
                            }
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        when (event) {
                            is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.text)
                            is UiEvent.LaunchDriveConsent -> driveConsentLauncher.launch(event.intentSenderRequest)
                        }
                    }
                }

                val navItems = listOf(
                    Triple(MainTab.TREE, "Tree", Pair(Icons.Filled.AccountTree, Icons.Outlined.AccountTree)),
                    Triple(MainTab.FIND_COMPARE, "Find", Pair(Icons.Filled.Search, Icons.Outlined.Search)),
                    Triple(MainTab.SYNC_RULES, "Sync", Pair(Icons.Filled.CloudSync, Icons.Outlined.CloudSync))
                )

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar {
                                    navItems.forEach { (tab, label, icons) ->
                                        val selected = state.activeTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { viewModel.selectTab(tab) },
                                            icon = {
                                                Icon(
                                                    if (selected) icons.first else icons.second,
                                                    contentDescription = label
                                                )
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail) {
                                NavigationRail {
                                    navItems.forEach { (tab, label, icons) ->
                                        val selected = state.activeTab == tab
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { viewModel.selectTab(tab) },
                                            icon = {
                                                Icon(
                                                    if (selected) icons.first else icons.second,
                                                    contentDescription = label
                                                )
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                VanshavaliContent(
                                    state = state,
                                    activity = activity,
                                    viewModel = viewModel,
                                    onOpenAddMember = { targetId ->
                                        editingMember = null
                                        defaultLinkTargetId = targetId
                                        showAddSheet = true
                                    },
                                    onExportJson = { exportJsonLauncher.launch("vanshavali_family_tree.json") },
                                    onImportJson = {
                                        importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    }
                                )
                            }
                        }
                    }
                }

                // Active Member Profile Sheet
                state.activeProfileDetail?.let { profileDetail ->
                    MemberProfileSheet(
                        detail = profileDetail,
                        allMembers = state.allMembers,
                        autoLinkContexts = state.autoLinkContexts,
                        customRelations = state.customRelations,
                        relativeSearchQuery = state.profileRelativeSearchQuery,
                        relativeSearchHits = state.profileRelativeHits,
                        onRelativeSearchQueryChange = viewModel::updateProfileRelativeSearch,
                        onDismiss = viewModel::closeProfile,
                        onEditMember = { memberToEdit ->
                            editingMember = memberToEdit
                            defaultLinkTargetId = null
                            showAddSheet = true
                        },
                        onAddNewRelative = { relativeTargetId ->
                            editingMember = null
                            defaultLinkTargetId = relativeTargetId
                            showAddSheet = true
                        },
                        onLinkExistingRelative = viewModel::addRelationBetweenExisting,
                        onCreateCustomRelation = { h, e, ih, ie, mv, fv, onCreated ->
                            viewModel.addCustomRelationDefinition(h, e, ih, ie, mv, fv, onCreated = onCreated)
                        },
                        onRemoveRelation = viewModel::removeRelation,
                        onSetAsAnchor = viewModel::setAnchorMember,
                        onOpenOtherProfile = viewModel::openProfile,
                        onDeleteMember = viewModel::deleteMember
                    )
                }

                // Add / Edit Member Modal Sheet
                if (showAddSheet) {
                    AddOrEditMemberSheet(
                        editingMember = editingMember,
                        defaultLinkTargetId = defaultLinkTargetId,
                        allMembers = state.allMembers,
                        autoLinkContexts = state.autoLinkContexts,
                        customRelations = state.customRelations,
                        onDismiss = { showAddSheet = false },
                        onSaveMember = { existingId, fullName, nickName, gender, birthDate, location, phone, email, notes, pickedPhotoUri, existingPhotoPath, linkToMemberId, relationType, customRelationId, elderHint, autoLink ->
                            viewModel.saveMemberAndOptionalRelation(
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
                                existingPhotoPath = existingPhotoPath,
                                linkToMemberId = linkToMemberId,
                                relationType = relationType,
                                customRelationId = customRelationId,
                                elderOrderHint = elderHint,
                                autoLinkFamilyContext = autoLink
                            )
                            showAddSheet = false
                        },
                        onCreateCustomRelation = { h, e, ih, ie, mv, fv, onCreated ->
                            viewModel.addCustomRelationDefinition(h, e, ih, ie, mv, fv, onCreated = onCreated)
                        }
                    )
                }
            }
        }
    }
}
