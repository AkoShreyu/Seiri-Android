/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object SidecarSerializer {
    private val prettyJson = Json { prettyPrint = true }

    /**
     * Serializes [document] as pretty-printed ADR-014 `<stem>.seiri.json` with a trailing newline.
     * Returns `""` when all sections are empty so callers delete the file instead of writing `{}`.
     */
    fun serialize(document: SidecarDocument): String = serializeOrNull(document).orEmpty()

    /**
     * Serializes [document] or returns null when all sections are empty.
     * Omits `version`, empty maps, empty arrays, and null optional fields, while preserving
     * explicit `null` confidence values inside tag maps.
     */
    fun serializeOrNull(document: SidecarDocument): String? {
        if (document.isEmpty) return null
        val obj = buildJsonObject {
            putScoreMap("rating", document.rating, isRating = true)
            putScoreMap("character", document.character)
            putScoreMap("artist", document.artist)
            putScoreMap("meta", document.meta)
            putScoreMap("franchise", document.franchise)
            putScoreMap("general", document.general)
            document.lastTaggedAt?.takeIf { it.isNotBlank() }?.let { put("last_tagged_at", it) }
            val models = document.modelsUsed.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
            if (models.isNotEmpty()) {
                put("models_used", buildStringArray(models))
            }
            if (!document.manualTags.isEmpty) {
                put("manual_tags", buildManualTags(document.manualTags))
            }
            if (document.captions.isNotEmpty()) {
                put(
                    "captions",
                    buildJsonObject {
                        for ((modelId, entry) in document.captions.toSortedMap()) {
                            put(
                                modelId,
                                buildJsonObject {
                                    put("text", entry.text)
                                    put("updated_at", entry.updatedAt)
                                },
                            )
                        }
                    },
                )
            }
            if (document.transcripts.isNotEmpty()) {
                put(
                    "transcripts",
                    buildJsonObject {
                        for ((modelId, entry) in document.transcripts.toSortedMap()) {
                            put(
                                modelId,
                                buildJsonObject {
                                    put("text", entry.text)
                                    entry.lang?.takeIf { it.isNotBlank() }?.let { put("lang", it) }
                                    put("updated_at", entry.updatedAt)
                                },
                            )
                        }
                    },
                )
            }
        }
        if (obj.isEmpty()) return null
        return prettyJson.encodeToString(JsonObject.serializer(), obj) + "\n"
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putScoreMap(
        key: String,
        values: Map<String, Double?>,
        isRating: Boolean = false,
    ) {
        if (values.isEmpty()) return
        val normalized = LinkedHashMap<String, Double?>(values.size)
        for ((rawName, score) in values) {
            val name = if (isRating) TagNormalizer.canonicalRating(rawName) else TagNormalizer.normalize(rawName)
            if (name.isNullOrEmpty()) continue
            normalized[name] = score?.let(::roundConfidence)
        }
        if (normalized.isEmpty()) return
        put(
            key,
            buildJsonObject {
                for ((name, score) in normalized.toSortedMap()) {
                    put(name, if (score == null) JsonNull else JsonPrimitive(score))
                }
            },
        )
    }

    private fun buildManualTags(manual: SeiriManualTags): JsonObject = buildJsonObject {
        manual.rating?.let(TagNormalizer::canonicalRating)?.let { put("rating", it) }
        val seen = HashSet<String>()
        for (category in TagCategory.TAG_CATEGORIES) {
            val clean = manual.listFor(category)
                .map(TagNormalizer::normalize)
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()
                .filter { seen.add(it) }
            if (clean.isNotEmpty()) {
                put(category, buildStringArray(clean))
            }
        }
    }

    private fun buildStringArray(values: List<String>): JsonArray = buildJsonArray {
        for (value in values) add(JsonPrimitive(value))
    }
}
