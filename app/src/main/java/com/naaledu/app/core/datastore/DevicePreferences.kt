package com.naaledu.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.naaledu.app.core.i18n.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.deviceDataStore: DataStore<Preferences> by preferencesDataStore(name = "device_prefs")

/** Per-device settings only (never synced): `language_code` and `active_farm_id`. */
@Singleton
class DevicePreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val store = context.deviceDataStore

    val language: Flow<AppLanguage> = store.data.map { AppLanguage.fromTag(it[LANGUAGE_CODE]) }

    val activeFarmId: Flow<String?> = store.data.map { it[ACTIVE_FARM_ID] }

    suspend fun setLanguage(language: AppLanguage) {
        store.edit { it[LANGUAGE_CODE] = language.tag }
    }

    suspend fun setActiveFarmId(farmId: String?) {
        store.edit { prefs ->
            if (farmId == null) prefs.remove(ACTIVE_FARM_ID) else prefs[ACTIVE_FARM_ID] = farmId
        }
    }

    private companion object {
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val ACTIVE_FARM_ID = stringPreferencesKey("active_farm_id")
    }
}
