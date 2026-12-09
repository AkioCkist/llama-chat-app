package com.llmandroid.chat

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class HfInfo(val likes: Int, val downloads: Long, val lastModified: String)

data class DownloadState(val status: Int, val soFar: Long, val total: Long, val reason: Int)

/**
 * Model files live in the app's external files dir, so they can also be pushed with adb:
 *   adb push model.gguf /sdcard/Android/data/com.llmandroid.chat/files/models/
 */
class ModelStore(private val context: Context) {
    val rootDir: File = context.getExternalFilesDir(null) ?: context.filesDir
    val modelsDir: File = File(rootDir, "models").apply { mkdirs() }

    private val dm = context.getSystemService(DownloadManager::class.java)
    private val downloads = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    private val prompts = context.getSharedPreferences("prompts", Context.MODE_PRIVATE)

    /** All complete .gguf files (in models/ and directly in files/). */
    fun localFiles(): List<File> =
        listOfNotNull(modelsDir.listFiles(), rootDir.listFiles())
            .flatMap { it.asList() }
            .filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }
            .distinctBy { it.name }
            .sortedBy { it.name.lowercase() }

    // ---------- Downloads (system DownloadManager: keeps going when the app is closed) ----------

    fun startDownload(m: CatalogModel): Long {
        partFile(m.file).delete()
        val request = DownloadManager.Request(m.url.toUri())
            .setTitle("${m.title} · ${m.quant}")
            .setDescription(m.file)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, "models", "${m.file}.part")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        val id = dm.enqueue(request)
        downloads.edit { putLong(m.file, id) }
        return id
    }

    /** file name -> DownloadManager id of downloads started by this app and not yet finalised */
    fun pendingDownloads(): Map<String, Long> =
        downloads.all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()

    fun query(id: Long): DownloadState? =
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) null else DownloadState(
                status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                soFar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
            )
        }

    /** Rename the finished `.part` file to its real name. */
    fun finishDownload(fileName: String): Boolean {
        downloads.edit { remove(fileName) }
        val part = partFile(fileName)
        val dst = File(modelsDir, fileName)
        return part.exists() && (part.renameTo(dst) || runCatching {
            part.copyTo(dst, overwrite = true); part.delete()
        }.isSuccess)
    }

    fun cancelDownload(fileName: String) {
        downloads.getLong(fileName, -1L).takeIf { it >= 0 }?.let { dm.remove(it) }
        downloads.edit { remove(fileName) }
        partFile(fileName).delete()
    }

    private fun partFile(fileName: String) = File(modelsDir, "$fileName.part")

    // ---------- Import from the system file picker ----------

    suspend fun import(uri: Uri, onProgress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = "model.gguf"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { if (it.moveToFirst()) { name = it.getString(0) ?: name; size = it.getLong(1) } }
        if (!name.endsWith(".gguf", ignoreCase = true)) throw IOException("Chỉ nhận tệp .gguf")

        val dst = File(modelsDir, name)
        val tmp = File(modelsDir, "$name.import")
        try {
            resolver.openInputStream(uri)?.use { input ->
                val magic = ByteArray(4)
                if (input.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "GGUF") {
                    throw IOException("Tệp không phải định dạng GGUF")
                }
                tmp.outputStream().buffered(1 shl 20).use { out ->
                    out.write(magic)
                    val buf = ByteArray(1 shl 20)
                    var copied = 4L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        copied += n
                        onProgress(copied, size)
                    }
                }
            } ?: throw IOException("Không mở được tệp")
            if (!tmp.renameTo(dst)) throw IOException("Không lưu được tệp")
            dst
        } finally {
            tmp.delete()
        }
    }

    // ---------- Hugging Face repo info (likes, downloads, date) ----------

    suspend fun fetchHfInfo(repo: String): HfInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("https://huggingface.co/api/models/$repo").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            try {
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                HfInfo(json.optInt("likes"), json.optLong("downloads"), json.optString("lastModified"))
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    // ---------- Recently used custom system prompts ----------

    fun recentPrompts(): List<String> = runCatching {
        val arr = JSONArray(prompts.getString("recent", "[]"))
        List(arr.length()) { arr.getString(it) }
    }.getOrDefault(emptyList())

    fun rememberPrompt(text: String) {
        val list = (listOf(text) + recentPrompts().filter { it != text }).take(10)
        prompts.edit { putString("recent", JSONArray(list).toString()) }
    }
}
