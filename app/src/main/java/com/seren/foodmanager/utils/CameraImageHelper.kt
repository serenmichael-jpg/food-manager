package com.seren.foodmanager.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CameraImageHelper {

    fun createImageUri(context: Context): Uri {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val imageFileName = "JPEG_${timeStamp}_"
        val storageDir = File(context.cacheDir, "images")
        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }
        val imageFile = File.createTempFile(
            imageFileName, /* prefix */
            ".jpg", /* suffix */
            storageDir /* directory */
        )
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
    }

    fun getBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return try {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
            } else {
                // Prima di Android 9 il decoder ignora l'orientamento EXIF: lo applichiamo a mano.
                @Suppress("DEPRECATION")
                val raw = MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                val orientation = runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                    }
                }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
                RecipeImage.applyOrientation(raw, orientation)
            }
            // Scale bitmap natively if it's too large to avoid OOM or API bounds
            scaleDownBitmap(bitmap)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun scaleDownBitmap(bitmap: Bitmap): Bitmap {
        val maxDimension = 1500f
        val maxBox = Math.max(bitmap.width, bitmap.height)
        if (maxBox <= maxDimension) return bitmap

        val scale = maxDimension / maxBox
        val width = Math.round(bitmap.width * scale)
        val height = Math.round(bitmap.height * scale)

        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
}
