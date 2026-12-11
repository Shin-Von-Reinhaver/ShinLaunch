package id.shinlaunch.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Foto profil: pilihan pengguna (galeri) atau foto akun Google. Disimpan hanya di penyimpanan privat aplikasi. */
class ProfileRepository(private val context: Context) {
    private val custom = File(context.filesDir, "avatar_custom.jpg")
    private val google = File(context.filesDir, "avatar_google.jpg")
    private val size = 384

    fun hasCustom() = custom.exists()
    fun hasGoogle() = google.exists()

    /** Foto kustom diutamakan; bila tidak ada, foto Google; bila tidak ada, null (UI menampilkan inisial). */
    suspend fun load(): ImageBitmap? = withContext(Dispatchers.IO) {
        val f = when { custom.exists() -> custom; google.exists() -> google; else -> return@withContext null }
        runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
    }

    suspend fun saveCustom(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decodeSquare(uri) ?: return@runCatching false
            writeJpeg(bmp, custom)
            true
        }.getOrDefault(false)
    }

    fun clearCustom() { custom.delete() }
    fun clearGoogle() { google.delete() }

    /** Mengunduh foto akun (https saja, maks 2 MB). Dipanggil hanya setelah pengguna login. */
    suspend fun downloadGoogle(url: String): Boolean = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext false
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            try {
                if (c.responseCode != 200) return@runCatching false
                val bytes = c.inputStream.use { it.readNBytesLimited(2_000_000) } ?: return@runCatching false
                val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching false
                writeJpeg(centerCrop(raw), google)
                true
            } finally { c.disconnect() }
        }.getOrDefault(false)
    }

    private fun java.io.InputStream.readNBytesLimited(max: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > max) return null
        }
        return out.toByteArray()
    }

    private fun decodeSquare(uri: Uri): Bitmap? {
        val raw: Bitmap? = if (Build.VERSION.SDK_INT >= 28) {
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > size * 2) decoder.setTargetSampleSize(longest / (size * 2))
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sample = (maxOf(bounds.outWidth, bounds.outHeight) / (size * 2)).coerceAtLeast(1)
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }
        return raw?.let { centerCrop(it) }
    }

    private fun centerCrop(src: Bitmap): Bitmap {
        val s = minOf(src.width, src.height)
        val x = (src.width - s) / 2
        val y = (src.height - s) / 2
        val square = Bitmap.createBitmap(src, x, y, s, s)
        return if (s == size) square else Bitmap.createScaledBitmap(square, size, size, true)
    }

    private fun writeJpeg(bmp: Bitmap, f: File) {
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }
}
