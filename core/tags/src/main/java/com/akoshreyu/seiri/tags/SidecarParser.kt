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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.round

data class TagLabel(
    val name: String,
    val label: String,
    val confidence: Double? = null,
    val isManual: Boolean = false,
)

data class SeiriCaptionEntry(
    val text: String,
    val updatedAt: String,
)

data class SeiriTranscriptEntry(
    val text: String,
    val lang: String? = null,
    val updatedAt: String,
)

data class SeiriManualTags(
    val rating: String? = null,
    val character: List<String> = emptyList(),
    val artist: List<String> = emptyList(),
    val meta: List<String> = emptyList(),
    val franchise: List<String> = emptyList(),
    val general: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = rating.isNullOrBlank() &&
            character.isEmpty() &&
            artist.isEmpty() &&
            meta.isEmpty() &&
            franchise.isEmpty() &&
            general.isEmpty()

    fun listFor(category: String): List<String> = when (category) {
        TagCategory.CHARACTER -> character
        TagCategory.ARTIST -> artist
        TagCategory.META -> meta
        TagCategory.FRANCHISE -> franchise
        TagCategory.GENERAL -> general
        else -> emptyList()
    }

    fun withCategory(category: String, values: List<String>): SeiriManualTags = when (category) {
        TagCategory.CHARACTER -> copy(character = values)
        TagCategory.ARTIST -> copy(artist = values)
        TagCategory.META -> copy(meta = values)
        TagCategory.FRANCHISE -> copy(franchise = values)
        TagCategory.GENERAL -> copy(general = values)
        else -> this
    }
}

/**
 * Unified `<stem>.seiri.json` sidecar (ADR-014).
 *
 * All tag names are canonical: lowercase, space-separated. Confidence scores are rounded to 4
 * decimal places or null when confidence saving is disabled. No `version` field is written.
 */
data class SidecarDocument(
    val rating: Map<String, Double?> = emptyMap(),
    val character: Map<String, Double?> = emptyMap(),
    val artist: Map<String, Double?> = emptyMap(),
    val meta: Map<String, Double?> = emptyMap(),
    val franchise: Map<String, Double?> = emptyMap(),
    val general: Map<String, Double?> = emptyMap(),
    val lastTaggedAt: String? = null,
    val modelsUsed: List<String> = emptyList(),
    val manualTags: SeiriManualTags = SeiriManualTags(),
    val captions: Map<String, SeiriCaptionEntry> = emptyMap(),
    val transcripts: Map<String, SeiriTranscriptEntry> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = rating.isEmpty() &&
            character.isEmpty() &&
            artist.isEmpty() &&
            meta.isEmpty() &&
            franchise.isEmpty() &&
            general.isEmpty() &&
            lastTaggedAt.isNullOrBlank() &&
            modelsUsed.isEmpty() &&
            manualTags.isEmpty &&
            captions.isEmpty() &&
            transcripts.isEmpty()

    val hasAnyTags: Boolean
        get() = rating.isNotEmpty() ||
            character.isNotEmpty() ||
            artist.isNotEmpty() ||
            meta.isNotEmpty() ||
            franchise.isNotEmpty() ||
            general.isNotEmpty() ||
            !manualTags.isEmpty

    val hasDetails: Boolean
        get() = captions.isNotEmpty() ||
            transcripts.isNotEmpty() ||
            modelsUsed.isNotEmpty() ||
            !lastTaggedAt.isNullOrBlank()

    /** Effective rating: manual override wins over top-level model rating. */
    val effectiveRating: String?
        get() = manualTags.rating?.let(TagNormalizer::canonicalRating)
            ?: rating.keys.firstNotNullOfOrNull(TagNormalizer::canonicalRating)

    val effectiveRatingConfidence: Double?
        get() = if (manualTags.rating != null) {
            null
        } else {
            val key = rating.keys.firstOrNull { TagNormalizer.canonicalRating(it) != null }
            key?.let { rating[it] }
        }

    val ratingIsManual: Boolean
        get() = manualTags.rating != null

    fun modelMapFor(category: String): Map<String, Double?> = when (category) {
        TagCategory.RATING -> rating
        TagCategory.CHARACTER -> character
        TagCategory.ARTIST -> artist
        TagCategory.META -> meta
        TagCategory.FRANCHISE -> franchise
        TagCategory.GENERAL -> general
        else -> emptyMap()
    }

    /** Effective deduplicated tags for [category], with `Manual > Model` precedence. */
    fun effectiveTags(category: String): List<TagLabel> {
        if (category == TagCategory.RATING) {
            val value = effectiveRating ?: return emptyList()
            return listOf(TagLabel(value, value, effectiveRatingConfidence, ratingIsManual))
        }
        val model = modelMapFor(category)
        val manual = manualTags.listFor(category)
        val manualSet = manual.toSet()
        val result = LinkedHashMap<String, TagLabel>(model.size + manual.size)
        for (name in manual) {
            val norm = TagNormalizer.normalize(name)
            if (norm.isEmpty()) continue
            result[norm] = TagLabel(
                name = norm,
                label = norm,
                confidence = model[norm],
                isManual = true,
            )
        }
        for ((rawName, score) in model) {
            val norm = TagNormalizer.normalize(rawName)
            if (norm.isEmpty() || norm in manualSet) continue
            result.putIfAbsent(
                norm,
                TagLabel(
                    name = norm,
                    label = norm,
                    confidence = score?.let(::roundConfidence),
                    isManual = false,
                ),
            )
        }
        return result.values.toList()
    }

    /** Count of deduplicated non-rating tags across character, franchise, artist, meta, general. */
    val effectiveTagCount: Int
        get() = TagCategory.TAG_CATEGORIES.sumOf { effectiveTags(it).size }

    /** Adds manual tags. For `rating`, clears top-level model rating and sets `manual_tags.rating`. */
    fun add(category: String, names: List<String>): SidecarDocument {
        if (names.isEmpty()) return this
        if (category == TagCategory.RATING) {
            val canonical = names.asReversed().firstNotNullOfOrNull(TagNormalizer::canonicalRating) ?: return this
            return setRating(canonical)
        }
        if (!TagCategory.isTagCategory(category)) return this
        val normalized = names.map(TagNormalizer::normalize).filter { it.isNotEmpty() }.distinct()
        if (normalized.isEmpty()) return this
        val normalizedSet = normalized.toSet()
        var nextManual = manualTags
        // A tag lives in at most one manual category.
        for (other in TagCategory.TAG_CATEGORIES) {
            if (other == category) continue
            val current = nextManual.listFor(other)
            if (current.any { it in normalizedSet }) {
                nextManual = nextManual.withCategory(other, current.filterNot { it in normalizedSet })
            }
        }
        val merged = (nextManual.listFor(category) + normalized).distinct().sorted()
        nextManual = nextManual.withCategory(category, merged)
        return copy(manualTags = nextManual)
    }

    /** Sets or clears manual rating override, always removing top-level model `rating`. */
    fun setRating(newRating: String?): SidecarDocument {
        val canonical = newRating?.let(TagNormalizer::canonicalRating)
        return copy(
            rating = emptyMap(),
            manualTags = manualTags.copy(rating = canonical),
        )
    }

    /** Removes a tag from both top-level model maps and `manual_tags`. */
    fun remove(category: String, name: String): SidecarDocument {
        if (category == TagCategory.RATING) {
            return setRating(null)
        }
        if (!TagCategory.isTagCategory(category)) return this
        val normalized = TagNormalizer.normalize(name)
        if (normalized.isEmpty()) return this
        val nextManual = manualTags.withCategory(
            category,
            manualTags.listFor(category).filterNot { it == normalized },
        )
        return when (category) {
            TagCategory.CHARACTER -> copy(character = character.filterKeys { it != normalized }, manualTags = nextManual)
            TagCategory.ARTIST -> copy(artist = artist.filterKeys { it != normalized }, manualTags = nextManual)
            TagCategory.META -> copy(meta = meta.filterKeys { it != normalized }, manualTags = nextManual)
            TagCategory.FRANCHISE -> copy(franchise = franchise.filterKeys { it != normalized }, manualTags = nextManual)
            TagCategory.GENERAL -> copy(general = general.filterKeys { it != normalized }, manualTags = nextManual)
            else -> this
        }
    }

    /** Adds or updates a caption under [modelId]. Removes it if [text] is blank. */
    fun upsertCaption(modelId: String, text: String, updatedAt: String): SidecarDocument {
        val key = modelId.trim()
        if (key.isEmpty()) return this
        val body = text.trim()
        if (body.isEmpty()) return removeCaption(key)
        val next = captions.toMutableMap()
        next[key] = SeiriCaptionEntry(text = body, updatedAt = updatedAt)
        return copy(captions = next)
    }

    /** Removes only the caption entry for [modelId]; other sections remain untouched. */
    fun removeCaption(modelId: String): SidecarDocument {
        if (modelId !in captions) return this
        return copy(captions = captions.filterKeys { it != modelId })
    }

    /** Clears all model tags, `last_tagged_at`, `models_used`, and `manual_tags`. Preserves captions & transcripts. */
    fun clearTags(): SidecarDocument = copy(
        rating = emptyMap(),
        character = emptyMap(),
        artist = emptyMap(),
        meta = emptyMap(),
        franchise = emptyMap(),
        general = emptyMap(),
        lastTaggedAt = null,
        modelsUsed = emptyList(),
        manualTags = SeiriManualTags(),
    )

    /**
     * Applies AI/model tags from [incoming] following ADR-014 retag rules:
     * clears all 6 top-level model maps, preserves `manual_tags` (including `manual_tags.rating`),
     * `captions`, and `transcripts`, and only writes top-level `rating` when `manual_tags.rating`
     * is absent.
     */
    fun applyModelTags(
        incoming: SidecarDocument,
        fallbackModelId: String? = null,
        fallbackTimestamp: String? = null,
    ): SidecarDocument {
        val nextManual = manualTags
        val nextRating = if (nextManual.rating != null) {
            emptyMap()
        } else {
            normalizeScoreMap(incoming.rating, isRating = true)
        }
        val nextCaptions = if (incoming.captions.isEmpty()) captions else incoming.captions + captions
        val nextTranscripts = if (incoming.transcripts.isEmpty()) transcripts else incoming.transcripts + transcripts
        val hasAnyModelTags = nextRating.isNotEmpty() ||
            incoming.character.isNotEmpty() ||
            incoming.artist.isNotEmpty() ||
            incoming.meta.isNotEmpty() ||
            incoming.franchise.isNotEmpty() ||
            incoming.general.isNotEmpty()
        val nextModels = when {
            !hasAnyModelTags -> emptyList()
            incoming.modelsUsed.isNotEmpty() -> incoming.modelsUsed
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()
            !fallbackModelId.isNullOrBlank() -> listOf(fallbackModelId.trim())
            else -> emptyList()
        }
        val nextTaggedAt = if (!hasAnyModelTags) {
            null
        } else {
            incoming.lastTaggedAt?.takeIf { it.isNotBlank() }
                ?: fallbackTimestamp?.takeIf { it.isNotBlank() }
        }
        return SidecarDocument(
            rating = nextRating,
            character = normalizeScoreMap(incoming.character),
            artist = normalizeScoreMap(incoming.artist),
            meta = normalizeScoreMap(incoming.meta),
            franchise = normalizeScoreMap(incoming.franchise),
            general = normalizeScoreMap(incoming.general),
            lastTaggedAt = nextTaggedAt,
            modelsUsed = nextModels,
            manualTags = nextManual,
            captions = nextCaptions,
            transcripts = nextTranscripts,
        )
    }

    companion object {
        const val MANUAL_CAPTION_KEY = "manual"
        val EMPTY = SidecarDocument()

        fun create(rating: String): SidecarDocument? {
            val canonical = TagNormalizer.canonicalRating(rating) ?: return null
            return SidecarDocument(manualTags = SeiriManualTags(rating = canonical))
        }

        fun fromParsed(parsed: ParsedSidecar): SidecarDocument = parsed.document
    }
}

data class ParsedSidecar(
    val document: SidecarDocument = SidecarDocument.EMPTY,
    val valid: Boolean = true,
) {
    val rating: String? get() = document.effectiveRating
    val ratingConfidence: Double? get() = document.effectiveRatingConfidence
    val ratingIsManual: Boolean get() = document.ratingIsManual
    val characters: List<TagLabel> get() = document.effectiveTags(TagCategory.CHARACTER)
    val artists: List<TagLabel> get() = document.effectiveTags(TagCategory.ARTIST)
    val franchises: List<TagLabel> get() = document.effectiveTags(TagCategory.FRANCHISE)
    val meta: List<TagLabel> get() = document.effectiveTags(TagCategory.META)
    val general: List<TagLabel> get() = document.effectiveTags(TagCategory.GENERAL)
    val isEmpty: Boolean get() = document.isEmpty

    /** Unique tag count across character, franchise, artist, meta, general (excludes rating, captions, transcripts). */
    val tagCount: Int get() = document.effectiveTagCount

    fun tagsFor(category: String): List<TagLabel> = document.effectiveTags(category)

    companion object {
        val EMPTY = ParsedSidecar(SidecarDocument.EMPTY, valid = true)
    }
}

fun roundConfidence(score: Double): Double = round(score * 10_000.0) / 10_000.0

private fun normalizeScoreMap(
    raw: Map<String, Double?>,
    isRating: Boolean = false,
): Map<String, Double?> {
    if (raw.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, Double?>(raw.size)
    for ((k, v) in raw) {
        val key = if (isRating) TagNormalizer.canonicalRating(k) else TagNormalizer.normalize(k)
        if (key.isNullOrEmpty()) continue
        out[key] = v?.let(::roundConfidence)
    }
    return out
}

object SidecarParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): ParsedSidecar = parseOrNull(text) ?: ParsedSidecar(SidecarDocument.EMPTY, valid = false)

    fun parseOrNull(text: String): ParsedSidecar? {
        val trimmed = text.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return ParsedSidecar.EMPTY
        if (!trimmed.startsWith('{')) return null
        val root = try {
            json.parseToJsonElement(trimmed) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return null
        val document = SidecarDocument(
            rating = readScoreMap(root["rating"], isRating = true),
            character = readScoreMap(root["character"]),
            artist = readScoreMap(root["artist"]),
            meta = readScoreMap(root["meta"]),
            franchise = readScoreMap(root["franchise"]),
            general = readScoreMap(root["general"]),
            lastTaggedAt = (root["last_tagged_at"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() },
            modelsUsed = readStringList(root["models_used"], normalizeTags = false),
            manualTags = readManualTags(root["manual_tags"]),
            captions = readCaptions(root["captions"]),
            transcripts = readTranscripts(root["transcripts"]),
        )
        return ParsedSidecar(document = document, valid = true)
    }

    private fun readScoreMap(element: JsonElement?, isRating: Boolean = false): Map<String, Double?> {
        val obj = element as? JsonObject ?: return emptyMap()
        val out = LinkedHashMap<String, Double?>(obj.size)
        for ((rawKey, value) in obj) {
            val key = if (isRating) TagNormalizer.canonicalRating(rawKey) else TagNormalizer.normalize(rawKey)
            if (key.isNullOrEmpty()) continue
            val score = when (value) {
                is JsonNull -> null
                is JsonPrimitive -> value.doubleOrNull?.let(::roundConfidence)
                else -> null
            }
            out[key] = score
        }
        return out
    }

    private fun readStringList(element: JsonElement?, normalizeTags: Boolean): List<String> {
        val array = element as? JsonArray ?: return emptyList()
        val out = ArrayList<String>(array.size)
        for (item in array) {
            val raw = (item as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: continue
            val value = if (normalizeTags) TagNormalizer.normalize(raw) else raw.trim()
            if (value.isNotEmpty()) out += value
        }
        return out.distinct().sorted()
    }

    private fun readManualTags(element: JsonElement?): SeiriManualTags {
        val obj = element as? JsonObject ?: return SeiriManualTags()
        val ratingRaw = (obj["rating"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        val seen = HashSet<String>()
        fun uniqueList(key: String): List<String> {
            val list = readStringList(obj[key], normalizeTags = true)
            val kept = list.filter { seen.add(it) }
            return kept
        }
        return SeiriManualTags(
            rating = ratingRaw?.let(TagNormalizer::canonicalRating),
            character = uniqueList(TagCategory.CHARACTER),
            artist = uniqueList(TagCategory.ARTIST),
            meta = uniqueList(TagCategory.META),
            franchise = uniqueList(TagCategory.FRANCHISE),
            general = uniqueList(TagCategory.GENERAL),
        )
    }

    private fun readCaptions(element: JsonElement?): Map<String, SeiriCaptionEntry> {
        val obj = element as? JsonObject ?: return emptyMap()
        val out = LinkedHashMap<String, SeiriCaptionEntry>(obj.size)
        for ((modelId, value) in obj) {
            val entry = value as? JsonObject ?: continue
            val text = (entry["text"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: continue
            val updatedAt = (entry["updated_at"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull.orEmpty()
            out[modelId] = SeiriCaptionEntry(text = text, updatedAt = updatedAt)
        }
        return out
    }

    private fun readTranscripts(element: JsonElement?): Map<String, SeiriTranscriptEntry> {
        val obj = element as? JsonObject ?: return emptyMap()
        val out = LinkedHashMap<String, SeiriTranscriptEntry>(obj.size)
        for ((modelId, value) in obj) {
            val entry = value as? JsonObject ?: continue
            val text = (entry["text"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: continue
            val lang = (entry["lang"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
            val updatedAt = (entry["updated_at"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull.orEmpty()
            out[modelId] = SeiriTranscriptEntry(text = text, lang = lang, updatedAt = updatedAt)
        }
        return out
    }
}
