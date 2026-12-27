package dev.trackmyparcel.android.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Fully on-device OCR using Google Play Services ML Kit Text Recognition (unbundled model).
 * Never uploads screenshots anywhere and requires zero storage permissions (uses Android Photo Picker).
 */
object ScreenshotTextExtractor {
    suspend fun extractText(context: Context, imageUri: Uri): Result<String> {
        val image = runCatching { InputImage.fromFilePath(context, imageUri) }
            .getOrElse { return Result.failure(it) }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    recognizer.close()
                    if (cont.isActive) cont.resume(Result.success(result.text.take(32768)))
                }
                .addOnFailureListener { error ->
                    recognizer.close()
                    if (cont.isActive) cont.resume(Result.failure(error))
                }
            cont.invokeOnCancellation {
                runCatching { recognizer.close() }
            }
        }
    }
}
