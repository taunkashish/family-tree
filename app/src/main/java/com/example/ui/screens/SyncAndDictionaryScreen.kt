package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppPreferences
import com.example.service.KinshipDictionaryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncAndDictionaryScreen(
    preferences: AppPreferences,
    memberCount: Int,
    dictionaryEntries: List<KinshipDictionaryEntry>,
    isDriveBusy: Boolean,
    driveStatusMessage: String?,
    onGoogleSignInClick: () -> Unit,
    onSyncUploadDrive: () -> Unit,
    onRestoreFromDrive: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onExportLocalJson: () -> Unit,
    onImportLocalJson: () -> Unit,
    onCreateCustomRelation: (
        hinglishLabel: String,
        englishLabel: String,
        inverseHinglishLabel: String,
        inverseEnglishLabel: String,
        maleVariant: String,
        femaleVariant: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var dictQuery by remember { mutableStateOf("") }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    val filteredDict = remember(dictionaryEntries, dictQuery) {
        val q = dictQuery.trim().lowercase()
        if (q.isEmpty()) dictionaryEntries
        else dictionaryEntries.filter {
            it.hinglish.lowercase().contains(q) ||
                it.english.lowercase().contains(q) ||
                it.meaning.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Cloud Sync & Kinship Rules",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        // Google Drive Sync Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Google Drive Backup",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Sign in with Google to sync vanshavali_family_tree.json (including member thumbnails) into a visible 'Vanshavali' folder in Google Drive.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (preferences.googleUserEmail != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preferences.googleUserName ?: "Google Account",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = preferences.googleUserEmail,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (preferences.lastDriveSyncAt > 0L) {
                                        val formatted = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                                            .format(Date(preferences.lastDriveSyncAt))
                                        Text(
                                            text = "Last synced: $formatted",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                TextButton(onClick = onSignOutGoogle) {
                                    Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sign Out")
                                }
                            }
                        }
                    }

                    if (!driveStatusMessage.isNullOrBlank()) {
                        Text(
                            text = driveStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (isDriveBusy) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Syncing with Google Drive...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    if (preferences.googleUserEmail == null) {
                        Button(
                            onClick = onGoogleSignInClick,
                            enabled = !isDriveBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("google_sign_in_drive_button")
                        ) {
                            Icon(Icons.Default.Login, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign in with Google & Connect Drive")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSyncUploadDrive,
                                enabled = !isDriveBusy && memberCount > 0,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_upload_button")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sync to Drive")
                            }
                            OutlinedButton(
                                onClick = onRestoreFromDrive,
                                enabled = !isDriveBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_restore_button")
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore")
                            }
                        }
                    }
                }
            }
        }

        // Portable JSON Export / Import Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Portable JSON Serialization",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Export or import your entire family hierarchy ($memberCount profiles, primitive relations, custom rules, and embedded photo thumbnails) as a single JSON file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportLocalJson,
                            enabled = memberCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_json_button")
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = onImportLocalJson,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_json_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import JSON")
                        }
                    }
                }
            }
        }

        // Kinship Dictionary & Custom Rules
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kinship Dictionary",
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedButton(
                    onClick = { showAddRuleDialog = true },
                    modifier = Modifier.testTag("add_custom_rule_dictionary_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Custom Term")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = dictQuery,
                onValueChange = { dictQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("Filter Hinglish or English kinship terms") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filteredDict) { entry ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (entry.isCustom) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = entry.hinglish,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = entry.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${entry.english} — ${entry.meaning}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showAddRuleDialog) {
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Add Custom Relation Term") },
            text = {
                InlineCustomRelationCard(
                    onSave = { h, e, ih, ie, mv, fv ->
                        onCreateCustomRelation(h, e, ih, ie, mv, fv)
                        showAddRuleDialog = false
                    },
                    onCancel = { showAddRuleDialog = false }
                )
            },
            confirmButton = {}
        )
    }
}
