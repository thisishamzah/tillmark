package com.tillmark.app.data

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tillmark.core.TextRun
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

fun interface TextReader {
    suspend fun read(picture: Bitmap): List<TextRun>
}

/** Reads Latin letters and digits with a model that is part of the app, so pictures never leave the phone. */
class MlKitTextReader : TextReader {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun read(picture: Bitmap): List<TextRun> = suspendCancellableCoroutine { waiting ->
        recognizer.process(InputImage.fromBitmap(picture, 0))
            .addOnSuccessListener { text ->
                waiting.resume(
                    text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                        line.boundingBox?.let { TextRun(line.text, it.left, it.top, it.right, it.bottom) }
                    },
                )
            }
            .addOnFailureListener { waiting.resumeWithException(it) }
    }
}
