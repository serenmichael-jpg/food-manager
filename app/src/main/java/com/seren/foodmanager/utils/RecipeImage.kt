package com.seren.foodmanager.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * Le foto delle ricette sono salvate direttamente nel documento Firestore
 * come data URI JPEG compresso ("data:image/jpeg;base64,...").
 * Così sono sincronizzate su tutti i dispositivi e non dipendono da Firebase Storage
 * (che richiede la fatturazione attiva).
 */
object RecipeImage {
    private const val PREFIX = "data:image/jpeg;base64,"
    private const val MAX_SIDE = 1024
    private const val MAX_BYTES = 180 * 1024 // resta ben sotto il limite di 1 MB per documento

    fun isEmbedded(url: String) = url.startsWith("data:image")

    fun isFirebaseStorage(url: String) =
        url.contains("firebasestorage.googleapis.com") || url.startsWith("gs://")

    /** Ridimensiona e comprime la foto, restituendo un data URI da salvare nella ricetta. */
    fun encode(source: Bitmap): String {
        val longest = maxOf(source.width, source.height)
        val bitmap = if (longest > MAX_SIDE) {
            val scale = MAX_SIDE.toFloat() / longest
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else source

        var quality = 82
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            bytes = out.toByteArray()
            quality -= 10
        } while (bytes.size > MAX_BYTES && quality >= 30)

        return PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    /**
     * Decodifica i byte di una foto rispettando l'orientamento EXIF
     * (le foto del telefono sono spesso salvate "di lato" con un'etichetta che dice come girarle:
     * BitmapFactory la ignora, per questo alcune foto risultavano ruotate di 90°).
     */
    fun encode(bytes: ByteArray): String? {
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return encode(applyOrientation(decoded, orientation))
    }

    /** Gira una foto già salvata (data URI) di [degrees] gradi in senso orario. */
    fun rotate(dataUri: String, degrees: Int = 90): String? {
        if (!isEmbedded(dataUri)) return null
        val comma = dataUri.indexOf(',')
        if (comma < 0) return null
        val bytes = runCatching { Base64.decode(dataUri.substring(comma + 1), Base64.DEFAULT) }.getOrNull()
            ?: return null
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return encode(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true))
    }

    /** Applica a un bitmap l'orientamento letto dall'EXIF. */
    fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** Modello per Coil: i data URI diventano ByteBuffer, gli URL restano URL. */
    fun model(url: String): Any {
        if (!isEmbedded(url)) return url
        val comma = url.indexOf(',')
        if (comma < 0) return url
        return try {
            ByteBuffer.wrap(Base64.decode(url.substring(comma + 1), Base64.DEFAULT))
        } catch (e: IllegalArgumentException) {
            url
        }
    }
}
