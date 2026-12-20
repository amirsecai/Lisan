package com.example.data

import com.example.domain.CustomSignModel
import com.example.domain.SignFeatureExtractor
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.util.UUID

@JsonClass(generateAdapter = true)
data class ExportedSignDto(
    val id: String? = null,
    val english: String,
    val amharic: String = "",
    val handCount: Int? = null,
    val samples: List<List<Float>>,
    val createdAt: Long? = null
)

@JsonClass(generateAdapter = true)
data class SignTransferPayload(
    val app: String = "Lisan",
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val signs: List<ExportedSignDto>
)

/**
 * Shared JSON schema between the Android app and Lisan web app for exporting and importing
 * 1-hand (73 floats) and 2-hand (150 floats) custom signs across devices.
 */
object SignTransferCodec {
    private val moshi: Moshi = Moshi.Builder().build()

    private val samplesType = Types.newParameterizedType(
        List::class.java,
        Types.newParameterizedType(List::class.java, Float::class.javaObjectType)
    )
    private val samplesAdapter = moshi.adapter<List<List<Float>>>(samplesType)
    private val payloadAdapter = moshi.adapter(SignTransferPayload::class.java).indent("  ")

    fun encodeSamples(samples: List<FloatArray>): String {
        return samplesAdapter.toJson(samples.map { it.toList() })
    }

    fun decodeSamples(json: String, expectedHandCount: Int): List<FloatArray> {
        val expectedLength = expectedVectorLength(expectedHandCount)
        return try {
            val parsed = samplesAdapter.fromJson(json).orEmpty()
            parsed.mapNotNull { row ->
                if (row.size == expectedLength) row.toFloatArray() else null
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeExportPayload(signs: List<CustomSignModel>): String {
        val dtoList = signs.map { model ->
            ExportedSignDto(
                id = model.id,
                english = model.english,
                amharic = model.amharic,
                handCount = model.handCount,
                samples = model.samples.map { it.toList() },
                createdAt = model.createdAt
            )
        }
        return payloadAdapter.toJson(SignTransferPayload(signs = dtoList))
    }

    fun decodeImportPayload(rawJson: String): Result<List<CustomSignModel>> {
        return try {
            val payload = payloadAdapter.fromJson(rawJson)
                ?: return Result.failure(IllegalArgumentException("Invalid sign file format"))

            val now = System.currentTimeMillis()
            val validSigns = payload.signs.mapNotNull { dto ->
                val english = dto.english.trim()
                if (english.isEmpty() || dto.samples.isEmpty()) return@mapNotNull null

                val inferredHands = dto.handCount ?: when (dto.samples.first().size) {
                    SignFeatureExtractor.TWO_HAND_LENGTH -> 2
                    else -> 1
                }
                val expectedLen = expectedVectorLength(inferredHands)
                val validSamples = dto.samples.mapNotNull { row ->
                    if (row.size == expectedLen) row.toFloatArray() else null
                }
                if (validSamples.isEmpty()) return@mapNotNull null

                CustomSignModel(
                    id = dto.id?.takeIf { it.isNotBlank() } ?: "custom_${UUID.randomUUID()}",
                    english = english,
                    amharic = dto.amharic.trim(),
                    handCount = if (inferredHands == 2) 2 else 1,
                    samples = validSamples,
                    createdAt = dto.createdAt ?: now
                )
            }
            if (validSigns.isEmpty()) {
                Result.failure(IllegalArgumentException("No valid signs found in file"))
            } else {
                Result.success(validSigns)
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Could not read sign file: ${e.message}"))
        }
    }

    private fun expectedVectorLength(handCount: Int): Int {
        return if (handCount == 2) {
            SignFeatureExtractor.TWO_HAND_LENGTH
        } else {
            SignFeatureExtractor.SINGLE_HAND_LENGTH
        }
    }
}
