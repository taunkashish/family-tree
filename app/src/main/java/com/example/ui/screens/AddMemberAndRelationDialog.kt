package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.CustomRelationDef
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.Gender
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import com.example.service.AutoLinkContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddOrEditMemberSheet(
    editingMember: MemberProfile?,
    defaultLinkTargetId: String?,
    allMembers: List<MemberProfile>,
    autoLinkContexts: Map<String, AutoLinkContext>,
    customRelations: List<CustomRelationDef>,
    onDismiss: () -> Unit,
    onSaveMember: (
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fullName by remember(editingMember) { mutableStateOf(editingMember?.fullName ?: "") }
    var nickName by remember(editingMember) { mutableStateOf(editingMember?.nickName ?: "") }
    var gender by remember(editingMember) { mutableStateOf(editingMember?.gender ?: Gender.MALE) }
    var birthDate by remember(editingMember) { mutableStateOf(editingMember?.birthDate ?: "") }
    var location by remember(editingMember) { mutableStateOf(editingMember?.location ?: "") }
    var phone by remember(editingMember) { mutableStateOf(editingMember?.phone ?: "") }
    var email by remember(editingMember) { mutableStateOf(editingMember?.email ?: "") }
    var notes by remember(editingMember) { mutableStateOf(editingMember?.notes ?: "") }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val availableTargets = remember(allMembers, editingMember) {
        allMembers.filter { it.id != editingMember?.id }
    }
    var selectedTargetId by remember(defaultLinkTargetId, availableTargets) {
        mutableStateOf(
            defaultLinkTargetId?.takeIf { id -> availableTargets.any { it.id == id } }
                ?: availableTargets.firstOrNull()?.id
        )
    }
    var selectedRelationType by remember {
        mutableStateOf(if (editingMember == null && availableTargets.isNotEmpty()) PrimitiveRelationType.CHILD_OF else null)
    }
    var selectedCustomId by remember { mutableStateOf<String?>(null) }
    var elderOrderHint by remember { mutableStateOf(ElderOrderHint.UNKNOWN) }
    var autoLinkFamilyContext by remember { mutableStateOf(true) }

    var showCustomCreator by remember { mutableStateOf(false) }
    var targetDropdownExpanded by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) pickedPhotoUri = uri }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingMember == null) "Add Family Member" else "Update Profile",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            // Photo picker avatar row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val existingPhotoFile = editingMember?.photoPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("pick_member_photo_button"),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        pickedPhotoUri != null -> AsyncImage(
                            model = pickedPhotoUri,
                            contentDescription = "Selected photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp)
                        )
                        existingPhotoFile != null -> AsyncImage(
                            model = existingPhotoFile,
                            contentDescription = "Current photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp)
                        )
                        else -> Icon(
                            Icons.Default.AddAPhoto,
                            contentDescription = "Add Photo",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Member Photo Thumbnail",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Stored compactly and included in JSON & Google Drive backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Full Name *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("member_full_name_input")
            )

            OutlinedTextField(
                value = nickName,
                onValueChange = { nickName = it },
                label = { Text("Nickname / Ghar ka Naam") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("member_nickname_input")
            )

            Text("Gender", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Gender.entries.forEach { g ->
                    FilterChip(
                        selected = gender == g,
                        onClick = { gender = g },
                        label = { Text(g.displayLabel) },
                        modifier = Modifier.testTag("gender_chip_${g.name.lowercase()}")
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = birthDate,
                    onValueChange = { birthDate = it },
                    label = { Text("Birth Date (YYYY-MM-DD)") },
                    placeholder = { Text("1995-08-14") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("member_birthdate_input")
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Location / City") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("member_location_input")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Family Notes / Origin") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (availableTargets.isNotEmpty() && editingMember == null) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Connect Relationship (Optional)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                val targetObj = availableTargets.firstOrNull { it.id == selectedTargetId }
                ExposedDropdownMenuBox(
                    expanded = targetDropdownExpanded,
                    onExpandedChange = { targetDropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = targetObj?.let {
                            if (it.nickName.isNotBlank()) "${it.fullName} (${it.nickName})" else it.fullName
                        } ?: "Select Relative",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Connected To") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = targetDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = targetDropdownExpanded,
                        onDismissRequest = { targetDropdownExpanded = false }
                    ) {
                        availableTargets.forEach { candidate ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (candidate.nickName.isNotBlank()) {
                                            "${candidate.fullName} (${candidate.nickName})"
                                        } else candidate.fullName
                                    )
                                },
                                onClick = {
                                    selectedTargetId = candidate.id
                                    targetDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                val subjectLabel = fullName.ifBlank { "This person" }
                val objectLabel = targetObj?.fullName ?: "relative"
                Text(
                    text = "$subjectLabel is ___ of $objectLabel:",
                    style = MaterialTheme.typography.labelLarge
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        PrimitiveRelationType.PARENT_OF to "Parent (Maa/Papa)",
                        PrimitiveRelationType.CHILD_OF to "Child (Beta/Beti)",
                        PrimitiveRelationType.SPOUSE_OF to "Spouse (Pati/Patni)",
                        PrimitiveRelationType.SIBLING_OF to "Sibling (Bhai/Behan)"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = selectedRelationType == type && selectedCustomId == null,
                            onClick = {
                                selectedRelationType = type
                                selectedCustomId = null
                            },
                            label = { Text(label) }
                        )
                    }
                    customRelations.forEach { custom ->
                        FilterChip(
                            selected = selectedRelationType == PrimitiveRelationType.CUSTOM && selectedCustomId == custom.id,
                            onClick = {
                                selectedRelationType = PrimitiveRelationType.CUSTOM
                                selectedCustomId = custom.id
                            },
                            label = { Text(custom.hinglishLabel) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showCustomCreator = !showCustomCreator },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("New Relation") },
                        modifier = Modifier.testTag("add_custom_relation_inline_chip")
                    )
                }

                if (selectedRelationType == PrimitiveRelationType.SIBLING_OF) {
                    Text(
                        text = "Birth order fallback (used if birth dates are empty):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = elderOrderHint == ElderOrderHint.UNKNOWN,
                            onClick = { elderOrderHint = ElderOrderHint.UNKNOWN },
                            label = { Text("Use Birth Dates") }
                        )
                        FilterChip(
                            selected = elderOrderHint == ElderOrderHint.SOURCE_ELDER,
                            onClick = { elderOrderHint = ElderOrderHint.SOURCE_ELDER },
                            label = { Text("$subjectLabel is Elder") }
                        )
                        FilterChip(
                            selected = elderOrderHint == ElderOrderHint.TARGET_ELDER,
                            onClick = { elderOrderHint = ElderOrderHint.TARGET_ELDER },
                            label = { Text("$objectLabel is Elder") }
                        )
                    }
                }

                val targetContext = selectedTargetId?.let { autoLinkContexts[it] }
                val autoLinkSummary = when (selectedRelationType) {
                    PrimitiveRelationType.CHILD_OF -> targetContext?.singleSpouseName?.let {
                        "Also link as child of spouse ($it)"
                    }
                    PrimitiveRelationType.SIBLING_OF -> targetContext?.parentNames?.takeIf { it.isNotEmpty() }?.let {
                        "Also link to existing parents (${it.joinToString(" & ")})"
                    }
                    PrimitiveRelationType.PARENT_OF -> targetContext?.siblingNames?.takeIf { it.isNotEmpty() }?.let {
                        "Also link as parent of siblings (${it.joinToString(", ")})"
                    }
                    else -> null
                }
                if (autoLinkSummary != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { autoLinkFamilyContext = !autoLinkFamilyContext }
                            .testTag("auto_link_context_row")
                    ) {
                        Checkbox(
                            checked = autoLinkFamilyContext,
                            onCheckedChange = { autoLinkFamilyContext = it }
                        )
                        Text(
                            text = autoLinkSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                if (showCustomCreator) {
                    InlineCustomRelationCard(
                        onSave = { hinglish, english, invHinglish, invEnglish, maleV, femaleV ->
                            onCreateCustomRelation(
                                hinglish,
                                english,
                                invHinglish,
                                invEnglish,
                                maleV,
                                femaleV
                            ) { created ->
                                selectedRelationType = PrimitiveRelationType.CUSTOM
                                selectedCustomId = created.id
                                showCustomCreator = false
                            }
                        },
                        onCancel = { showCustomCreator = false }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(12.dp))
                Button(
                    enabled = fullName.isNotBlank(),
                    onClick = {
                        onSaveMember(
                            editingMember?.id,
                            fullName,
                            nickName,
                            gender,
                            birthDate,
                            location,
                            phone,
                            email,
                            notes,
                            pickedPhotoUri,
                            editingMember?.photoPath,
                            selectedTargetId,
                            selectedRelationType,
                            selectedCustomId,
                            elderOrderHint,
                            autoLinkFamilyContext
                        )
                    },
                    modifier = Modifier.testTag("save_member_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (editingMember == null) "Save Member" else "Update")
                }
            }
        }
    }
}

@Composable
fun InlineCustomRelationCard(
    onSave: (
        hinglishLabel: String,
        englishLabel: String,
        inverseHinglishLabel: String,
        inverseEnglishLabel: String,
        maleVariant: String,
        femaleVariant: String
    ) -> Unit,
    onCancel: () -> Unit
) {
    var hinglish by remember { mutableStateOf("") }
    var english by remember { mutableStateOf("") }
    var invHinglish by remember { mutableStateOf("") }
    var invEnglish by remember { mutableStateOf("") }
    var maleVar by remember { mutableStateOf("") }
    var femaleVar by remember { mutableStateOf("") }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Create New Relation Term",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = hinglish,
                    onValueChange = { hinglish = it },
                    label = { Text("Hinglish Term *") },
                    placeholder = { Text("e.g. Muhbola Bhai") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = english,
                    onValueChange = { english = it },
                    label = { Text("English Term") },
                    placeholder = { Text("e.g. Adopted Brother") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = invHinglish,
                    onValueChange = { invHinglish = it },
                    label = { Text("Inverse Hinglish") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = invEnglish,
                    onValueChange = { invEnglish = it },
                    label = { Text("Inverse English") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = maleVar,
                    onValueChange = { maleVar = it },
                    label = { Text("Male Variant") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = femaleVar,
                    onValueChange = { femaleVar = it },
                    label = { Text("Female Variant") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onCancel) { Text("Cancel") }
                Button(
                    enabled = hinglish.isNotBlank(),
                    onClick = {
                        onSave(hinglish, english, invHinglish, invEnglish, maleVar, femaleVar)
                    }
                ) {
                    Text("Add Term")
                }
            }
        }
    }
}
