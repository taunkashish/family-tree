package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.MemberProfile
import com.example.service.MemberSearchHit
import com.example.service.ProfileComparisonResult
import com.example.ui.components.MemberAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FindAndCompareScreen(
    allMembers: List<MemberProfile>,
    findQuery: String,
    findReferenceMemberId: String?,
    findResults: List<MemberSearchHit>,
    compareMemberAId: String?,
    compareMemberBId: String?,
    comparisonResult: ProfileComparisonResult?,
    onFindQueryChange: (String) -> Unit,
    onSelectFindReference: (String) -> Unit,
    onSelectCompareMembers: (String?, String?) -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var modeIndex by remember { mutableIntStateOf(0) } // 0 = Find, 1 = Compare

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Find & Compare Kinship",
            style = MaterialTheme.typography.headlineMedium
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = modeIndex == 0,
                onClick = { modeIndex = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("find_mode_tab")
            ) {
                Text("Find Member")
            }
            SegmentedButton(
                selected = modeIndex == 1,
                onClick = { modeIndex = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("compare_mode_tab")
            ) {
                Text("Compare Two")
            }
        }

        if (allMembers.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Add family members in the Tree tab first to search or compare relationships.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(20.dp)
                )
            }
            return@Column
        }

        if (modeIndex == 0) {
            // Find by Name, Nickname, or Relation relative to chosen person
            var refExpanded by remember { mutableStateOf(false) }
            val refMember = allMembers.firstOrNull { it.id == findReferenceMemberId } ?: allMembers.first()

            ExposedDropdownMenuBox(expanded = refExpanded, onExpandedChange = { refExpanded = it }) {
                OutlinedTextField(
                    value = if (refMember.nickName.isNotBlank()) "${refMember.fullName} (${refMember.nickName})" else refMember.fullName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Relation Relative To") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(refExpanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = refExpanded, onDismissRequest = { refExpanded = false }) {
                    allMembers.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(if (m.nickName.isNotBlank()) "${m.fullName} (${m.nickName})" else m.fullName) },
                            onClick = {
                                onSelectFindReference(m.id)
                                refExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = findQuery,
                onValueChange = onFindQueryChange,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (findQuery.isNotEmpty()) {
                        IconButton(onClick = { onFindQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                label = { Text("Search name, nickname, or relation (e.g. Bhabhi, Chacha)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("find_member_search_input")
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(findResults, key = { it.member.id }) { hit ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(hit.member.id) }
                            .testTag("find_result_${hit.member.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MemberAvatar(member = hit.member, size = 48.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hit.member.nickName.isNotBlank()) {
                                            "${hit.member.fullName} (${hit.member.nickName})"
                                        } else hit.member.fullName,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    val sub = listOfNotNull(
                                        hit.member.location.takeIf { it.isNotBlank() },
                                        hit.member.birthDate.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            hit.relationFromReference?.let { rel ->
                                val badgeText = if (rel.hopCount == 0) {
                                    "Reference Person"
                                } else {
                                    val kind = if (rel.isDirect) "Direct" else "Indirect (${rel.hopCount} hops)"
                                    "${rel.label} of ${refMember.fullName.substringBefore(" ")} • $kind"
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                if (rel.pathEdgeDescriptions.isNotEmpty() && !rel.isDirect) {
                                    Text(
                                        text = rel.pathEdgeDescriptions.joinToString("  |  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Compare Two Profiles
            var expandA by remember { mutableStateOf(false) }
            var expandB by remember { mutableStateOf(false) }
            val memberA = allMembers.firstOrNull { it.id == compareMemberAId } ?: allMembers.first()
            val memberB = allMembers.firstOrNull { it.id == compareMemberBId } ?: allMembers.last()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = expandA,
                    onExpandedChange = { expandA = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = memberA.fullName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Person A") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expandA) },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expandA, onDismissRequest = { expandA = false }) {
                        allMembers.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.fullName) },
                                onClick = {
                                    onSelectCompareMembers(m.id, memberB.id)
                                    expandA = false
                                }
                            )
                        }
                    }
                }

                IconButton(onClick = { onSelectCompareMembers(memberB.id, memberA.id) }) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = "Swap members")
                }

                ExposedDropdownMenuBox(
                    expanded = expandB,
                    onExpandedChange = { expandB = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = memberB.fullName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Person B") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expandB) },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expandB, onDismissRequest = { expandB = false }) {
                        allMembers.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.fullName) },
                                onClick = {
                                    onSelectCompareMembers(memberA.id, m.id)
                                    expandB = false
                                }
                            )
                        }
                    }
                }
            }

            if (comparisonResult != null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            tonalElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onOpenProfile(comparisonResult.memberA.id) }
                                    ) {
                                        MemberAvatar(comparisonResult.memberA, size = 56.dp, isHighlighted = true)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(comparisonResult.memberA.fullName, style = MaterialTheme.typography.titleSmall)
                                    }
                                    Icon(
                                        Icons.Default.CompareArrows,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onOpenProfile(comparisonResult.memberB.id) }
                                    ) {
                                        MemberAvatar(comparisonResult.memberB, size = 56.dp, isHighlighted = true)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(comparisonResult.memberB.fullName, style = MaterialTheme.typography.titleSmall)
                                    }
                                }

                                HorizontalDivider()

                                Text(
                                    text = "${comparisonResult.memberB.fullName.substringBefore(" ")} is ${comparisonResult.memberA.fullName.substringBefore(" ")}'s:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = comparisonResult.relationBIsOfA.label,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    text = "${comparisonResult.memberA.fullName.substringBefore(" ")} is ${comparisonResult.memberB.fullName.substringBefore(" ")}'s:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = comparisonResult.relationAIsOfB.label,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )

                                HorizontalDivider()

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (comparisonResult.distance.connected) {
                                            "Distance: ${comparisonResult.distance.hopCount} hops"
                                        } else "Not connected",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = "Gen delta: ${comparisonResult.distance.generationDelta}",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    comparisonResult.ageDifferenceYears?.let { diff ->
                                        Text(
                                            text = "Age gap: ~$diff yrs",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }

                                if (comparisonResult.relationBIsOfA.pathEdgeDescriptions.isNotEmpty()) {
                                    Text(
                                        text = "Connecting Path:",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    comparisonResult.relationBIsOfA.pathEdgeDescriptions.forEach { step ->
                                        Text(
                                            text = "• $step",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
