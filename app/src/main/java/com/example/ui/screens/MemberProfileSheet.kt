package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CustomRelationDef
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.KinEdge
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import com.example.service.AutoLinkContext
import com.example.service.MemberSearchHit
import com.example.service.ProfileDetailPresentation
import com.example.ui.components.MemberAvatar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MemberProfileSheet(
    detail: ProfileDetailPresentation,
    allMembers: List<MemberProfile>,
    autoLinkContexts: Map<String, AutoLinkContext>,
    customRelations: List<CustomRelationDef>,
    relativeSearchQuery: String,
    relativeSearchHits: List<MemberSearchHit>,
    onRelativeSearchQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onEditMember: (MemberProfile) -> Unit,
    onAddNewRelative: (String) -> Unit,
    onLinkExistingRelative: (
        sourceMemberId: String,
        targetMemberId: String,
        type: PrimitiveRelationType,
        customRelationId: String?,
        elderHint: ElderOrderHint,
        autoLinkFamilyContext: Boolean
    ) -> Unit,
    onCreateCustomRelation: (
        hinglishLabel: String,
        englishLabel: String,
        inverseHinglishLabel: String,
        inverseEnglishLabel: String,
        maleVariant: String,
        femaleVariant: String,
        onCreated: (CustomRelationDef) -> Unit
    ) -> Unit,
    onRemoveRelation: (KinEdge) -> Unit,
    onSetAsAnchor: (String) -> Unit,
    onOpenOtherProfile: (String) -> Unit,
    onDeleteMember: (String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showConnectDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val member = detail.member

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MemberAvatar(member = member, size = 68.dp, isHighlighted = true)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = member.fullName,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (member.nickName.isNotBlank()) {
                        Text(
                            text = "Nickname: \"${member.nickName}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    detail.relationFromAnchor?.let { rel ->
                        Text(
                            text = if (rel.hopCount == 0) "Current Perspective (Me)" else "${rel.label} (${rel.hopCount} hops from Me)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close profile")
                }
            }

            // Quick Actions Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = { onEditMember(member) },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Edit Profile") },
                    modifier = Modifier.testTag("profile_edit_button")
                )
                AssistChip(
                    onClick = { onAddNewRelative(member.id) },
                    leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Add New Relative") },
                    modifier = Modifier.testTag("profile_add_new_relative_button")
                )
                AssistChip(
                    onClick = { showConnectDialog = true },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Link Existing") },
                    modifier = Modifier.testTag("profile_link_existing_button")
                )
                AssistChip(
                    onClick = { onSetAsAnchor(member.id) },
                    leadingIcon = { Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("View Tree as ${member.fullName.substringBefore(" ")}") },
                    modifier = Modifier.testTag("profile_set_anchor_button")
                )
            }

            // Details Card (Birth date, Location, Contact)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Profile Details • ${member.gender.displayLabel}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (member.birthDate.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Cake, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Born: ${member.birthDate}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (member.location.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(member.location, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (member.phone.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.clickable {
                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${member.phone}"))
                                context.startActivity(dial)
                            }
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = "Call", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Text(member.phone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    if (member.email.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.clickable {
                                val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${member.email}"))
                                context.startActivity(mail)
                            }
                        ) {
                            Icon(Icons.Default.Email, contentDescription = "Email", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Text(member.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    if (member.notes.isNotBlank()) {
                        Text(
                            text = member.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider()

            // Search Relation From This Profile Page (e.g. "Devrani" from Wife's profile!)
            Text(
                text = "Search Relative of ${member.fullName.substringBefore(" ")}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedTextField(
                value = relativeSearchQuery,
                onValueChange = onRelativeSearchQueryChange,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (relativeSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onRelativeSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                label = { Text("Search by relation (e.g. Devrani, Chacha) or name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_relative_search_input")
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Devrani", "Jeth", "Bhabhi", "Chacha", "Nanad", "Sasur").forEach { quickTerm ->
                    FilterChip(
                        selected = relativeSearchQuery.equals(quickTerm, ignoreCase = true),
                        onClick = {
                            onRelativeSearchQueryChange(
                                if (relativeSearchQuery.equals(quickTerm, ignoreCase = true)) "" else quickTerm
                            )
                        },
                        label = { Text(quickTerm) }
                    )
                }
            }

            if (relativeSearchQuery.isNotBlank()) {
                if (relativeSearchHits.isEmpty()) {
                    Text(
                        text = "No matching relative found for \"$relativeSearchQuery\" from ${member.fullName}'s perspective.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        relativeSearchHits.forEach { hit ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenOtherProfile(hit.member.id) }
                                    .testTag("profile_relative_hit_${hit.member.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MemberAvatar(member = hit.member, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (hit.member.nickName.isNotBlank()) {
                                                "${hit.member.fullName} (${hit.member.nickName})"
                                            } else hit.member.fullName,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        hit.relationFromReference?.let { rel ->
                                            Text(
                                                text = "${rel.label} of ${member.fullName.substringBefore(" ")} • ${rel.hopCount} hops",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    TextButton(onClick = { onOpenOtherProfile(hit.member.id) }) {
                                        Text("View")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Direct Connections
            Text(
                text = "Direct Connections (${detail.directRelations.size})",
                style = MaterialTheme.typography.titleMedium
            )
            if (detail.directRelations.isEmpty()) {
                Text(
                    text = "No direct links yet. Tap 'Add New Relative' or 'Link Existing'.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    detail.directRelations.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenOtherProfile(item.relatedMember.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MemberAvatar(member = item.relatedMember, size = 38.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.relatedMember.fullName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${item.relationLabel} (${item.rawTypeLabel})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                IconButton(onClick = { onRemoveRelation(item.edge) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Remove relation",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Inferred Extended Family Connections from this profile
            if (detail.extendedInferredRelations.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Inferred Extended Kinship (${detail.extendedInferredRelations.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    detail.extendedInferredRelations.take(12).forEach { rel ->
                        val target = allMembers.firstOrNull { it.id == rel.toMemberId }
                        if (target != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenOtherProfile(target.id) }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(target.fullName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${rel.label} (${rel.hopCount}h)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Delete Profile", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showConnectDialog) {
        ConnectExistingRelativeDialog(
            sourceMember = member,
            candidates = allMembers.filter { it.id != member.id },
            autoLinkContexts = autoLinkContexts,
            customRelations = customRelations,
            onDismiss = { showConnectDialog = false },
            onLink = { targetId, relType, customId, hint, autoLink ->
                onLinkExistingRelative(targetId, member.id, relType, customId, hint, autoLink)
                showConnectDialog = false
            },
            onCreateCustomRelation = onCreateCustomRelation
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${member.fullName}?") },
            text = { Text("This removes their profile and direct connections from the family tree.") },
            confirmButton = {
                Button(onClick = {
                    showDeleteConfirm = false
                    onDeleteMember(member.id)
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ConnectExistingRelativeDialog(
    sourceMember: MemberProfile,
    candidates: List<MemberProfile>,
    autoLinkContexts: Map<String, AutoLinkContext>,
    customRelations: List<CustomRelationDef>,
    onDismiss: () -> Unit,
    onLink: (
        selectedRelativeId: String,
        relationType: PrimitiveRelationType,
        customRelationId: String?,
        elderHint: ElderOrderHint,
        autoLinkFamilyContext: Boolean
    ) -> Unit,
    onCreateCustomRelation: (
        hinglishLabel: String,
        englishLabel: String,
        inverseHinglishLabel: String,
        inverseEnglishLabel: String,
        maleVariant: String,
        femaleVariant: String,
        onCreated: (CustomRelationDef) -> Unit
    ) -> Unit
) {
    var selectedCandidateId by remember { mutableStateOf(candidates.firstOrNull()?.id) }
    var expanded by remember { mutableStateOf(false) }
    var relationType by remember { mutableStateOf(PrimitiveRelationType.SPOUSE_OF) }
    var customId by remember { mutableStateOf<String?>(null) }
    var elderHint by remember { mutableStateOf(ElderOrderHint.UNKNOWN) }
    var autoLinkFamilyContext by remember { mutableStateOf(true) }
    var showInlineCustom by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect Relative to ${sourceMember.fullName.substringBefore(" ")}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val chosen = candidates.firstOrNull { it.id == selectedCandidateId }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = chosen?.fullName ?: "Select member",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Relative") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        candidates.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c.fullName) },
                                onClick = {
                                    selectedCandidateId = c.id
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Text(
                    text = "${chosen?.fullName ?: "Selected"} is ___ of ${sourceMember.fullName}:",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        PrimitiveRelationType.PARENT_OF to "Parent",
                        PrimitiveRelationType.CHILD_OF to "Child",
                        PrimitiveRelationType.SPOUSE_OF to "Spouse",
                        PrimitiveRelationType.SIBLING_OF to "Sibling"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = relationType == type && customId == null,
                            onClick = {
                                relationType = type
                                customId = null
                            },
                            label = { Text(label) }
                        )
                    }
                    customRelations.forEach { custom ->
                        FilterChip(
                            selected = relationType == PrimitiveRelationType.CUSTOM && customId == custom.id,
                            onClick = {
                                relationType = PrimitiveRelationType.CUSTOM
                                customId = custom.id
                            },
                            label = { Text(custom.hinglishLabel) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showInlineCustom = !showInlineCustom },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("New Relation") }
                    )
                }

                val targetCtx = autoLinkContexts[sourceMember.id]
                val autoSummary = when (relationType) {
                    PrimitiveRelationType.CHILD_OF -> targetCtx?.singleSpouseName?.let {
                        "Also link as child of spouse ($it)"
                    }
                    PrimitiveRelationType.SIBLING_OF -> targetCtx?.parentNames?.takeIf { it.isNotEmpty() }?.let {
                        "Also link to existing parents (${it.joinToString(" & ")})"
                    }
                    else -> null
                }
                if (autoSummary != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { autoLinkFamilyContext = !autoLinkFamilyContext }
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = autoLinkFamilyContext,
                            onCheckedChange = { autoLinkFamilyContext = it }
                        )
                        Text(
                            text = autoSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                if (showInlineCustom) {
                    InlineCustomRelationCard(
                        onSave = { h, e, ih, ie, mv, fv ->
                            onCreateCustomRelation(h, e, ih, ie, mv, fv) { created ->
                                relationType = PrimitiveRelationType.CUSTOM
                                customId = created.id
                                showInlineCustom = false
                            }
                        },
                        onCancel = { showInlineCustom = false }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedCandidateId != null,
                onClick = {
                    selectedCandidateId?.let { onLink(it, relationType, customId, elderHint, autoLinkFamilyContext) }
                }
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
