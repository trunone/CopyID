package com.truno.copyid

import com.truno.copyid.data.NormRect
import com.truno.copyid.data.OcrLine
import com.truno.copyid.data.OcrWord
import com.truno.copyid.data.RedactionSuggestion
import com.truno.copyid.data.SensitiveCategory
import com.truno.copyid.data.SensitiveDataDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveDataDetectorTest {

    /** Builds a line whose words are spread evenly from [left] to [left] + [width]. */
    private fun line(
        text: String,
        top: Float,
        left: Float = 0.05f,
        width: Float = 0.6f,
        height: Float = 0.03f,
    ): OcrLine {
        val tokens = text.split(" ").filter { it.isNotBlank() }
        val box = NormRect(left, top, left + width, top + height)
        val slot = width / tokens.size
        val words = tokens.mapIndexed { i, token ->
            OcrWord(token, NormRect(left + i * slot, top, left + (i + 1) * slot, top + height))
        }
        return OcrLine(text, box, words)
    }

    private fun List<RedactionSuggestion>.only(category: SensitiveCategory): RedactionSuggestion {
        val matches = filter { it.category == category }
        assertEquals("Expected exactly one ${category.name} suggestion, got $matches", 1, matches.size)
        return matches.first()
    }

    // ------------------------------------------------------------------ Dutch documents

    @Test
    fun bsnWithLabelOnSameLineIsDetected() {
        val result = SensitiveDataDetector.detect(listOf(line("Burgerservicenummer 1112.22.333", 0.30f)))
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.PERSONAL_NUMBER, result[0].category)
        assertEquals("1112.22.333", result[0].value)
        // The box must not cover the label word.
        assertTrue(result[0].rect.left > 0.2f)
    }

    @Test
    fun bsnBelowLabelIsDetected() {
        val lines = listOf(
            line("BSN", 0.30f, width = 0.10f),
            line("111222333", 0.34f, width = 0.25f),
        )
        val result = SensitiveDataDetector.detect(lines)
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.PERSONAL_NUMBER, result[0].category)
        assertEquals("111222333", result[0].value)
        // Should point to the value line, not the label line.
        assertTrue(result[0].rect.top >= 0.33f)
    }

    @Test
    fun genericBsnWithValidChecksumIsDetected() {
        val result = SensitiveDataDetector.detect(listOf(line("Referentie 111222333", 0.50f)))
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.PERSONAL_NUMBER, result[0].category)
    }

    @Test
    fun numberWithInvalidChecksumIsNotPersonalNumber() {
        val result = SensitiveDataDetector.detect(listOf(line("Referentie 111222334", 0.50f)))
        assertTrue(result.none { it.category == SensitiveCategory.PERSONAL_NUMBER })
    }

    @Test
    fun labelAndGenericDetectionDoNotDuplicate() {
        val result = SensitiveDataDetector.detect(listOf(line("BSN 111222333", 0.30f)))
        assertEquals(1, result.count { it.category == SensitiveCategory.PERSONAL_NUMBER })
    }

    @Test
    fun plainDatesAreNotRedactedAsNumbers() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("01-01-1990", 0.10f),
                line("2024-03-15", 0.20f),
                line("01/02/1991", 0.30f),
            )
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun bsnHelpersWork() {
        assertTrue(SensitiveDataDetector.isValidBsn("111222333"))
        assertTrue(SensitiveDataDetector.isValidBsn("111222333".takeLast(9)))
        assertFalse(SensitiveDataDetector.isValidBsn("111222334"))
        assertFalse(SensitiveDataDetector.isValidBsn("000000000"))
        assertTrue(SensitiveDataDetector.looksLikeDate("01-01-1990"))
        assertTrue(SensitiveDataDetector.looksLikeDate("01 01 1990"))
        assertTrue(SensitiveDataDetector.looksLikeDate("19900101"))
        assertFalse(SensitiveDataDetector.looksLikeDate("111222333"))
    }

    @Test
    fun documentNumberSameLine() {
        val result = SensitiveDataDetector.detect(listOf(line("Documentnummer AB1234567", 0.20f)))
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.DOCUMENT_NUMBER, result[0].category)
        assertEquals("AB1234567", result[0].value)
    }

    @Test
    fun documentNumberOnLineBelow() {
        val lines = listOf(
            line("Documentnummer", 0.20f, width = 0.25f),
            line("AB1234567", 0.24f, width = 0.20f),
        )
        val result = SensitiveDataDetector.detect(lines)
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.DOCUMENT_NUMBER, result[0].category)
        assertEquals("AB1234567", result[0].value)
        assertTrue(result[0].rect.top >= 0.23f)
    }

    @Test
    fun genericDocumentNumberFormat() {
        val result = SensitiveDataDetector.detect(listOf(line("Gegevens AB1234567", 0.50f)))
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.DOCUMENT_NUMBER, result[0].category)
        assertEquals("AB1234567", result[0].value)
    }

    @Test
    fun dateOfBirthSameLine() {
        val result = SensitiveDataDetector.detect(listOf(line("Geboortedatum 01 MRT 1990", 0.40f)))
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.DATE_OF_BIRTH, result[0].category)
        assertEquals("01 MRT 1990", result[0].value)
    }

    @Test
    fun dateOfBirthBelowLabel() {
        val lines = listOf(
            line("Geboortedatum", 0.40f, width = 0.25f),
            line("01 MRT 1990", 0.44f, width = 0.25f),
        )
        val result = SensitiveDataDetector.detect(lines)
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.DATE_OF_BIRTH, result[0].category)
        assertTrue(result[0].rect.top >= 0.43f)
    }

    @Test
    fun placeOfBirthAndNationality() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("Geboorteplaats Amsterdam", 0.50f),
                line("Nationaliteit Nederlandse", 0.60f),
            )
        )
        assertEquals(2, result.size)
        assertEquals("Amsterdam", result.only(SensitiveCategory.PLACE_OF_BIRTH).value)
        assertEquals("Nederlandse", result.only(SensitiveCategory.NATIONALITY).value)
    }

    @Test
    fun mrzLinesAreDetected() {
        val lines = listOf(
            line("P<NLDDE<BRUIJN<<WILLEKE<LISELOTTE<<<<<<<<<<<<", 0.80f, width = 0.9f),
            line("NX12345671NLD9001015M3001012<<<<<<<<<<<<<<00", 0.84f, width = 0.9f),
        )
        val result = SensitiveDataDetector.detect(lines)
        assertEquals(2, result.count { it.category == SensitiveCategory.MRZ })
    }

    // ------------------------------------------------------------------ general / international documents

    @Test
    fun englishPassportStyleLabelsAreDetected() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("PASSPORT NO. C01X00T47", 0.10f),
                line("DATE OF BIRTH 14 MAY 1985", 0.20f),
                line("PLACE OF BIRTH Berlin", 0.30f),
                line("NATIONALITY German", 0.40f),
                line("SOCIAL SECURITY NUMBER 123-45-6789", 0.50f),
            )
        )
        assertEquals(5, result.size)
        assertEquals("C01X00T47", result.only(SensitiveCategory.DOCUMENT_NUMBER).value)
        assertEquals("14 MAY 1985", result.only(SensitiveCategory.DATE_OF_BIRTH).value)
        assertEquals("Berlin", result.only(SensitiveCategory.PLACE_OF_BIRTH).value)
        assertEquals("German", result.only(SensitiveCategory.NATIONALITY).value)
        assertEquals("123-45-6789", result.only(SensitiveCategory.PERSONAL_NUMBER).value)
    }

    @Test
    fun germanLabelsAreDetected() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("Geburtsdatum 14.05.1985", 0.10f),
                line("Geburtsort München", 0.20f),
                line("Staatsangehörigkeit deutsch", 0.30f),
                line("Reisepassnummer C01X00T47", 0.40f),
                line("Personalausweisnummer T22000129", 0.50f),
                line("Rentenversicherungsnummer 65170839W013", 0.60f),
            )
        )
        assertEquals("14.05.1985", result.only(SensitiveCategory.DATE_OF_BIRTH).value)
        assertEquals("München", result.only(SensitiveCategory.PLACE_OF_BIRTH).value)
        assertEquals("deutsch", result.only(SensitiveCategory.NATIONALITY).value)
        assertEquals(2, result.count { it.category == SensitiveCategory.DOCUMENT_NUMBER })
        assertEquals("65170839W013", result.only(SensitiveCategory.PERSONAL_NUMBER).value)
    }

    @Test
    fun frenchLabelsAreDetected() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("Date de naissance 1er janvier 1990", 0.10f),
                line("Lieu de naissance Lyon", 0.20f),
                line("Nationalité française", 0.30f),
                line("Numéro du passeport 12AB34567", 0.40f),
            )
        )
        assertEquals("1er janvier 1990", result.only(SensitiveCategory.DATE_OF_BIRTH).value)
        assertEquals("Lyon", result.only(SensitiveCategory.PLACE_OF_BIRTH).value)
        assertEquals("française", result.only(SensitiveCategory.NATIONALITY).value)
        assertEquals("12AB34567", result.only(SensitiveCategory.DOCUMENT_NUMBER).value)
    }

    @Test
    fun spanishLabelsAreDetected() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("Fecha de nacimiento 02/03/1988", 0.10f),
                line("Lugar de nacimiento Sevilla", 0.20f),
                line("Nacionalidad española", 0.30f),
                line("Número de documento X1234567L", 0.40f),
                line("Número de la seguridad social 281234567890", 0.50f),
            )
        )
        assertEquals("02/03/1988", result.only(SensitiveCategory.DATE_OF_BIRTH).value)
        assertEquals("Sevilla", result.only(SensitiveCategory.PLACE_OF_BIRTH).value)
        assertEquals("española", result.only(SensitiveCategory.NATIONALITY).value)
        assertEquals("X1234567L", result.only(SensitiveCategory.DOCUMENT_NUMBER).value)
        assertEquals("281234567890", result.only(SensitiveCategory.PERSONAL_NUMBER).value)
    }

    @Test
    fun italianLabelsAndCodiceFiscaleAreDetected() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("Data di nascita 01/01/1990", 0.10f),
                line("Luogo di nascita Roma", 0.20f),
                line("Cittadinanza italiana", 0.30f),
                line("Numero del passaporto YA1234567", 0.40f),
                line("Codice fiscale RSSMRA90A01H501U", 0.50f),
            )
        )
        assertEquals("01/01/1990", result.only(SensitiveCategory.DATE_OF_BIRTH).value)
        assertEquals("Roma", result.only(SensitiveCategory.PLACE_OF_BIRTH).value)
        assertEquals("italiana", result.only(SensitiveCategory.NATIONALITY).value)
        assertEquals("YA1234567", result.only(SensitiveCategory.DOCUMENT_NUMBER).value)
        assertEquals("RSSMRA90A01H501U", result.only(SensitiveCategory.PERSONAL_NUMBER).value)
    }

    @Test
    fun portugueseAndPolishLabelsAreDetected() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("Data de nascimento 05/06/1991", 0.10f),
                line("Local de nascimento Lisboa", 0.20f),
                line("Nacionalidade portuguesa", 0.30f),
                line("Número do documento AB1234567", 0.40f),
                line("Data urodzenia 07.08.1992", 0.50f),
                line("Miejsce urodzenia Kraków", 0.60f),
                line("Obywatelstwo polskie", 0.70f),
                line("PESEL 90010112345", 0.80f),
            )
        )
        assertEquals(2, result.count { it.category == SensitiveCategory.DATE_OF_BIRTH })
        assertEquals(2, result.count { it.category == SensitiveCategory.PLACE_OF_BIRTH })
        assertEquals(2, result.count { it.category == SensitiveCategory.NATIONALITY })
        assertEquals("AB1234567", result.only(SensitiveCategory.DOCUMENT_NUMBER).value)
        assertEquals("90010112345", result.only(SensitiveCategory.PERSONAL_NUMBER).value)
    }

    @Test
    fun labelsAreDetectedWithAccentsAndCaseVariations() {
        val result = SensitiveDataDetector.detect(
            listOf(
                line("Numéro de sécurité sociale 185077511600112", 0.10f),
                line("Datum van geboorte 05-06-1985", 0.20f),
                line("Geburtsdatum 09.09.1999", 0.30f),
            )
        )
        assertEquals("185077511600112", result.only(SensitiveCategory.PERSONAL_NUMBER).value)
        assertEquals(2, result.count { it.category == SensitiveCategory.DATE_OF_BIRTH })
    }

    @Test
    fun unlabeledSsnFormatIsDetected() {
        val result = SensitiveDataDetector.detect(listOf(line("Referentie 123-45-6789", 0.50f)))
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.PERSONAL_NUMBER, result[0].category)
        assertEquals("123-45-6789", result[0].value)
    }

    @Test
    fun groupedNumericPersonalNumberIsDetected() {
        val result = SensitiveDataDetector.detect(listOf(line("SSN 111 222 333", 0.30f)))
        assertEquals("111 222 333", result.only(SensitiveCategory.PERSONAL_NUMBER).value)
    }

    @Test
    fun dateOfBirthIsNotAlsoFlaggedAsPersonalNumber() {
        val result = SensitiveDataDetector.detect(listOf(line("Geboortedatum 01-01-1990", 0.40f)))
        assertEquals(1, result.size)
        assertEquals(SensitiveCategory.DATE_OF_BIRTH, result[0].category)
        assertEquals("01-01-1990", result[0].value)
    }

    @Test
    fun valueOnSeparateColumnIsFoundForLabels() {
        val lines = listOf(
            line("Surname", 0.10f, left = 0.05f, width = 0.20f),
            line("DE BRUIJN", 0.10f, left = 0.55f, width = 0.30f),
            line("Date of birth", 0.20f, left = 0.05f, width = 0.25f),
            line("14 MAY 1985", 0.20f, left = 0.55f, width = 0.25f),
            line("Nationality", 0.30f, left = 0.05f, width = 0.22f),
            line("German", 0.30f, left = 0.55f, width = 0.15f),
        )
        val result = SensitiveDataDetector.detect(lines)
        assertEquals(2, result.size)
        assertEquals("14 MAY 1985", result.only(SensitiveCategory.DATE_OF_BIRTH).value)
        assertEquals("German", result.only(SensitiveCategory.NATIONALITY).value)
        // Values come from the right column, not the label column.
        assertTrue(result.all { it.rect.left >= 0.5f })
    }

    @Test
    fun rotateRectClockwise() {
        val r = NormRect(0.1f, 0.2f, 0.3f, 0.4f)
        val rotated = SensitiveDataDetector.rotateRectCw(r)
        assertEquals(0.6f, rotated.left, 0.0001f)
        assertEquals(0.1f, rotated.top, 0.0001f)
        assertEquals(0.8f, rotated.right, 0.0001f)
        assertEquals(0.3f, rotated.bottom, 0.0001f)

        var back = r
        repeat(4) { back = SensitiveDataDetector.rotateRectCw(back) }
        assertEquals(r.left, back.left, 0.0001f)
        assertEquals(r.top, back.top, 0.0001f)
        assertEquals(r.right, back.right, 0.0001f)
        assertEquals(r.bottom, back.bottom, 0.0001f)
    }
}
