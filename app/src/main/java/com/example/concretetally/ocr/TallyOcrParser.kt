package com.example.concretetally.ocr

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

data class ParsedTallyDraft(
    val ticketNumber: String = "",
    val truckNumber: String = "",
    val volume: String = "",
    val mixGrade: String = "",
    val slump: String = "",
    val rawText: String = ""
)

object TallyOcrParser {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    @OptIn(ExperimentalGetImage::class)
    suspend fun scanImageProxy(imageProxy: ImageProxy): ParsedTallyDraft {
        val mediaImage = imageProxy.image ?: run {
            imageProxy.close()
            return ParsedTallyDraft()
        }

        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        return try {
            val visionText = suspendCoroutine { continuation ->
                recognizer.process(inputImage)
                    .addOnSuccessListener { continuation.resume(it) }
                    .addOnFailureListener { continuation.resumeWithException(it) }
            }
            parseRawText(visionText.text)
        } finally {
            imageProxy.close()
        }
    }

    fun parseRawText(text: String): ParsedTallyDraft {
        val ticketRegex = Regex("""(?i)(?:ticket|docket|tally|no\.?)\s*[:#-]?\s*([A-Z0-9-]{3,15})""")
        val truckRegex = Regex("""(?i)(?:truck|unit|mixer|veh\.?)\s*[:#-]?\s*([A-Z0-9-]{1,10})""")
        val volumeRegex = Regex("""(?i)(?:vol(?:ume)?|qty|load)?\s*[:#-]?\s*(\d{1,2}(?:\.\d{1,2})?)\s*(?:m3|m³|cy|yd3|yds?)""")
        val gradeRegex = Regex("""(?i)\b(\d{4}\s*PSI|[CM]\d{2}(?:/\d{2})?)\b""")
        val slumpRegex = Regex("""(?i)slump\s*[:#-]?\s*(\d{1,3}(?:\.\d)?\s*(?:mm|in|")?)""")

        return ParsedTallyDraft(
            ticketNumber = ticketRegex.find(text)?.groupValues?.get(1)?.trim().orEmpty(),
            truckNumber = truckRegex.find(text)?.groupValues?.get(1)?.trim().orEmpty(),
            volume = volumeRegex.find(text)?.groupValues?.get(1)?.trim().orEmpty(),
            mixGrade = gradeRegex.find(text)?.groupValues?.get(1)?.trim().orEmpty(),
            slump = slumpRegex.find(text)?.groupValues?.get(1)?.trim().orEmpty(),
            rawText = text
        )
    }
}
