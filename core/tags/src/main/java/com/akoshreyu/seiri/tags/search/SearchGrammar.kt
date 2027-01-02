/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags.search

import com.akoshreyu.seiri.tags.TagCategory
import com.akoshreyu.seiri.tags.TagNormalizer
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Chip grammar for search. Parsing and validation are pure. [ZoneId] is used only to turn
 * ISO dates into epoch millis.
 */
object SearchGrammar {
    private val tagPrefixes = setOf(
        TagCategory.CHARACTER,
        TagCategory.FRANCHISE,
        TagCategory.ARTIST,
        TagCategory.META,
        TagCategory.GENERAL,
        TagCategory.RATING,
    )
    private val tagPrefixAliases = mapOf("series" to TagCategory.FRANCHISE)
    private val metaPrefixes = setOf(
        "file", "type", "format", "size", "modified", "taken", "folder", "tag_status", "tag_count", "tagcount", "is",
    )
    private val knownPrefixes = tagPrefixes + tagPrefixAliases.keys + metaPrefixes
    private val comparatorPrefixes = setOf("size", "modified", "taken", "tag_count", "tagcount")
    private val plainName = Regex("[a-z0-9 ]+")
    private val sizeExact = Regex("""^(\d+)(b|kb|mb|gb)$""", RegexOption.IGNORE_CASE)
    private val sizeCompare = Regex("""^(>=|<=|>|<|=)(\d+)(b|kb|mb|gb)$""", RegexOption.IGNORE_CASE)
    private val sizeRange = Regex("""^(\d+)(b|kb|mb|gb)\.\.(\d+)(b|kb|mb|gb)$""", RegexOption.IGNORE_CASE)
    private val countExact = Regex("""^(\d+)$""")
    private val countCompare = Regex("""^(>=|<=|>|<|=)(\d+)$""")
    private val countPlus = Regex("""^(\d+)\+$""")
    private val countRange = Regex("""^(\d+)\.\.(\d+)$""")
    private val dateToken = Regex("""\d{4}-\d{2}-\d{2}""")
    private val dateExact = Regex("""^(\d{4}-\d{2}-\d{2})$""")
    private val dateCompare = Regex("""^(>=|<=|>|<|=)(\d{4}-\d{2}-\d{2})$""")
    private val dateRange = Regex("""^(\d{4}-\d{2}-\d{2})\.\.(\d{4}-\d{2}-\d{2})$""")

    data class Parsed(val chips: List<SearchChip>, val draft: String = "")

    sealed interface SpaceResult {
        data class Commit(val chip: SearchChip) : SpaceResult
        data object Keep : SpaceResult
    }

    /** Enter, or a paste that should not leave a tail. Unknown leftovers become invalid chips. */
    fun parse(raw: String, lexicon: SearchLexicon, zone: ZoneId): List<SearchChip> =
        parseFlexible(raw, lexicon, zone, leaveIncompleteTail = false).chips

    /** Restored query text, folded through [add] so duplicate tags merge the same way as typing. */
    fun chipsFrom(query: String, words: SearchLexicon, zone: ZoneId): List<SearchChip> {
        if (query.isBlank()) return emptyList()
        var chips = emptyList<SearchChip>()
        for (chip in parse(query, words, zone)) chips = add(chips, chip)
        return chips
    }

    /** Paste. A trailing proper tag prefix stays in [Parsed.draft]. Other leftovers are invalid chips. */
    fun parsePaste(raw: String, lexicon: SearchLexicon, zone: ZoneId): Parsed =
        parseFlexible(raw, lexicon, zone, leaveIncompleteTail = true)

    fun onSpace(draft: String, lexicon: SearchLexicon, zone: ZoneId): SpaceResult {
        if (draft.isBlank()) return SpaceResult.Keep
        val (polarity, body) = splitPolarity(draft.trim())
        if (body.isEmpty()) return SpaceResult.Keep
        val tag = tagDraft(body)
        if (tag != null) {
            if (containsWildcard(tag.name) || containsWildcard(body)) {
                return SpaceResult.Commit(invalid(display(polarity, body), SearchReasons.WILDCARDS))
            }
            if (tag.name.isEmpty()) return SpaceResult.Keep
            if (lexicon.hasExact(tag.name, tag.category) && !lexicon.hasLongerNamePrefix(tag.name, tag.category)) {
                return SpaceResult.Commit(SearchChip.Tag(tag.name, tag.category, polarity))
            }
            return SpaceResult.Keep
        }
        return when (val parsed = parseMeta(polarity, body, lexicon, zone, original = display(polarity, body))) {
            is Meta.Done -> SpaceResult.Commit(parsed.chip)
            is Meta.Invalid -> SpaceResult.Commit(parsed.chip)
            Meta.Incomplete -> SpaceResult.Keep
        }
    }

    /** Null when the draft should not query tag suggestions. */
    fun suggestion(draft: String): DraftSuggestion? {
        if (draft.isBlank()) return null
        val (polarity, body) = splitPolarity(draft.trim())
        if (body.isEmpty()) return null
        val prefixed = splitPrefix(body)
        if (prefixed != null) {
            val canonicalTag = canonicalTagPrefix(prefixed.prefix) ?: return null
            return DraftSuggestion(polarity, canonicalTag, TagNormalizer.normalize(prefixed.value))
        }
        if (body.contains(':')) return null
        return DraftSuggestion(polarity, null, TagNormalizer.normalize(body))
    }

    fun add(chips: List<SearchChip>, chip: SearchChip): List<SearchChip> {
        val match = chips.indexOfFirst { sameValue(it, chip) }
        if (match < 0) return chips + chip
        val existing = chips[match]
        if (existing is SearchChip.Tag && chip is SearchChip.Tag) {
            val soft = setOf(ChipPolarity.Include, ChipPolarity.AnyOf)
            if (existing.polarity in soft && chip.polarity in soft) {
                if (existing.polarity == chip.polarity) return chips
                return chips.toMutableList().also { it[match] = chip }
            }
            if (existing.polarity == chip.polarity) return chips
            return chips + chip
        }
        if (existing.polarity == chip.polarity) return chips
        return chips + chip
    }

    fun contradictions(chips: List<SearchChip>, lexicon: SearchLexicon): List<String> {
        val messages = LinkedHashSet<String>()
        val tags = chips.filterIsInstance<SearchChip.Tag>()
        val includes = tags.filter { it.polarity == ChipPolarity.Include }
        val anyOf = tags.filter { it.polarity == ChipPolarity.AnyOf }
        val excludes = tags.filter { it.polarity == ChipPolarity.Exclude }
        if (includes.any { blocked(it, excludes, lexicon) }) messages += SearchReasons.TAG_BOTH
        if (anyOf.isNotEmpty() && anyOf.all { blocked(it, excludes, lexicon) }) messages += SearchReasons.TAG_BOTH
        if (opposite(chips.filterIsInstance<SearchChip.Rating>()) { it.rating }) messages += SearchReasons.FILTER_BOTH
        if (opposite(chips.filterIsInstance<SearchChip.Type>()) { it.type }) messages += SearchReasons.FILTER_BOTH
        if (opposite(chips.filterIsInstance<SearchChip.Format>()) { it.extension }) messages += SearchReasons.FILTER_BOTH
        if (opposite(chips.filterIsInstance<SearchChip.Folder>()) { it.name.lowercase() }) messages += SearchReasons.FILTER_BOTH
        if (opposite(chips.filterIsInstance<SearchChip.FileName>()) { it.text.lowercase() }) messages += SearchReasons.FILTER_BOTH
        val statuses = chips.filterIsInstance<SearchChip.TagStatus>().map { it.effectiveTagged() }.toSet()
        if (statuses.size > 1) messages += SearchReasons.STATUS_BOTH
        val favorites = chips.filterIsInstance<SearchChip.Favorite>().map { it.effectiveFavorite() }.toSet()
        if (favorites.size > 1) messages += SearchReasons.FAVORITE_BOTH
        val excludedTypes = chips.filterIsInstance<SearchChip.Type>()
            .filter { it.polarity == ChipPolarity.Exclude }
            .map { it.type }
            .toSet()
        val includedTypes = chips.filterIsInstance<SearchChip.Type>()
            .filter { it.polarity == ChipPolarity.Include }
            .map { it.type }
            .toSet()
        if (includedTypes.isEmpty() && excludedTypes.containsAll(setOf("image", "video"))) {
            messages += SearchReasons.EXPECTED_TYPE
        }
        overlap(chips.filterIsInstance<SearchChip.Size>().map { it.bounds }, SearchReasons.SIZE_OVERLAP)?.let { messages += it }
        overlap(chips.filterIsInstance<SearchChip.Modified>().map { it.bounds }, SearchReasons.MODIFIED_OVERLAP)?.let { messages += it }
        overlap(chips.filterIsInstance<SearchChip.Taken>().map { it.bounds }, SearchReasons.TAKEN_OVERLAP)?.let { messages += it }
        val counts = chips.filterIsInstance<SearchChip.TagCount>().map { it.bounds }
        overlap(counts, SearchReasons.COUNT_OVERLAP)?.let { messages += it }
        if (false in statuses && counts.isNotEmpty()) {
            val folded = counts.fold<ValueBounds, ValueBounds?>(ValueBounds()) { acc, bounds ->
                if (acc == null) null else intersect(acc, bounds)
            }
            if (folded != null && !folded.contains(0L)) messages += SearchReasons.UNTAGGED_COUNT
        }
        return messages.toList()
    }

    fun reconcile(chips: List<SearchChip>, lexicon: SearchLexicon): List<SearchChip> = chips.map { chip ->
        when (chip) {
            is SearchChip.Tag ->
                if (lexicon.hasExact(chip.name, chip.category)) chip
                else SearchChip.Invalid(chip.name, if (chip.category == TagCategory.CHARACTER) SearchReasons.UNKNOWN_CHARACTER else SearchReasons.UNKNOWN_TAG)
            is SearchChip.Folder ->
                if (lexicon.folderExists(chip.name)) chip
                else SearchChip.Invalid(chip.name, SearchReasons.noFolder(chip.name))
            else -> chip
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun canRun(chips: List<SearchChip>, contradictions: List<String>, scope: SearchScope): Boolean {
        if (chips.any { it is SearchChip.Invalid }) return false
        if (contradictions.isNotEmpty()) return false
        // An empty query matches nothing in every scope. Filter chips alone are still a query.
        if (chips.isEmpty()) return false
        return true
    }

    fun canonical(chips: List<SearchChip>, zone: ZoneId): String =
        chips.joinToString(" ") { token(it, zone) }

    /** One chip for a viewer tag. Category `rating` uses the rating prefix; general stays bare. */
    fun tagToken(category: String, name: String): String {
        val normalized = TagNormalizer.normalize(name)
        val body = encodeTag(normalized)
        return when (category) {
            TagCategory.CHARACTER -> "character:$body"
            TagCategory.FRANCHISE -> "franchise:$body"
            TagCategory.ARTIST -> "artist:$body"
            TagCategory.META -> "meta:$body"
            TagCategory.RATING -> "rating:${ratingLetter(TagNormalizer.canonicalRating(normalized) ?: normalized)}"
            else -> body
        }
    }

    /**
     * Chip text. Tags use the display name (spaces, not underscores). A category prefix is
     * shown only when that name exists in more than one category.
     */
    fun label(chip: SearchChip, lexicon: SearchLexicon, zone: ZoneId = ZoneId.systemDefault()): String = when (chip) {
        is SearchChip.Invalid -> chip.text
        is SearchChip.Tag -> tagLabel(chip, lexicon)
        is SearchChip.Folder -> folderLabel(chip, lexicon, zone)
        else -> token(chip, zone).removePrefix("-").removePrefix("~")
    }

    private fun folderLabel(chip: SearchChip.Folder, lexicon: SearchLexicon, zone: ZoneId): String {
        val shown = lexicon.folderLabel(chip.name)
        if (shown.equals(chip.name, ignoreCase = true)) {
            return token(chip, zone).removePrefix("-").removePrefix("~")
        }
        return shown
    }

    private fun tagLabel(chip: SearchChip.Tag, lexicon: SearchLexicon): String {
        val display = TagNormalizer.normalize(chip.name)
        val category = chip.category
        val ambiguous = category != null && lexicon.categoriesOf(display).size > 1
        return if (ambiguous) "$category:$display" else display
    }

    private fun parseFlexible(
        raw: String,
        lexicon: SearchLexicon,
        zone: ZoneId,
        leaveIncompleteTail: Boolean,
    ): Parsed {
        val atoms = atoms(raw)
        val chips = ArrayList<SearchChip>()
        var index = 0
        while (index < atoms.size) {
            val polarityStart = polarityAt(atoms, index) ?: break
            index = polarityStart.next
            if (index >= atoms.size) {
                chips += invalid(polarityMark(polarityStart.polarity), SearchReasons.UNKNOWN_TAG)
                break
            }
            val atom = atoms[index]
            if (atom is Atom.Quoted) {
                val name = TagNormalizer.normalize(atom.text)
                chips += tagChip(name, category = null, polarityStart.polarity, lexicon, shown = quoted(atom.text))
                index += 1
                continue
            }
            val word = (atom as Atom.Word).text
            val prefixed = splitPrefix(stripPolarityMark(word, polarityStart.consumedMark))
            if (prefixed != null && prefixed.prefix !in knownPrefixes) {
                chips += invalid(shownTerm(polarityStart.polarity, word), SearchReasons.UNKNOWN_FILTER)
                index += 1
                continue
            }
            val canonicalTag = prefixed?.let { canonicalTagPrefix(it.prefix) }
            if (prefixed != null && canonicalTag != null && canonicalTag != TagCategory.RATING) {
                val taken = takeTagPrefix(prefixed.copy(prefix = canonicalTag), atoms, index, polarityStart, lexicon)
                chips += taken.chip
                index = taken.next
                continue
            }
            if (prefixed != null) {
                val taken = takeMeta(prefixed, atoms, index, polarityStart, lexicon, zone)
                chips += taken.chip
                index = taken.next
                continue
            }
            val bare = takeBare(atoms, index, polarityStart, lexicon, leaveIncompleteTail)
            if (bare.draft != null) return Parsed(chips, bare.draft)
            chips += bare.chip
            index = bare.next
        }
        return Parsed(chips)
    }

    private data class Taken(val chip: SearchChip, val next: Int, val draft: String? = null)

    private fun takeBare(
        atoms: List<Atom>,
        index: Int,
        polarity: PolarityStart,
        lexicon: SearchLexicon,
        allowTail: Boolean,
    ): Taken {
        val word = (atoms[index] as Atom.Word).text
        val text = stripPolarityMark(word, polarity.consumedMark)
        if (containsWildcard(text)) {
            return Taken(invalid(shownTerm(polarity.polarity, text), SearchReasons.WILDCARDS), index + 1)
        }
        if (text.contains('_') || text.contains(':')) {
            val name = TagNormalizer.normalize(text)
            return Taken(tagChip(name, null, polarity.polarity, lexicon, shownTerm(polarity.polarity, text)), index + 1)
        }
        val words = ArrayList<String>()
        words += TagNormalizer.normalize(text)
        var end = index + 1
        while (end < atoms.size && continuable(atoms[end])) {
            words += TagNormalizer.normalize((atoms[end] as Atom.Word).text)
            end += 1
        }
        val matched = lexicon.longestWordCount(words, category = null)
        if (matched > 0) {
            val name = words.take(matched).joinToString(" ")
            return Taken(SearchChip.Tag(name, null, polarity.polarity), index + matched)
        }
        if (allowTail && end == atoms.size && lexicon.isProperPrefix(words, category = null)) {
            return Taken(invalid("", ""), index, draft = words.joinToString(" "))
        }
        return Taken(invalid(shownTerm(polarity.polarity, text), SearchReasons.UNKNOWN_TAG), index + 1)
    }

    private fun takeTagPrefix(
        prefixed: Prefixed,
        atoms: List<Atom>,
        index: Int,
        polarity: PolarityStart,
        lexicon: SearchLexicon,
    ): Taken {
        val category = prefixed.prefix
        val reason = if (category == TagCategory.CHARACTER) SearchReasons.UNKNOWN_CHARACTER else SearchReasons.UNKNOWN_TAG
        if (prefixed.value.isEmpty() && index + 1 < atoms.size && atoms[index + 1] is Atom.Quoted) {
            val quoted = (atoms[index + 1] as Atom.Quoted).text
            val name = TagNormalizer.normalize(quoted)
            return Taken(
                tagChip(name, category, polarity.polarity, lexicon, shownTerm(polarity.polarity, "$category:$quoted")),
                index + 2,
            )
        }
        val value = prefixed.value
        if (containsWildcard(value)) {
            return Taken(invalid(shownTerm(polarity.polarity, atoms[index].raw()), reason.let { SearchReasons.WILDCARDS }), index + 1)
        }
        if (value.contains('_') || value.contains('"')) {
            val name = TagNormalizer.normalize(value)
            return Taken(tagChip(name, category, polarity.polarity, lexicon, shownTerm(polarity.polarity, "$category:$value")), index + 1)
        }
        val words = ArrayList<String>()
        if (value.isNotEmpty()) words += TagNormalizer.normalize(value).split(' ').filter { it.isNotEmpty() }
        var end = index + 1
        if (value.isEmpty() || !value.contains(' ')) {
            while (end < atoms.size && continuable(atoms[end])) {
                words += TagNormalizer.normalize((atoms[end] as Atom.Word).text)
                end += 1
            }
        }
        if (words.isEmpty()) {
            return Taken(invalid(shownTerm(polarity.polarity, "$category:"), reason), index + 1)
        }
        val matched = lexicon.longestWordCount(words, category)
        if (matched == 0) {
            val shown = if (value.isEmpty()) words.first() else value
            return Taken(invalid(shownTerm(polarity.polarity, "$category:$shown"), reason), index + 1)
        }
        val name = words.take(matched).joinToString(" ")
        val wordsInValue = if (value.isEmpty()) 0 else valueWordCount(value)
        val following = (matched - wordsInValue).coerceAtLeast(0)
        return Taken(SearchChip.Tag(name, category, polarity.polarity), index + 1 + following)
    }

    private fun valueWordCount(value: String): Int =
        TagNormalizer.normalize(value).split(' ').count { it.isNotEmpty() }

    private fun takeMeta(
        prefixed: Prefixed,
        atoms: List<Atom>,
        index: Int,
        polarity: PolarityStart,
        lexicon: SearchLexicon,
        zone: ZoneId,
    ): Taken {
        if (prefixed.value.isEmpty() && index + 1 < atoms.size && atoms[index + 1] is Atom.Quoted) {
            val quoted = (atoms[index + 1] as Atom.Quoted).text
            val body = prefixed.prefix + ":" + quoted
            val parsed = parseMeta(polarity.polarity, body, lexicon, zone, shownTerm(polarity.polarity, body))
            val chip = when (parsed) {
                is Meta.Done -> parsed.chip
                is Meta.Invalid -> parsed.chip
                Meta.Incomplete -> invalid(shownTerm(polarity.polarity, body), reasonFor(prefixed.prefix))
            }
            return Taken(chip, index + 2)
        }
        val pieces = ArrayList<String>()
        if (prefixed.value.isNotEmpty()) pieces += prefixed.value
        var end = index + 1
        var best: Meta.Done? = null
        var bestEnd = index + 1
        var invalidChip: SearchChip? = null
        val limit = minOf(atoms.size, index + 6)
        while (true) {
            val body = prefixed.prefix + ":" + pieces.joinToString("")
            when (val parsed = parseMeta(polarity.polarity, body, lexicon, zone, shownTerm(polarity.polarity, body))) {
                is Meta.Done -> {
                    best = parsed
                    bestEnd = end
                    if (end >= limit || end >= atoms.size || !continuable(atoms[end])) break
                    pieces += (atoms[end] as Atom.Word).text
                    end += 1
                }
                is Meta.Invalid -> {
                    invalidChip = parsed.chip
                    break
                }
                Meta.Incomplete -> {
                    if (end >= limit || end >= atoms.size || !continuable(atoms[end])) break
                    pieces += (atoms[end] as Atom.Word).text
                    end += 1
                }
            }
        }
        best?.let { return Taken(it.chip, bestEnd) }
        invalidChip?.let { return Taken(it, (bestEnd).coerceAtLeast(index + 1)) }
        val shown = shownTerm(polarity.polarity, prefixed.prefix + ":" + pieces.joinToString(""))
        return Taken(invalid(shown, reasonFor(prefixed.prefix)), index + 1)
    }

    private sealed interface Meta {
        data class Done(val chip: SearchChip) : Meta
        data class Invalid(val chip: SearchChip) : Meta
        data object Incomplete : Meta
    }

    private fun parseMeta(
        polarity: ChipPolarity,
        body: String,
        lexicon: SearchLexicon,
        zone: ZoneId,
        original: String,
    ): Meta {
        val prefixed = splitPrefix(body) ?: return Meta.Invalid(invalid(original, SearchReasons.UNKNOWN_FILTER))
        if (polarity == ChipPolarity.AnyOf) {
            return Meta.Invalid(invalid(original, SearchReasons.ANY_OF_TAGS_ONLY))
        }
        if (polarity == ChipPolarity.Exclude && prefixed.prefix in comparatorPrefixes) {
            return Meta.Invalid(invalid(original, SearchReasons.USE_OPPOSITE))
        }
        val value = prefixed.value.trim()
        return when (prefixed.prefix) {
            "file" -> fileMeta(polarity, value, original)
            "type" -> enumMeta(value, setOf("image", "video"), SearchReasons.EXPECTED_TYPE) { type ->
                SearchChip.Type(type, polarity)
            }
            "format" -> formatMeta(polarity, value, original)
            "size" -> boundsMeta(compact(value), sizeStatus(compact(value)), SearchReasons.BAD_SIZE, original) { bounds ->
                SearchChip.Size(bounds)
            }
            "modified" -> dateMeta(polarity, compact(value), zone, original) { bounds -> SearchChip.Modified(bounds) }
            "taken" -> dateMeta(polarity, compact(value), zone, original) { bounds -> SearchChip.Taken(bounds) }
            "folder" -> folderMeta(polarity, value, lexicon, original)
            "tag_status" -> statusMeta(polarity, value, original)
            "tag_count", "tagcount" -> boundsMeta(compact(value), countStatus(compact(value)), SearchReasons.BAD_TAG_COUNT, original) { bounds ->
                SearchChip.TagCount(bounds)
            }
            "is" -> favoriteMeta(polarity, value, original)
            TagCategory.RATING -> ratingMeta(polarity, value, original)
            else -> Meta.Invalid(invalid(original, SearchReasons.UNKNOWN_FILTER))
        }
    }

    private fun fileMeta(polarity: ChipPolarity, value: String, original: String): Meta {
        if (value.isEmpty()) return Meta.Incomplete
        return Meta.Done(SearchChip.FileName(value.lowercase(), polarity))
    }

    private fun formatMeta(polarity: ChipPolarity, value: String, original: String): Meta {
        val extension = value.trim().lowercase().removePrefix(".")
        if (extension.isEmpty()) return Meta.Incomplete
        if (!Regex("[a-z0-9]{1,8}").matches(extension)) {
            return Meta.Invalid(invalid(original, SearchReasons.BAD_FORMAT))
        }
        return Meta.Done(SearchChip.Format(extension, polarity))
    }

    private fun folderMeta(polarity: ChipPolarity, value: String, lexicon: SearchLexicon, original: String): Meta {
        val name = value.trim()
        if (name.isEmpty()) return Meta.Incomplete
        if (!lexicon.folderExists(name)) return Meta.Invalid(invalid(original, SearchReasons.noFolder(name)))
        return Meta.Done(SearchChip.Folder(name, polarity))
    }

    private fun statusMeta(polarity: ChipPolarity, value: String, original: String): Meta {
        val token = value.trim().lowercase()
        if (token.isEmpty() || "tagged".startsWith(token) || "untagged".startsWith(token)) {
            if (token != "tagged" && token != "untagged") return Meta.Incomplete
        }
        val tagged = when (token) {
            "tagged" -> true
            "untagged" -> false
            else -> return Meta.Invalid(invalid(original, SearchReasons.EXPECTED_STATUS))
        }
        return Meta.Done(SearchChip.TagStatus(tagged, polarity))
    }

    private fun favoriteMeta(polarity: ChipPolarity, value: String, original: String): Meta {
        val token = value.trim().lowercase()
        val candidates = listOf("fav", "favorite", "favourite", "unfav", "unfavorite")
        if (token.isEmpty() || (token !in candidates && candidates.any { it.startsWith(token) })) {
            return Meta.Incomplete
        }
        val fav = when (token) {
            "fav", "favorite", "favourite" -> true
            "unfav", "unfavorite" -> false
            else -> return Meta.Invalid(invalid(original, SearchReasons.EXPECTED_FAVORITE))
        }
        return Meta.Done(SearchChip.Favorite(fav, polarity))
    }

    private fun ratingMeta(polarity: ChipPolarity, value: String, original: String): Meta {
        val token = value.trim()
        if (token.isEmpty()) return Meta.Incomplete
        val canonical = TagNormalizer.canonicalRating(token)
        if (canonical != null) return Meta.Done(SearchChip.Rating(canonical, polarity))
        val folded = TagNormalizer.normalize(token)
        val names = listOf("general", "sensitive", "questionable", "explicit")
        if (names.any { it.startsWith(folded) }) return Meta.Incomplete
        return Meta.Invalid(invalid(original, SearchReasons.UNKNOWN_RATING))
    }

    private fun <T : SearchChip> enumMeta(
        value: String,
        allowed: Set<String>,
        reason: String,
        build: (String) -> T,
    ): Meta {
        val token = value.trim().lowercase()
        if (token.isEmpty() || allowed.any { it.startsWith(token) && it != token }) {
            if (token !in allowed) return Meta.Incomplete
        }
        if (token !in allowed) return Meta.Invalid(invalid(token.ifEmpty { value }, reason))
        return Meta.Done(build(token))
    }

    private fun boundsMeta(
        compact: String,
        status: BoundStatus,
        reason: String,
        original: String,
        build: (ValueBounds) -> SearchChip,
    ): Meta = when (status) {
        is BoundStatus.Ready -> Meta.Done(build(status.bounds))
        BoundStatus.Incomplete -> Meta.Incomplete
        BoundStatus.Invalid -> Meta.Invalid(invalid(original, reason))
    }

    private fun dateMeta(
        polarity: ChipPolarity,
        compact: String,
        zone: ZoneId,
        original: String,
        build: (ValueBounds) -> SearchChip,
    ): Meta {
        if (polarity == ChipPolarity.Exclude) return Meta.Invalid(invalid(original, SearchReasons.USE_OPPOSITE))
        return when (val status = dateStatus(compact, zone)) {
            is BoundStatus.Ready -> Meta.Done(build(status.bounds))
            BoundStatus.Incomplete -> Meta.Incomplete
            BoundStatus.Invalid -> Meta.Invalid(invalid(original, SearchReasons.BAD_DATE))
        }
    }

    private sealed interface BoundStatus {
        data class Ready(val bounds: ValueBounds) : BoundStatus
        data object Incomplete : BoundStatus
        data object Invalid : BoundStatus
    }

    private fun sizeStatus(compact: String): BoundStatus {
        if (compact.isEmpty() || compact.endsWith("..") || compact.endsWith(">") || compact.endsWith("<") || compact.endsWith("=")) {
            return BoundStatus.Incomplete
        }
        sizeRange.matchEntire(compact)?.let { match ->
            val lower = scale(match.groupValues[1], match.groupValues[2]) ?: return BoundStatus.Invalid
            val upper = scale(match.groupValues[3], match.groupValues[4]) ?: return BoundStatus.Invalid
            return BoundStatus.Ready(ValueBounds(lower, false, upper, false))
        }
        sizeCompare.matchEntire(compact)?.let { match ->
            val bytes = scale(match.groupValues[2], match.groupValues[3]) ?: return BoundStatus.Invalid
            return BoundStatus.Ready(compareBounds(match.groupValues[1], bytes))
        }
        sizeExact.matchEntire(compact)?.let { match ->
            val bytes = scale(match.groupValues[1], match.groupValues[2]) ?: return BoundStatus.Invalid
            return BoundStatus.Ready(ValueBounds(bytes, false, bytes, false))
        }
        if (compact.any { it == '.' && !compact.contains("..") }) return BoundStatus.Invalid
        if (Regex("""^(>=|<=|>|<|=)?\d+[kmg]?$""").matches(compact)) return BoundStatus.Incomplete
        return BoundStatus.Invalid
    }

    private fun countStatus(compact: String): BoundStatus {
        if (compact.isEmpty() || compact.endsWith("..") || compact.endsWith(">") || compact.endsWith("<") || compact.endsWith("=")) {
            return BoundStatus.Incomplete
        }
        countRange.matchEntire(compact)?.let { match ->
            val lower = match.groupValues[1].toLongOrNull() ?: return BoundStatus.Invalid
            val upper = match.groupValues[2].toLongOrNull() ?: return BoundStatus.Invalid
            return BoundStatus.Ready(ValueBounds(lower, false, upper, false))
        }
        countCompare.matchEntire(compact)?.let { match ->
            val value = match.groupValues[2].toLongOrNull() ?: return BoundStatus.Invalid
            return BoundStatus.Ready(compareBounds(match.groupValues[1], value))
        }
        countPlus.matchEntire(compact)?.let { match ->
            val value = match.groupValues[1].toLongOrNull() ?: return BoundStatus.Invalid
            // Confirmed: x+ follows existing >= semantics (50+ is >=50).
            return BoundStatus.Ready(ValueBounds(value, false, null, false))
        }
        countExact.matchEntire(compact)?.let { match ->
            val value = match.groupValues[1].toLongOrNull() ?: return BoundStatus.Invalid
            return BoundStatus.Ready(ValueBounds(value, false, value, false))
        }
        return BoundStatus.Invalid
    }

    private fun dateStatus(compact: String, zone: ZoneId): BoundStatus {
        if (compact.isEmpty() || compact.endsWith("..") || compact.endsWith(">") || compact.endsWith("<") || compact.endsWith("=")) {
            return BoundStatus.Incomplete
        }
        dateRange.matchEntire(compact)?.let { match ->
            val start = parseDay(match.groupValues[1]) ?: return if (dateShaped(match.groupValues[1])) BoundStatus.Invalid else BoundStatus.Incomplete
            val end = parseDay(match.groupValues[2]) ?: return if (dateShaped(match.groupValues[2])) BoundStatus.Invalid else BoundStatus.Incomplete
            return BoundStatus.Ready(ValueBounds(startOf(start, zone), false, startOf(end.plusDays(1), zone), true))
        }
        dateCompare.matchEntire(compact)?.let { match ->
            val day = parseDay(match.groupValues[2]) ?: return BoundStatus.Invalid
            val op = match.groupValues[1]
            val start = startOf(day, zone)
            val next = startOf(day.plusDays(1), zone)
            val bounds = when (op) {
                ">" -> ValueBounds(next, false, null, false)
                ">=" -> ValueBounds(start, false, null, false)
                "<" -> ValueBounds(null, false, start, true)
                "<=" -> ValueBounds(null, false, next, true)
                else -> ValueBounds(start, false, next, true)
            }
            return BoundStatus.Ready(bounds)
        }
        dateExact.matchEntire(compact)?.let { match ->
            val day = parseDay(match.groupValues[1]) ?: return BoundStatus.Invalid
            return BoundStatus.Ready(ValueBounds(startOf(day, zone), false, startOf(day.plusDays(1), zone), true))
        }
        if (compact.any { it.isDigit() || it == '-' } && compact.length < 10) return BoundStatus.Incomplete
        return BoundStatus.Invalid
    }

    private fun compareBounds(op: String, value: Long): ValueBounds = when (op) {
        ">" -> ValueBounds(value, true, null, false)
        ">=" -> ValueBounds(value, false, null, false)
        "<" -> ValueBounds(null, false, value, true)
        "<=" -> ValueBounds(null, false, value, false)
        else -> ValueBounds(value, false, value, false)
    }

    private fun tagChip(
        name: String,
        category: String?,
        polarity: ChipPolarity,
        lexicon: SearchLexicon,
        shown: String,
    ): SearchChip {
        if (name.isEmpty()) {
            val reason = if (category == TagCategory.CHARACTER) SearchReasons.UNKNOWN_CHARACTER else SearchReasons.UNKNOWN_TAG
            return invalid(shown, reason)
        }
        if (containsWildcard(name)) return invalid(shown, SearchReasons.WILDCARDS)
        if (!lexicon.hasExact(name, category)) {
            val reason = if (category == TagCategory.CHARACTER) SearchReasons.UNKNOWN_CHARACTER else SearchReasons.UNKNOWN_TAG
            return invalid(shown, reason)
        }
        return SearchChip.Tag(name, category, polarity)
    }

    private fun token(chip: SearchChip, zone: ZoneId): String = when (chip) {
        is SearchChip.Tag -> polarityMark(chip.polarity) + tagBody(chip)
        is SearchChip.Rating -> polarityMark(chip.polarity) + "rating:" + ratingLetter(chip.rating)
        is SearchChip.FileName -> polarityMark(chip.polarity) + "file:" + quoteIfNeeded(chip.text)
        is SearchChip.Type -> polarityMark(chip.polarity) + "type:" + chip.type
        is SearchChip.Format -> polarityMark(chip.polarity) + "format:" + chip.extension
        is SearchChip.Size -> "size:" + formatBounds(chip.bounds, ::formatBytes)
        is SearchChip.Modified -> "modified:" + formatDateBounds(chip.bounds, zone)
        is SearchChip.Taken -> "taken:" + formatDateBounds(chip.bounds, zone)
        is SearchChip.Folder -> polarityMark(chip.polarity) + "folder:" + quoteIfNeeded(chip.name)
        is SearchChip.TagStatus -> {
            val value = if (chip.tagged) "tagged" else "untagged"
            polarityMark(chip.polarity) + "tag_status:$value"
        }
        is SearchChip.TagCount -> "tag_count:" + formatBounds(chip.bounds) { it.toString() }
        is SearchChip.Favorite -> {
            val value = if (chip.favorite) "fav" else "unfav"
            polarityMark(chip.polarity) + "is:$value"
        }
        is SearchChip.Invalid -> chip.text
    }

    private fun tagBody(chip: SearchChip.Tag): String {
        val encoded = encodeTag(chip.name)
        return when (chip.category) {
            TagCategory.CHARACTER -> "character:$encoded"
            TagCategory.FRANCHISE -> "franchise:$encoded"
            TagCategory.ARTIST -> "artist:$encoded"
            TagCategory.META -> "meta:$encoded"
            TagCategory.GENERAL -> "general:$encoded"
            TagCategory.RATING -> "rating:${ratingLetter(chip.name)}"
            else -> encoded
        }
    }

    private fun encodeTag(name: String): String =
        if (plainName.matches(name)) name.replace(' ', '_') else quoteIfNeeded(name)

    private fun formatBounds(bounds: ValueBounds, format: (Long) -> String = { it.toString() }): String {
        val lower = bounds.lower
        val upper = bounds.upper
        if (lower != null && upper != null && lower == upper && !bounds.lowerExclusive && !bounds.upperExclusive) {
            return format(lower)
        }
        if (lower != null && upper != null && !bounds.lowerExclusive && !bounds.upperExclusive) {
            return format(lower) + ".." + format(upper)
        }
        if (lower != null && upper == null) {
            return (if (bounds.lowerExclusive) ">" else ">=") + format(lower)
        }
        if (lower == null && upper != null) {
            return (if (bounds.upperExclusive) "<" else "<=") + format(upper)
        }
        return format(0)
    }

    private fun formatDateBounds(bounds: ValueBounds, zone: ZoneId): String {
        val lowerDay = bounds.lower?.let { dayOf(it, zone) }
        val upperDay = bounds.upper?.let { dayOf(it, zone) }
        if (lowerDay != null && !bounds.lowerExclusive && upperDay != null && bounds.upperExclusive) {
            val end = upperDay.minusDays(1)
            return if (end == lowerDay) lowerDay.toString() else "$lowerDay..$end"
        }
        if (lowerDay != null && !bounds.lowerExclusive && bounds.upper == null) return ">=$lowerDay"
        if (bounds.lower == null && upperDay != null && bounds.upperExclusive) return "<$upperDay"
        if (bounds.lower == null && upperDay != null && !bounds.upperExclusive) return "<=${upperDay.minusDays(1)}"
        return formatBounds(bounds) { it.toString() }
    }

    private fun formatBytes(bytes: Long): String {
        val units = listOf("gb" to (1L shl 30), "mb" to (1L shl 20), "kb" to (1L shl 10), "b" to 1L)
        for ((name, size) in units) {
            if (bytes % size == 0L) return "${bytes / size}$name"
        }
        return "${bytes}b"
    }

    private fun ratingLetter(rating: String): String = when (rating) {
        "general" -> "g"
        "sensitive" -> "s"
        "questionable" -> "q"
        "explicit" -> "e"
        else -> rating
    }

    private fun blocked(tag: SearchChip.Tag, excludes: List<SearchChip.Tag>, lexicon: SearchLexicon): Boolean {
        val matching = excludes.filter { it.name == tag.name }
        if (matching.any { it.category == null }) return true
        if (tag.category != null) return matching.any { it.category == tag.category }
        val excluded = matching.mapNotNull { it.category }.toSet()
        val categories = lexicon.categoriesOf(tag.name)
        return categories.isNotEmpty() && categories.all { it in excluded }
    }

    private fun <T : SearchChip> opposite(chips: List<T>, key: (T) -> String): Boolean {
        val included = chips.filter { it.polarity == ChipPolarity.Include }.map(key).toSet()
        val excluded = chips.filter { it.polarity == ChipPolarity.Exclude }.map(key).toSet()
        return included.any { it in excluded }
    }

    private fun overlap(bounds: List<ValueBounds>, reason: String): String? {
        if (bounds.isEmpty()) return null
        var folded: ValueBounds? = ValueBounds()
        for (bound in bounds) {
            val current = folded ?: return reason
            folded = intersect(current, bound)
        }
        return if (folded == null) reason else null
    }

    private fun sameValue(left: SearchChip, right: SearchChip): Boolean = when {
        left is SearchChip.Tag && right is SearchChip.Tag -> left.name == right.name && left.category == right.category
        left is SearchChip.Rating && right is SearchChip.Rating -> left.rating == right.rating
        left is SearchChip.FileName && right is SearchChip.FileName -> left.text.equals(right.text, ignoreCase = true)
        left is SearchChip.Type && right is SearchChip.Type -> left.type == right.type
        left is SearchChip.Format && right is SearchChip.Format -> left.extension == right.extension
        left is SearchChip.Size && right is SearchChip.Size -> left.bounds == right.bounds
        left is SearchChip.Modified && right is SearchChip.Modified -> left.bounds == right.bounds
        left is SearchChip.Taken && right is SearchChip.Taken -> left.bounds == right.bounds
        left is SearchChip.Folder && right is SearchChip.Folder -> left.name.equals(right.name, ignoreCase = true)
        left is SearchChip.TagStatus && right is SearchChip.TagStatus ->
            left.tagged == right.tagged && left.polarity == right.polarity
        left is SearchChip.TagCount && right is SearchChip.TagCount -> left.bounds == right.bounds
        left is SearchChip.Favorite && right is SearchChip.Favorite ->
            left.favorite == right.favorite && left.polarity == right.polarity
        else -> false
    }

    private data class TagDraft(val category: String?, val name: String)

    private fun tagDraft(body: String): TagDraft? {
        val prefixed = splitPrefix(body)
        if (prefixed == null) {
            if (body.contains(':')) return null
            return TagDraft(null, TagNormalizer.normalize(body))
        }
        val canonical = canonicalTagPrefix(prefixed.prefix)
        if (canonical != null && canonical != TagCategory.RATING) {
            return TagDraft(canonical, TagNormalizer.normalize(prefixed.value))
        }
        return null
    }

    private fun canonicalTagPrefix(prefix: String): String? =
        tagPrefixAliases[prefix] ?: prefix.takeIf { it in tagPrefixes }

    private data class Prefixed(val prefix: String, val value: String)

    private fun splitPrefix(text: String): Prefixed? {
        val colon = text.indexOf(':')
        if (colon <= 0) return null
        val head = text.substring(0, colon).trim().lowercase()
        return Prefixed(head, text.substring(colon + 1))
    }

    private data class PolarityStart(val polarity: ChipPolarity, val next: Int, val consumedMark: Boolean)

    private fun polarityAt(atoms: List<Atom>, index: Int): PolarityStart? {
        val atom = atoms.getOrNull(index) ?: return null
        if (atom is Atom.Word && (atom.text == "-" || atom.text == "~")) {
            return PolarityStart(if (atom.text == "~") ChipPolarity.AnyOf else ChipPolarity.Exclude, index + 1, false)
        }
        if (atom is Atom.Word && atom.text.length > 1 && (atom.text[0] == '-' || atom.text[0] == '~')) {
            val mark = if (atom.text[0] == '~') ChipPolarity.AnyOf else ChipPolarity.Exclude
            return PolarityStart(mark, index, consumedMark = true)
        }
        return PolarityStart(ChipPolarity.Include, index, consumedMark = false)
    }

    private fun splitPolarity(text: String): Pair<ChipPolarity, String> {
        val trimmed = text.trimStart()
        if (trimmed.startsWith("~") && trimmed.length > 1) return ChipPolarity.AnyOf to trimmed.drop(1).trimStart()
        if (trimmed.startsWith("-") && trimmed.length > 1) return ChipPolarity.Exclude to trimmed.drop(1).trimStart()
        return ChipPolarity.Include to trimmed
    }

    private fun stripPolarityMark(word: String, consumed: Boolean): String =
        if (consumed && word.isNotEmpty() && (word[0] == '-' || word[0] == '~')) word.drop(1) else word

    private sealed interface Atom {
        val rawText: String
        data class Word(val text: String) : Atom {
            override val rawText: String get() = text
        }
        data class Quoted(val text: String) : Atom {
            override val rawText: String get() = text
        }
    }

    private fun Atom.raw(): String = rawText

    private fun atoms(raw: String): List<Atom> {
        val out = ArrayList<Atom>()
        var index = 0
        while (index < raw.length) {
            while (index < raw.length && raw[index].isWhitespace()) index += 1
            if (index >= raw.length) break
            if (raw[index] == '"') {
                val end = raw.indexOf('"', index + 1)
                if (end < 0) {
                    out += Atom.Quoted(raw.substring(index + 1))
                    break
                }
                out += Atom.Quoted(raw.substring(index + 1, end))
                index = end + 1
                continue
            }
            val start = index
            while (index < raw.length && !raw[index].isWhitespace() && raw[index] != '"') index += 1
            out += Atom.Word(raw.substring(start, index))
        }
        return out
    }

    private fun continuable(atom: Atom): Boolean {
        if (atom !is Atom.Word) return false
        val text = atom.text
        if (text.startsWith("-") || text.startsWith("~")) return false
        if (text.contains('_') || text.contains(':') || containsWildcard(text)) return false
        return true
    }

    private fun containsWildcard(text: String): Boolean = '*' in text || '?' in text

    private fun compact(value: String): String = value.replace(" ", "")

    private fun scale(number: String, unit: String): Long? {
        val count = number.toLongOrNull() ?: return null
        val multiplier = when (unit.lowercase()) {
            "b" -> 1L
            "kb" -> 1024L
            "mb" -> 1024L * 1024L
            "gb" -> 1024L * 1024L * 1024L
            else -> return null
        }
        return try {
            Math.multiplyExact(count, multiplier)
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun parseDay(text: String): LocalDate? {
        if (!dateToken.matches(text)) return null
        return try {
            LocalDate.parse(text)
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun dateShaped(text: String): Boolean = dateToken.matches(text)

    /**
     * Picker millis are UTC midnights. Typed ranges use [startOf] in [zone],
     * so a picked day is the device's local day, not a UTC day.
     * [upper] is the next local midnight and is exclusive.
     */
    fun pickerDateBounds(startUtcMillis: Long, endUtcMillis: Long, zone: ZoneId): ValueBounds {
        val startDay = Instant.ofEpochMilli(startUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val endDay = Instant.ofEpochMilli(endUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val first = if (startDay <= endDay) startDay else endDay
        val last = if (startDay <= endDay) endDay else startDay
        return ValueBounds(startOf(first, zone), false, startOf(last.plusDays(1), zone), true)
    }

    private fun startOf(day: LocalDate, zone: ZoneId): Long =
        day.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun dayOf(millis: Long, zone: ZoneId): LocalDate? {
        val zoned = Instant.ofEpochMilli(millis).atZone(zone)
        if (zoned.toLocalTime() != LocalTime.MIDNIGHT) return null
        return zoned.toLocalDate()
    }

    private fun reasonFor(prefix: String): String = when (prefix) {
        "size" -> SearchReasons.BAD_SIZE
        "modified", "taken" -> SearchReasons.BAD_DATE
        "tag_count" -> SearchReasons.BAD_TAG_COUNT
        "type" -> SearchReasons.EXPECTED_TYPE
        "format" -> SearchReasons.BAD_FORMAT
        "tag_status" -> SearchReasons.EXPECTED_STATUS
        "rating" -> SearchReasons.UNKNOWN_RATING
        "file" -> SearchReasons.BAD_FILE
        else -> SearchReasons.UNKNOWN_FILTER
    }

    private fun invalid(text: String, reason: String): SearchChip.Invalid = SearchChip.Invalid(text, reason)

    private fun display(polarity: ChipPolarity, body: String): String = polarityMark(polarity) + body

    private fun shownTerm(polarity: ChipPolarity, body: String): String = polarityMark(polarity) + body

    private fun polarityMark(polarity: ChipPolarity): String = when (polarity) {
        ChipPolarity.Include -> ""
        ChipPolarity.Exclude -> "-"
        ChipPolarity.AnyOf -> "~"
    }

    private fun quoted(text: String): String = "\"$text\""

    private fun quoteIfNeeded(text: String): String =
        if (text.any { it.isWhitespace() } || text.contains(':')) "\"$text\"" else text

    /** UTC convenience for tests that don't care about a zone. */
    val UTC: ZoneId = ZoneOffset.UTC
}
