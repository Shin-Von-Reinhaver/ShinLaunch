package id.shinlaunch.platform

import id.shinlaunch.domain.SyncMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class DriveFile(val id: String, val modifiedMillis: Long)

/**
 * Klien REST Google Drive minimal untuk folder data aplikasi (appDataFolder): satu berkas backup JSON yang
 * hanya terlihat oleh ShinLaunch. Tidak ada backend milik kami; data tetap di akun Google pengguna.
 */
class DriveClient {
    private val fileName = "shinlaunch-backup.json"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun open(url: String, token: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = if (method == "PATCH") "POST" else method // HttpURLConnection tidak mengenal PATCH
            if (method == "PATCH") setRequestProperty("X-HTTP-Method-Override", "PATCH")
            setRequestProperty("Authorization", "Bearer $token")
            connectTimeout = 15_000
            readTimeout = 30_000
        }

    private fun read(c: HttpURLConnection): String {
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw IOException("Drive HTTP $code")
        return text
    }

    private fun parse(text: String): DriveFile {
        val o = Json.parseToJsonElement(text).jsonObject
        return DriveFile(o["id"]!!.jsonPrimitive.content, SyncMath.parseRfc3339(o["modifiedTime"]?.jsonPrimitive?.content))
    }

    suspend fun find(token: String): DriveFile? = withContext(Dispatchers.IO) {
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=1&orderBy=${enc("modifiedTime desc")}" +
            "&q=${enc("name='$fileName' and trashed=false")}&fields=${enc("files(id,modifiedTime)")}"
        val c = open(url, token)
        try {
            val files = Json.parseToJsonElement(read(c)).jsonObject["files"]?.jsonArray ?: return@withContext null
            files.firstOrNull()?.let { parse(it.toString()) }
        } finally { c.disconnect() }
    }

    suspend fun download(token: String, fileId: String): String = withContext(Dispatchers.IO) {
        val c = open("https://www.googleapis.com/drive/v3/files/$fileId?alt=media", token)
        try { read(c) } finally { c.disconnect() }
    }

    /** Membuat berkas baru (existingId null) atau menimpa isi berkas yang ada. */
    suspend fun upload(token: String, existingId: String?, content: String): DriveFile = withContext(Dispatchers.IO) {
        val fields = enc("id,modifiedTime")
        if (existingId == null) {
            val boundary = "shinlaunch" + System.nanoTime()
            val meta = """{"name":"$fileName","parents":["appDataFolder"]}"""
            val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n" +
                "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$content\r\n--$boundary--"
            val c = open("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=$fields", token, "POST")
            c.doOutput = true
            c.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            try {
                c.outputStream.use { it.write(body.toByteArray()) }
                parse(read(c))
            } finally { c.disconnect() }
        } else {
            val c = open("https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=media&fields=$fields", token, "PATCH")
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            try {
                c.outputStream.use { it.write(content.toByteArray()) }
                parse(read(c))
            } finally { c.disconnect() }
        }
    }
}
