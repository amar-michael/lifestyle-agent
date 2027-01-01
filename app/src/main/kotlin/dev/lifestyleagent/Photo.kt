package dev.lifestyleagent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_SIDE = 1600

internal object Photo {
    private fun file(context: Context) = File(context.cacheDir, "photos/label.jpg")

    /** Where the camera app puts the next photo. */
    fun target(context: Context): Uri {
        file(context).parentFile?.mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.photos", file(context))
    }

    fun clear(context: Context) { file(context).delete() }

    /** Smaller copy for sending. Encoding again also drops hidden details such as the location. */
    suspend fun read(context: Context, photo: Uri): ByteArray = withContext(Dispatchers.IO) {
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, photo)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val side = maxOf(info.size.width, info.size.height)
                if (side > MAX_SIDE) {
                    d.setTargetSize(maxOf(1, info.size.width * MAX_SIDE / side), maxOf(1, info.size.height * MAX_SIDE / side))
                }
            }
            ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        } catch (e: IOException) {
            throw ModelException("לא הצלחתי לקרוא את התמונה.")
        }
    }
}
