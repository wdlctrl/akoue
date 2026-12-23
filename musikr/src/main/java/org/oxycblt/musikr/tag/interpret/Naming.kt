/*
 * Copyright (c) 2024 Auxio Project
 * Naming.kt is part of Auxio.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.oxycblt.musikr.tag.interpret

import android.icu.text.Transliterator
import android.os.Build
import java.text.CollationKey
import java.text.Collator
import org.oxycblt.musikr.tag.Name
import org.oxycblt.musikr.tag.Placeholder
import org.oxycblt.musikr.tag.Token

abstract class Naming {
    fun name(raw: String?, sort: String?, placeholder: Placeholder): Name =
        if (raw != null) {
            name(raw, sort)
        } else {
            Name.Unknown(placeholder)
        }

    abstract fun name(raw: String, sort: String?): Name.Known

    companion object {
        fun intelligent(): Naming = IntelligentNaming

        fun simple(): Naming = SimpleNaming
    }
}

data object IntelligentNaming : Naming() {
    override fun name(raw: String, sort: String?): Name.Known = IntelligentKnownName(raw, sort)
}

data object SimpleNaming : Naming() {
    override fun name(raw: String, sort: String?): Name.Known = SimpleKnownName(raw, sort)
}

private val baseCollator: Collator = Collator.getInstance().apply { strength = Collator.PRIMARY }

/** One collator per thread: names are built in parallel, and a shared one would serialize them. */
private val threadCollator =
    object : ThreadLocal<Collator>() {
        override fun initialValue() = baseCollator.clone() as Collator
    }

private val collator: Collator
    get() = threadCollator.get()!!

/**
 * One "Any-Latin" transliterator per thread (they are costly to build and not documented as
 * thread-safe), or null where the system has none.
 */
private val latinTransliterator =
    object : ThreadLocal<Transliterator?>() {
        // Not ThreadLocal.withInitial: that needs API 26, and the app runs from 24.
        override fun initialValue(): Transliterator? =
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    Transliterator.getAvailableIDs().asSequence().contains("Any-Latin")
            ) {
                Transliterator.getInstance("Any-Latin;")
            } else {
                null
            }
    }

/** True if every character is ASCII or Latin-1/Latin Extended (up to U+024F): nothing to do. */
private fun String.isLatin() = all { it.code < 0x250 }

private val punctRegex by lazy { Regex("[\\p{Punct}+]") }

/** [replace] with [punctRegex], skipping the regex for names that plainly have no punctuation. */
private fun String.replacePunct(replacement: String) =
    if (all { it.isLetterOrDigit() || it == ' ' }) this else replace(punctRegex, replacement)

// TODO: Consider how you want to handle whitespace and "gaps" in names.

/**
 * Plain [Name.Known] implementation that is internationalization-safe.
 *
 * @author Alexander Capehart (OxygenCobalt)
 */
private data class SimpleKnownName(override val raw: String, override val sort: String?) :
    Name.Known() {
    override val tokens = listOf(parseToken(sort ?: raw))

    private fun parseToken(name: String): Token {
        // Remove excess punctuation from the string, as those usually aren't considered in sorting.
        val stripped = name.replacePunct("").trim().ifEmpty { name }
        val collationKey = collator.getCollationKey(stripped)
        // Always use lexicographic mode since we aren't parsing any numeric components
        return Token(collationKey, Token.Type.LEXICOGRAPHIC)
    }
}

/**
 * [Name.Known] implementation that adds advanced sorting behavior at the cost of localization.
 *
 * @author Alexander Capehart (OxygenCobalt)
 */
private data class IntelligentKnownName(override val raw: String, override val sort: String?) :
    Name.Known() {
    override val tokens = parseTokens(sort ?: raw)

    private fun parseTokens(name: String): List<Token> {
        // TODO: This routine is consuming much of the song building runtime, find a way to
        //  optimize it
        var stripped =
            name
                // Replace punctuation with spaces to create token boundaries, improving
                // sorting of names like "15-9" vs "15-10".
                .replacePunct(" ")
                .let { it.ifBlank { name } }
                .run {
                    // Strip any english articles like "the" or "an" from the start, as music
                    // sorting should ignore such when possible.
                    when {
                        length > 4 && startsWith("the ", ignoreCase = true) -> substring(4)
                        length > 3 && startsWith("an ", ignoreCase = true) -> substring(3)
                        length > 2 && startsWith("a ", ignoreCase = true) -> substring(2)
                        else -> this
                    }
                }

        // Transliterate to latin if available. Names already in the Latin script (nearly all of
        // them) are left alone: building the transliterator per name made this the slowest part
        // of loading the library (about 8 ms a song).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !stripped.isLatin()) {
            latinTransliterator.get()?.let { stripped = it.transliterate(stripped) }
        }

        // To properly compare numeric components in names, we have to split them up into
        // individual lexicographic and numeric tokens and then individually compare them
        // with special logic.
        if (stripped.isNotEmpty() && stripped.none { it.isDigit() }) {
            return listOf(parseToken(stripped))
        }
        return TOKEN_REGEX.findAll(stripped).mapTo(mutableListOf()) { parseToken(it.value) }
    }

    private fun parseToken(value: String): Token {
        // Remove excess whitespace where possible
        val token = value.trim().ifEmpty { value }
        val collationKey: CollationKey
        val type: Token.Type
        // Separate each token into their numeric and lexicographic counterparts.
        if (token.first().isDigit()) {
            // The digit string comparison breaks with preceding zero digits, remove those
            val digits = token.trimStart { Character.getNumericValue(it) == 0 }.ifEmpty { token }
            // Other languages have other types of digit strings, still use collation keys
            collationKey = collator.getCollationKey(digits)
            type = Token.Type.NUMERIC
        } else {
            collationKey = collator.getCollationKey(token)
            type = Token.Type.LEXICOGRAPHIC
        }
        return Token(collationKey, type)
    }

    companion object {
        private val TOKEN_REGEX by lazy { Regex("(\\d+)|(\\D+)") }
    }
}
