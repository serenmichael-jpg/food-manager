package com.seren.foodmanager.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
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

    fun encode(bytes: ByteArray): String? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { encode(it) }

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
