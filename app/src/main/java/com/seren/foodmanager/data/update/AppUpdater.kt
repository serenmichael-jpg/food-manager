package com.seren.foodmanager.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.seren.foodmanager.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class AvailableUpdate(
    val versionCode: Int,
    val versionName: String,
    val assetId: Long,
    val sizeBytes: Long,
    val notes: String
)

/**
 * Aggiornamenti dall'app: legge l'ultima release del repository GitHub (privato, con un token
 * in sola lettura iniettato in fase di build), scarica l'APK e apre la schermata di installazione.
 */
@Singleton
class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val isConfigured: Boolean get() = BuildConfig.UPDATE_TOKEN.isNotBlank()

    suspend fun checkForUpdate(): Result<AvailableUpdate?> = withContext(Dispatchers.IO) {
        runCatching {
            check(isConfigured) { "Aggiornamenti non configurati in questa versione" }
            val conn = open("$API/releases/latest", "application/vnd.github+json")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.getString("tag_name")                       // es. "v1.7"
            val code = tag.substringAfterLast('.').toIntOrNull() ?: return@runCatching null
            if (code <= BuildConfig.VERSION_CODE) return@runCatching null
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@runCatching null
            AvailableUpdate(
                versionCode = code,
                versionName = tag.removePrefix("v"),
                assetId = apk.getLong("id"),
                sizeBytes = apk.optLong("size"),
                notes = json.optString("body")
            )
        }
    }

    /** Scarica l'APK nella cache; [onProgress] riceve un valore 0..1. */
    suspend fun download(update: AvailableUpdate, onProgress: (Float) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                // GitHub risponde con un redirect a un link temporaneo: va seguito senza il token
                val first = open("$API/releases/assets/${update.assetId}", "application/octet-stream", follow = false)
                val conn = if (first.responseCode in 300..399) {
                    val location = first.getHeaderField("Location") ?: error("Download non disponibile")
                    first.disconnect()
                    (URL(location).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000; readTimeout = 60_000
                    }
                } else first
                if (conn.responseCode !in 200..299) error("Download fallito (${conn.responseCode})")

                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val file = File(dir, "FoodManager-${update.versionName}.apk")
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: update.sizeBytes
                conn.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                file
            }
        }

    /** Android chiede comunque una conferma: qui apriamo la schermata di installazione di sistema. */
    fun install(file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            // Prima volta: serve il permesso "Installa app sconosciute" per Food Manager
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun open(url: String, accept: String, follow: Boolean = true): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = follow
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Accept", accept)
            setRequestProperty("Authorization", "Bearer ${BuildConfig.UPDATE_TOKEN}")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }.also {
            if (follow && it.responseCode !in 200..299) error("GitHub ha risposto ${it.responseCode}")
        }

    private companion object {
        const val API = "https://api.github.com/repos/serenmichael-jpg/food-manager"
    }
}
