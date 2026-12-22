package com.truno.copyid.data

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Runs fully on-device ML Kit text recognition and feeds the result to [SensitiveDataDetector]. */
class DocumentAnalyzer {

    suspend fun analyze(bitmap: Bitmap): List<RedactionSuggestion> = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { text ->
                try {
                    val suggestions = mapSuggestions(text, bitmap.width, bitmap.height)
                    if (cont.isActive) cont.resume(suggestions)
                } catch (e: Exception) {
                    if (cont.isActive) cont.resumeWithException(e)
                } finally {
                    recognizer.close()
                }
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resumeWithException(e)
                recognizer.close()
            }
    }

    internal fun mapSuggestions(text: Text, width: Int, height: Int): List<RedactionSuggestion> {
        if (width <= 0 || height <= 0) return emptyList()
        val lines = mutableListOf<OcrLine>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val lineBox = line.boundingBox ?: continue
                val norm = normalize(lineBox, width, height) ?: continue
                val words = line.elements.mapNotNull { element ->
                    val box = element.boundingBox ?: return@mapNotNull null
                    val normalized = normalize(box, width, height) ?: return@mapNotNull null
                    OcrWord(element.text, normalized)
                }
                if (words.isEmpty()) continue
                lines += OcrLine(line.text, norm, words)
            }
        }
        return SensitiveDataDetector.detect(lines)
    }

    private fun normalize(rect: Rect, width: Int, height: Int): NormRect? {
        if (rect.width() <= 0 || rect.height() <= 0) return null
        return NormRect(
            rect.left.toFloat() / width,
            rect.top.toFloat() / height,
            rect.right.toFloat() / width,
            rect.bottom.toFloat() / height
        ).normalized()
    }
}
