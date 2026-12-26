package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.LanguageMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "vanshavali_prefs")

data class AppPreferences(
    val anchorMemberId: String? = null,
    val languageMode: LanguageMode = LanguageMode.HINGLISH,
    val googleUserEmail: String? = null,
    val googleUserName: String? = null,
    val lastDriveSyncAt: Long = 0L,
    val lastDriveFileId: String? = null
)

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val ANCHOR_MEMBER_ID = stringPreferencesKey("anchor_member_id")
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val GOOGLE_EMAIL = stringPreferencesKey("google_email")
        val GOOGLE_NAME = stringPreferencesKey("google_name")
        val LAST_DRIVE_SYNC_AT = longPreferencesKey("last_drive_sync_at")
        val LAST_DRIVE_FILE_ID = stringPreferencesKey("last_drive_file_id")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            anchorMemberId = prefs[Keys.ANCHOR_MEMBER_ID],
            languageMode = prefs[Keys.LANGUAGE_MODE]?.let { name ->
                LanguageMode.entries.firstOrNull { it.name == name }
            } ?: LanguageMode.HINGLISH,
            googleUserEmail = prefs[Keys.GOOGLE_EMAIL],
            googleUserName = prefs[Keys.GOOGLE_NAME],
            lastDriveSyncAt = prefs[Keys.LAST_DRIVE_SYNC_AT] ?: 0L,
            lastDriveFileId = prefs[Keys.LAST_DRIVE_FILE_ID]
        )
    }

    suspend fun setAnchorMemberId(memberId: String?) {
        context.dataStore.edit { prefs ->
            if (memberId == null) prefs.remove(Keys.ANCHOR_MEMBER_ID)
            else prefs[Keys.ANCHOR_MEMBER_ID] = memberId
        }
    }

    suspend fun setLanguageMode(mode: LanguageMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_MODE] = mode.name
        }
    }

    suspend fun setGoogleAccount(email: String?, name: String?) {
        context.dataStore.edit { prefs ->
            if (email == null) prefs.remove(Keys.GOOGLE_EMAIL) else prefs[Keys.GOOGLE_EMAIL] = email
            if (name == null) prefs.remove(Keys.GOOGLE_NAME) else prefs[Keys.GOOGLE_NAME] = name
        }
    }

    suspend fun setLastDriveSync(timestamp: Long, fileId: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_DRIVE_SYNC_AT] = timestamp
            if (fileId != null) prefs[Keys.LAST_DRIVE_FILE_ID] = fileId
        }
    }
}
