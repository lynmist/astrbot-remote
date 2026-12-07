package app.lingyun.astrbot.remote.core.profile

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.astrPrefs: DataStore<Preferences> by preferencesDataStore(name = "astrbot_remote")

class DataStoreStringStore(private val context: Context) : StringStore {

    override fun observe(key: String): Flow<String?> =
        context.astrPrefs.data.map { prefs -> prefs[stringPreferencesKey(key)] }

    override suspend fun put(key: String, value: String) {
        context.astrPrefs.edit { prefs -> prefs[stringPreferencesKey(key)] = value }
    }
}
