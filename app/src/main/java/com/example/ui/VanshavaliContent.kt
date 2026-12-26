package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.ui.screens.FindAndCompareScreen
import com.example.ui.screens.SyncAndDictionaryScreen
import com.example.ui.screens.TreeCanvasScreen
import android.app.Activity

@Composable
fun VanshavaliContent(
    state: FamilyUiState,
    activity: Activity?,
    viewModel: FamilyViewModel,
    onOpenAddMember: (defaultTargetId: String?) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state.activeTab) {
        MainTab.TREE -> {
            TreeCanvasScreen(
                tree = state.treePresentation,
                allMembers = state.allMembers,
                languageMode = state.preferences.languageMode,
                onToggleLanguage = viewModel::toggleLanguage,
                onSelectAnchor = viewModel::setAnchorMember,
                onSelectNode = viewModel::selectNode,
                onToggleBranchCollapse = viewModel::toggleBranchCollapse,
                onExpandAllBranches = viewModel::expandAllBranches,
                onOpenProfile = viewModel::openProfile,
                onAddNewMember = { onOpenAddMember(state.selectedMemberId) },
                onAddRelativeToSelected = { selectedId -> onOpenAddMember(selectedId) },
                onCompareSelectedWithAnchor = { anchorId, selectedId ->
                    viewModel.setCompareMembers(anchorId, selectedId)
                    viewModel.selectTab(MainTab.FIND_COMPARE)
                },
                onLoadSampleFamily = viewModel::loadSampleFamily,
                modifier = modifier
            )
        }

        MainTab.FIND_COMPARE -> {
            FindAndCompareScreen(
                allMembers = state.allMembers,
                findQuery = state.findQuery,
                findReferenceMemberId = state.findReferenceMemberId,
                findResults = state.findResults,
                compareMemberAId = state.compareMemberAId,
                compareMemberBId = state.compareMemberBId,
                comparisonResult = state.comparisonResult,
                onFindQueryChange = viewModel::updateFindQuery,
                onSelectFindReference = viewModel::setFindReference,
                onSelectCompareMembers = viewModel::setCompareMembers,
                onOpenProfile = viewModel::openProfile,
                modifier = modifier
            )
        }

        MainTab.SYNC_RULES -> {
            SyncAndDictionaryScreen(
                preferences = state.preferences,
                memberCount = state.allMembers.size,
                dictionaryEntries = state.dictionaryEntries,
                isDriveBusy = state.isDriveBusy,
                driveStatusMessage = state.driveStatusMessage,
                onGoogleSignInClick = {
                    activity?.let { viewModel.signInAndAuthorizeDrive(it, PendingDriveAction.SIGN_IN_ONLY) }
                },
                onSyncUploadDrive = {
                    activity?.let { viewModel.signInAndAuthorizeDrive(it, PendingDriveAction.UPLOAD) }
                },
                onRestoreFromDrive = {
                    activity?.let { viewModel.signInAndAuthorizeDrive(it, PendingDriveAction.DOWNLOAD) }
                },
                onSignOutGoogle = viewModel::signOutGoogle,
                onExportLocalJson = onExportJson,
                onImportLocalJson = onImportJson,
                onCreateCustomRelation = { h, e, ih, ie, mv, fv ->
                    viewModel.addCustomRelationDefinition(h, e, ih, ie, mv, fv)
                },
                modifier = modifier
            )
        }
    }
}
