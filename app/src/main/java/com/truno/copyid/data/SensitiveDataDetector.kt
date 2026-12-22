package com.truno.copyid.data

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Rectangle in normalized image coordinates (0..1), origin top-left. */
data class NormRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun normalized(): NormRect {
        val l = left.coerceIn(0f, 1f)
        val t = top.coerceIn(0f, 1f)
        val r = right.coerceIn(0f, 1f)
        val b = bottom.coerceIn(0f, 1f)
        return NormRect(min(l, r), min(t, b), max(l, r), max(t, b))
    }

    fun union(other: NormRect): NormRect = NormRect(
        min(left, other.left), min(top, other.top),
        max(right, other.right), max(bottom, other.bottom)
    )

    fun expand(dx: Float, dy: Float): NormRect = NormRect(
        (left - dx).coerceIn(0f, 1f), (top - dy).coerceIn(0f, 1f),
        (right + dx).coerceIn(0f, 1f), (bottom + dy).coerceIn(0f, 1f)
    )

    fun contains(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom

    fun area(): Float = max(0f, width) * max(0f, height)

    fun intersectionArea(other: NormRect): Float {
        val w = min(right, other.right) - max(left, other.left)
        val h = min(bottom, other.bottom) - max(top, other.top)
        return if (w > 0f && h > 0f) w * h else 0f
    }

    fun iou(other: NormRect): Float {
        val inter = intersectionArea(other)
        val union = area() + other.area() - inter
        return if (union <= 0f) 0f else inter / union
    }

    /** Fraction of this rectangle that is covered by [other]. */
    fun overlapFraction(other: NormRect): Float {
        val a = area()
        return if (a <= 0f) 0f else intersectionArea(other) / a
    }
}

data class OcrWord(val text: String, val box: NormRect)

data class OcrLine(val text: String, val box: NormRect, val words: List<OcrWord>)

enum class SensitiveCategory {
    /** National ID / citizen / social security / personal registration number (e.g. BSN, SSN, PESEL, codice fiscale). */
    PERSONAL_NUMBER,
    /** Passport, ID card, driving licence, residence permit or other document number. */
    DOCUMENT_NUMBER,
    DATE_OF_BIRTH,
    PLACE_OF_BIRTH,
    NATIONALITY,
    MRZ
}

data class RedactionSuggestion(val category: SensitiveCategory, val rect: NormRect, val value: String)

/**
 * Pure-Kotlin heuristics that turn recognized text lines into suggestions for sensitive fields
 * on identity documents from any country. Field labels are recognized in Dutch, English, German,
 * French, Spanish, Italian, Portuguese and Polish (accent-insensitive), and generic patterns are
 * used for unlabeled numbers (passport-like numbers, US SSN format, Dutch BSN checksum, MRZ).
 */
object SensitiveDataDetector {

    private const val PAD_X = 0.005f
    private const val PAD_Y = 0.008f

    private data class LabelSpec(
        val category: SensitiveCategory,
        val keywords: List<String>,
    )

    private data class LabelMatch(
        val spec: LabelSpec,
        val labelWordIndices: Set<Int>,
    )

    private val MARKS = Regex("\\p{Mn}+")

    // Keywords are written folded (ASCII uppercase, accents removed). Multi-word keys are fine.
    private val SPECS: List<LabelSpec> = listOf(
        LabelSpec(
            SensitiveCategory.PERSONAL_NUMBER,
            listOf(
                // Dutch
                "BURGERSERVICENUMMER", "PERSOONSNUMMER", "BSN NUMMER", "BSN-NUMMER", "BSN",
                // English
                "SOCIAL SECURITY NUMBER", "SOCIAL SECURITY NO", "SOCIAL SECURITY",
                "SOC SECURITY NUMBER", "SOC SECURITY NO", "SOC SEC NUMBER", "SSN",
                "SOCIAL INSURANCE NUMBER", "SOCIAL INSURANCE NO",
                "PERSONAL IDENTIFICATION NUMBER", "PERSONAL IDENTIFICATION NO",
                "PERSONAL ID NUMBER", "PERSONAL ID NO", "PERSONAL ID",
                "PERSONAL NUMBER", "PERSONAL NO", "PERSONAL CODE",
                "ID NUMBER", "ID NO", "IDENTIFICATION NUMBER", "IDENTIFICATION NO",
                "NATIONAL ID NUMBER", "NATIONAL ID NO", "NATIONAL ID",
                "NATIONAL IDENTITY NUMBER", "NATIONAL IDENTITY NO", "NATIONAL IDENTITY",
                "NATIONAL INSURANCE NUMBER", "NATIONAL INSURANCE NO", "NI NUMBER",
                "CITIZEN ID", "CITIZEN ID NUMBER", "CITIZEN SERVICE NUMBER",
                "UNIQUE IDENTIFICATION NUMBER", "UNIQUE ID NUMBER",
                // German
                "SOZIALVERSICHERUNGSNUMMER", "SOZIALVERSICHERUNGSNR", "SOZIALVERSICHERUNGSNR",
                "RENTENVERSICHERUNGSNUMMER", "VERSICHERUNGSNUMMER", "VERSICHERUNGSNR",
                "PERSONALNUMMER", "STEUERIDENTIFIKATIONSNUMMER", "STEUER ID",
                // French
                "NUMERO DE SECURITE SOCIALE", "NUMERO SECURITE SOCIALE", "NO DE SECURITE SOCIALE",
                // Spanish
                "NUMERO DE SEGURIDAD SOCIAL", "NO DE SEGURIDAD SOCIAL", "NUMERO DE LA SEGURIDAD SOCIAL",
                "DNI", "NIE", "NIF", "CURP", "CEDULA", "NUMERO DE CEDULA", "CEDULA DE IDENTIDAD",
                "CEDULA DE CIUDADANIA",
                // Italian
                "CODICE FISCALE",
                // Portuguese
                "CPF", "NUMERO DO CPF", "CADASTRO DE PESSOAS FISICAS",
                // Polish
                "PESEL", "NUMER PESEL"
            )
        ),
        LabelSpec(
            SensitiveCategory.DOCUMENT_NUMBER,
            listOf(
                // Dutch
                "DOCUMENTNUMMER", "DOCUMENT NR", "PASPOORTNUMMER", "PASPOORT NR",
                "RIJBEWIJSNUMMER", "RIJBEWIJS NR",
                // English
                "DOCUMENT NUMBER", "DOCUMENT NO", "DOCUMENT NR", "DOCUMENT ID",
                "PASSPORT NUMBER", "PASSPORT NO", "PASSPORT NR", "PASSPORT ID",
                "TRAVEL DOCUMENT NUMBER", "TRAVEL DOCUMENT NO",
                "LICENCE NUMBER", "LICENCE NO", "LICENSE NUMBER", "LICENSE NO",
                "DRIVING LICENCE NUMBER", "DRIVING LICENCE NO",
                "DRIVING LICENSE NUMBER", "DRIVING LICENSE NO",
                "DRIVER LICENSE NUMBER", "DRIVER LICENCE NUMBER",
                "DRIVERS LICENCE NUMBER", "DRIVERS LICENSE NUMBER",
                "ID CARD NUMBER", "IDENTITY CARD NUMBER",
                "IDENTITY DOCUMENT NUMBER", "IDENTITY DOCUMENT NO",
                "ID DOCUMENT NUMBER", "ID DOCUMENT NO",
                "PERMIT NUMBER", "RESIDENCE PERMIT NUMBER",
                // German
                "AUSWEISNUMMER", "PERSONALAUSWEISNUMMER", "REISEPASSNUMMER", "PASSNUMMER",
                "FUHRERSCHEINNUMMER", "FUHRERSCHEIN NR", "AUSWEIS NR", "DOKUMENTENNUMMER",
                // French
                "NUMERO DU DOCUMENT", "NUMERO DE DOCUMENT", "NUMERO DOCUMENT",
                "NUMERO DU PASSEPORT", "NUMERO DE PASSEPORT", "NUMERO PASSEPORT", "NO DU PASSEPORT",
                "NO DU DOCUMENT", "NUMERO DU PERMIS", "NUMERO DE PERMIS",
                "NUMERO DU PERMIS DE CONDUIRE",
                // Spanish
                "NUMERO DE DOCUMENTO", "NUMERO DEL DOCUMENTO", "NUMERO DOCUMENTO", "NO DE DOCUMENTO",
                "NUMERO DE PASAPORTE", "NUMERO DEL PASAPORTE",
                "NUMERO DE LICENCIA", "NUMERO DE LA LICENCIA",
                // Italian
                "NUMERO DEL DOCUMENTO", "NUMERO DI DOCUMENTO",
                "NUMERO DEL PASSAPORTO", "NUMERO DI PASSAPORTO",
                "NUMERO DI PATENTE", "NUMERO DELLA PATENTE",
                // Portuguese
                "NUMERO DO DOCUMENTO", "NUMERO DE DOCUMENTO", "NUMERO DO PASSAPORTE",
                // Polish
                "NUMER DOKUMENTU", "NUMER PASZPORTU", "NUMER PRAWA JAZDY"
            )
        ),
        LabelSpec(
            SensitiveCategory.DATE_OF_BIRTH,
            listOf(
                // Dutch
                "GEBOORTEDATUM", "DATUM VAN GEBOORTE", "GEBOREN OP", "GEBOREN",
                // English
                "DATE OF BIRTH", "BIRTH DATE", "BIRTHDATE", "DOB", "BORN ON",
                // German
                "GEBURTSDATUM", "GEBOREN AM", "GEBOREN",
                // French
                "DATE DE NAISSANCE", "NE LE", "NEE LE",
                // Spanish
                "FECHA DE NACIMIENTO", "FECHA NACIMIENTO", "NACIDO EL", "NACIDA EL",
                // Italian
                "DATA DI NASCITA", "NATO IL", "NATA IL",
                // Portuguese
                "DATA DE NASCIMENTO", "DATA NASCIMENTO", "NASCIDO EM", "NASCIDA EM",
                // Polish
                "DATA URODZENIA"
            )
        ),
        LabelSpec(
            SensitiveCategory.PLACE_OF_BIRTH,
            listOf(
                "GEBOORTEPLAATS", "PLAATS VAN GEBOORTE",
                "PLACE OF BIRTH", "BIRTH PLACE", "BIRTHPLACE",
                "GEBURTSORT", "LIEU DE NAISSANCE",
                "LUGAR DE NACIMIENTO", "LUGAR NACIMIENTO",
                "LUOGO DI NASCITA", "LOCAL DE NASCIMENTO", "LOCAL NASCIMENTO",
                "MIEJSCE URODZENIA"
            )
        ),
        LabelSpec(
            SensitiveCategory.NATIONALITY,
            listOf(
                "NATIONALITEIT", "NATIONALITY",
                "STAATSANGEHORIGKEIT", "NATIONALITAT",
                "NATIONALITE", "NACIONALIDAD", "NAZIONALITA", "CITTADINANZA",
                "NACIONALIDADE", "OBYWATELSTWO", "NARODOWOSC"
            )
        ),
    )

    /** Specs with keywords sorted longest-first so "GEBOREN OP" wins over "GEBOREN". */
    private val SORTED_SPECS: List<LabelSpec> = SPECS.map { spec ->
        spec.copy(keywords = spec.keywords.distinct().sortedByDescending { it.split(' ').size })
    }

    // Dates like 01-02-1990, 1990-02-01, 01.02.1990, 1 2 90, "01 MRT 1990", "14 MAY 1985", "1ER JANVIER 1990".
    private val MONTHS = "JAN|FEB|MAA|MAR|MRT|APR|ABR|MEI|MAI|MAY|MAG|JUN|JUI|JUL|AOU|AUG|AGO|SEP|SET|OKT|OCT|OTT|OUT|NOV|DEC|DIC|DEZ|ENE|GEN|FEV|LUT|KWI|CZE|LIP|SIE|WRZ|PAZ|GRU|STY"
    private val DATE_VALUE = Regex(
        """\b\d{1,2}[\s./-]+\d{1,2}[\s./-]+\d{2,4}\b""" +
            """|\b\d{4}-\d{2}-\d{2}\b""" +
            """|\b\d{1,2}(?:ER|E|ST|ND|RD|TH)?[\s./-]+(?:$MONTHS)[A-Z]*[\s./-]+\d{2,4}\b"""
    )
    private val DATE_SEP_ONLY = Regex("""^\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}$""")
    private val DOC_TOKEN = Regex("""^(?=.*\d)[A-Z0-9]{5,14}$""")
    private val GENERIC_DOC = Regex("""^[A-Z]{2}\d{6,8}$""")
    private val SSN_FORMAT = Regex("""^\d{3}-\d{2}-\d{4}$""")
    private val PERSONAL_TOKEN = Regex("""^(?=.*\d)[A-Z0-9.\-]{5,20}$""")
    private val LETTERS_ONLY_WORD = Regex("""^[A-Z]{1,3}$""")
    private val MRZ_CHARS = Regex("""^[A-Z0-9<]{24,}$""")

    fun detect(lines: List<OcrLine>): List<RedactionSuggestion> {
        val usable = lines
            .filter { it.text.isNotBlank() && it.words.isNotEmpty() && it.box.area() > 0f }
            .sortedWith(compareBy({ it.box.top }, { it.box.left }))

        val found = mutableListOf<RedactionSuggestion>()

        for (line in usable) {
            if (isMrzLine(line)) {
                found += RedactionSuggestion(SensitiveCategory.MRZ, line.box, line.text.trim().take(48))
                continue
            }
            val label = findLabelMatch(line)
            if (label != null) {
                resolveLabel(line, label, usable)?.let { found += it }
                continue
            }
            detectGeneric(line, found)
        }

        return dedup(found).map { it.copy(rect = it.rect.expand(PAD_X, PAD_Y).normalized()) }
    }

    // ---------------------------------------------------------------- text normalization

    /** Uppercases and strips diacritics so "Geburtsdatum", "Numéro" and "Número" match folded keywords. */
    private fun fold(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return decomposed.replace(MARKS, "").uppercase(Locale.ROOT)
    }

    private fun cleanWord(raw: String): String =
        fold(raw).trim { !it.isLetterOrDigit() }.replace(Regex("\\s+"), " ")

    // ---------------------------------------------------------------- labels

    private fun findLabelMatch(line: OcrLine): LabelMatch? {
        val cleaned = line.words.map { cleanWord(it.text) }
        for (spec in SORTED_SPECS) {
            for (keyword in spec.keywords) {
                val tokens = keyword.split(' ')
                if (tokens.isEmpty() || cleaned.size < tokens.size) continue
                for (start in 0..(cleaned.size - tokens.size)) {
                    var matches = true
                    for (k in tokens.indices) {
                        if (cleaned[start + k] != tokens[k]) {
                            matches = false
                            break
                        }
                    }
                    if (matches) {
                        return LabelMatch(spec, (start until start + tokens.size).toSet())
                    }
                }
            }
        }
        return null
    }

    private fun resolveLabel(line: OcrLine, label: LabelMatch, allLines: List<OcrLine>): RedactionSuggestion? {
        // 1. Value on the same text line (label words excluded).
        val valueWords = line.words.filterIndexed { i, w -> i !in label.labelWordIndices && cleanWord(w.text).isNotEmpty() }
        pickValue(label.spec.category, valueWords)?.let { (text, words) ->
            return RedactionSuggestion(label.spec.category, unionBoxes(words), text)
        }

        // 2. Value on a nearby line (same row in another column, or the line below).
        val h = max(line.box.height, 0.01f)
        val lineCenterY = (line.box.top + line.box.bottom) / 2f
        val candidates = allLines
            .asSequence()
            .filter { it !== line && !isMrzLine(it) }
            .filter { it.box.top >= line.box.top - h * 0.6f && it.box.top <= line.box.bottom + h * 2.4f }
            .filter { findLabelMatch(it) == null }
            .sortedBy { abs((it.box.top + it.box.bottom) / 2f - lineCenterY) }
        for (candidate in candidates) {
            pickValue(label.spec.category, candidate.words)?.let { (text, words) ->
                return RedactionSuggestion(label.spec.category, unionBoxes(words), text)
            }
        }
        return null
    }

    /** Returns the redacted text and the words that make up the value, or null if [words] is not a value of [category]. */
    private fun pickValue(category: SensitiveCategory, words: List<OcrWord>): Pair<String, List<OcrWord>>? {
        val nonEmpty = words.filter { cleanWord(it.text).isNotEmpty() }
        if (nonEmpty.isEmpty()) return null
        val cleaned = nonEmpty.map { cleanWord(it.text) }
        val joined = cleaned.joinToString(" ")
        return when (category) {
            SensitiveCategory.PERSONAL_NUMBER -> pickPersonalNumber(nonEmpty, cleaned)

            SensitiveCategory.DOCUMENT_NUMBER -> {
                val picked = mutableListOf<Int>()
                for (i in cleaned.indices) {
                    val token = cleaned[i]
                    if (DOC_TOKEN.matches(token) && !looksLikeDate(token)) {
                        // Include a preceding short letter prefix ("AB 1234567").
                        if (i > 0 && LETTERS_ONLY_WORD.matches(cleaned[i - 1]) && (i - 1) !in picked) {
                            picked += i - 1
                        }
                        picked += i
                    }
                }
                if (picked.isEmpty()) return null
                val wordsPicked = picked.distinct().sorted().map { nonEmpty[it] }
                wordsPicked.joinToString(" ") { it.text.trim() } to wordsPicked
            }

            SensitiveCategory.DATE_OF_BIRTH -> {
                if (!DATE_VALUE.containsMatchIn(joined)) return null
                nonEmpty.joinToString(" ") { it.text.trim() } to nonEmpty
            }

            SensitiveCategory.PLACE_OF_BIRTH, SensitiveCategory.NATIONALITY -> {
                if (joined.count { it.isLetter() } < 2) return null
                nonEmpty.joinToString(" ") { it.text.trim() } to nonEmpty
            }

            SensitiveCategory.MRZ -> null
        }
    }

    /**
     * Picks national-ID style values: single alphanumeric tokens (e.g. "123-45-6789", "1112.22.333",
     * "RSSMRA90A01H501U", "AB123456789") or groups of 2-4 numeric words ("111 222 333").
     */
    private fun pickPersonalNumber(nonEmpty: List<OcrWord>, cleaned: List<String>): Pair<String, List<OcrWord>>? {
        val picked = mutableListOf<Int>()
        for (i in cleaned.indices) {
            val token = cleaned[i]
            if (PERSONAL_TOKEN.matches(token) && !looksLikeDate(token)) {
                if (i > 0 && LETTERS_ONLY_WORD.matches(cleaned[i - 1]) && (i - 1) !in picked) {
                    picked += i - 1
                }
                picked += i
            }
        }
        if (picked.isNotEmpty()) {
            val wordsPicked = picked.distinct().sorted().map { nonEmpty[it] }
            return wordsPicked.joinToString(" ") { it.text.trim() } to wordsPicked
        }

        // Grouped numeric words such as "123 45 6789" or "111 222 333".
        for (start in cleaned.indices) {
            if (!isNumericToken(cleaned[start])) continue
            var combined = ""
            var firstCandidate: Pair<String, IntRange>? = null
            for (end in start until min(cleaned.size, start + 4)) {
                val token = cleaned[end]
                if (!isNumericToken(token)) break
                combined = if (combined.isEmpty()) token else "$combined $token"
                val digits = combined.filter { it.isDigit() }
                if (digits.length > 16) break
                if (digits.length in 6..16) {
                    val asDashed = combined.replace(' ', '-')
                    // Never pick something that is actually a calendar date.
                    if (looksLikeDate(combined) || looksLikeDate(asDashed)) break
                    if (firstCandidate == null) firstCandidate = combined to (start..end)
                    // Prefer the common 8-9 digit national number length (3-2-4 SSN, 3x3 BSN, ...).
                    if (digits.length in 8..9) {
                        firstCandidate = combined to (start..end)
                        break
                    }
                }
            }
            firstCandidate?.let { (_, range) ->
                val words = range.map { nonEmpty[it] }
                return words.joinToString(" ") { it.text.trim() } to words
            }
        }
        return null
    }

    private fun isNumericToken(token: String): Boolean =
        token.isNotEmpty() && token.all { it.isDigit() || it == '.' || it == '-' }

    private fun unionBoxes(words: List<OcrWord>): NormRect = words.map { it.box }.reduce { a, b -> a.union(b) }

    // ---------------------------------------------------------------- generic patterns

    private fun isMrzLine(line: OcrLine): Boolean {
        val compact = fold(line.text).filter { !it.isWhitespace() }
        if (compact.length < 16) return false
        // Machine-readable zones use '<' as filler; two or more chevrons is a very strong signal.
        if (compact.count { it == '<' } >= 2) return true
        // Fallback for MRZ lines printed without filler chevrons: one unbroken 30-44 char token.
        if (line.words.size == 1 && compact.length in 30..44 && MRZ_CHARS.matches(compact)) {
            val digits = compact.count { it.isDigit() }
            val letters = compact.count { it.isLetter() }
            return digits >= 6 && letters >= 4
        }
        return false
    }

    private fun detectGeneric(line: OcrLine, out: MutableList<RedactionSuggestion>) {
        val words = line.words
        val cleaned = words.map { cleanWord(it.text) }

        // Document numbers like AB1234567 without a label nearby.
        for (i in words.indices) {
            val token = cleaned[i]
            if (GENERIC_DOC.matches(token) && !looksLikeDate(token)) {
                out += RedactionSuggestion(SensitiveCategory.DOCUMENT_NUMBER, words[i].box, token)
            }
            // US Social Security style 3-2-4 numbers are distinctive enough to flag without a label.
            if (SSN_FORMAT.matches(token)) {
                out += RedactionSuggestion(SensitiveCategory.PERSONAL_NUMBER, words[i].box, token)
            }
        }

        // Dutch BSN-style numbers: single word (with optional . or - separators) or consecutive numeric words.
        // The 11-test checksum flags these even without a label.
        var i = 0
        while (i < words.size) {
            var matched = false
            var combined = ""
            var j = i
            while (j < words.size && j < i + 3) {
                val token = cleaned[j]
                if (!isNumericToken(token)) break
                combined = if (combined.isEmpty()) token else "$combined $token"
                val digits = combined.filter { it.isDigit() }
                if (digits.length in 8..9) {
                    if (combined == token) {
                        if (!looksLikeDate(token) && isValidBsn(digits)) {
                            out += RedactionSuggestion(SensitiveCategory.PERSONAL_NUMBER, words[i].box, token)
                            matched = true
                        }
                    } else {
                        if (!looksLikeDate(digits) && !looksLikeDate(combined.replace(' ', '-'))) {
                            if (isValidBsn(digits)) {
                                val picked = (i..j).map { words[it].box }.reduce { a, b -> a.union(b) }
                                out += RedactionSuggestion(SensitiveCategory.PERSONAL_NUMBER, picked, combined)
                                matched = true
                            }
                        }
                    }
                    break
                }
                if (digits.length > 9) break
                j++
            }
            i = if (matched) j + 1 else i + 1
        }
    }

    /** Dutch BSN 11-test; kept as one of several generic national-number heuristics. */
    fun isValidBsn(digits: String): Boolean {
        if (digits.length !in 8..9 || digits.any { !it.isDigit() }) return false
        if (digits.all { it == '0' }) return false
        val d = digits.padStart(9, '0')
        var sum = 0
        for (k in 0 until 8) sum += (9 - k) * (d[k] - '0')
        sum -= d[8] - '0'
        return sum % 11 == 0
    }

    /** True for values that look like calendar dates (used to avoid redacting dates as numbers). */
    fun looksLikeDate(raw: String): Boolean {
        val s = fold(raw).trim()
        if (DATE_SEP_ONLY.matches(s)) return true
        val digits = s.filter { it.isDigit() }
        if (digits.length != 8) return false
        if (s.any { it.isLetter() }) return false
        if (!s.all { it.isDigit() || it == ' ' || it == '-' || it == '.' }) return false
        val dd = digits.substring(0, 2).toIntOrNull() ?: return false
        val mm = digits.substring(2, 4).toIntOrNull() ?: return false
        val yyyy = digits.substring(4, 8).toIntOrNull() ?: return false
        if (dd in 1..31 && mm in 1..12 && yyyy in 1900..2100) return true
        val y = digits.substring(0, 4).toIntOrNull() ?: return false
        val m = digits.substring(4, 6).toIntOrNull() ?: return false
        val d = digits.substring(6, 8).toIntOrNull() ?: return false
        return y in 1900..2100 && m in 1..12 && d in 1..31
    }

    private fun dedup(list: List<RedactionSuggestion>): List<RedactionSuggestion> {
        val result = mutableListOf<RedactionSuggestion>()
        val sorted = list.sortedWith(compareBy({ it.rect.top }, { it.rect.left }, { it.category.ordinal }))
        for (s in sorted) {
            val conflicts = result.any { e ->
                e.rect.iou(s.rect) > 0.55f ||
                    e.rect.overlapFraction(s.rect) > 0.85f ||
                    s.rect.overlapFraction(e.rect) > 0.85f
            }
            if (!conflicts) result += s
        }
        return result.sortedWith(compareBy({ it.rect.top }, { it.rect.left })).take(40)
    }

    /** Rotate a normalized rectangle 90 degrees clockwise (matches rotating the bitmap clockwise). */
    fun rotateRectCw(r: NormRect): NormRect = NormRect(1f - r.bottom, r.left, 1f - r.top, r.right)
}
