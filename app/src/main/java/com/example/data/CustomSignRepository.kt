package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.CustomSignModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.lisanPrefs: DataStore<Preferences> by preferencesDataStore(name = "lisan_prefs")

data class UserPreferences(
    val autoSpeak: Boolean = true,
    val autoAdd: Boolean = true
)

class CustomSignRepository(
    private val context: Context,
    private val dao: CustomSignDao
) {
    private object Keys {
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val AUTO_ADD = booleanPreferencesKey("auto_add")
    }

    val customSigns: Flow<List<CustomSignModel>> = dao.observeAll().map { entities ->
        entities.mapNotNull { entity ->
            val samples = SignTransferCodec.decodeSamples(entity.samplesJson, entity.handCount)
            if (samples.isEmpty()) return@mapNotNull null
            CustomSignModel(
                id = entity.id,
                english = entity.english,
                amharic = entity.amharic,
                handCount = entity.handCount,
                samples = samples,
                createdAt = entity.createdAt
            )
        }
    }

    val preferences: Flow<UserPreferences> = context.lisanPrefs.data.map { prefs ->
        UserPreferences(
            autoSpeak = prefs[Keys.AUTO_SPEAK] ?: true,
            autoAdd = prefs[Keys.AUTO_ADD] ?: true
        )
    }

    suspend fun saveCustomSign(
        english: String,
        amharic: String,
        handCount: Int,
        samples: List<FloatArray>
    ): CustomSignModel {
        val cleanEnglish = english.trim()
        val cleanAmharic = amharic.trim()
        val existing = dao.getAllOnce().firstOrNull {
            it.english.equals(cleanEnglish, ignoreCase = true) && it.handCount == handCount
        }
        val id = existing?.id ?: "custom_${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val entity = CustomSignEntity(
            id = id,
            english = cleanEnglish,
            amharic = cleanAmharic,
            handCount = handCount,
            samplesJson = SignTransferCodec.encodeSamples(samples),
            createdAt = now
        )
        dao.upsert(entity)
        return CustomSignModel(
            id = id,
            english = cleanEnglish,
            amharic = cleanAmharic,
            handCount = handCount,
            samples = samples,
            createdAt = now
        )
    }

    suspend fun deleteCustomSign(id: String) {
        dao.deleteById(id)
    }

    suspend fun exportAllAsJson(): String {
        val models = dao.getAllOnce().mapNotNull { entity ->
            val samples = SignTransferCodec.decodeSamples(entity.samplesJson, entity.handCount)
            if (samples.isEmpty()) return@mapNotNull null
            CustomSignModel(
                id = entity.id,
                english = entity.english,
                amharic = entity.amharic,
                handCount = entity.handCount,
                samples = samples,
                createdAt = entity.createdAt
            )
        }
        return SignTransferCodec.encodeExportPayload(models)
    }

    suspend fun importFromJson(rawJson: String): Result<Int> {
        val decoded = SignTransferCodec.decodeImportPayload(rawJson)
        return decoded.map { models ->
            val entities = models.map { model ->
                CustomSignEntity(
                    id = model.id,
                    english = model.english,
                    amharic = model.amharic,
                    handCount = model.handCount,
                    samplesJson = SignTransferCodec.encodeSamples(model.samples),
                    createdAt = model.createdAt
                )
            }
            dao.upsertAll(entities)
            entities.size
        }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.lisanPrefs.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setAutoAdd(enabled: Boolean) {
        context.lisanPrefs.edit { it[Keys.AUTO_ADD] = enabled }
    }
}
