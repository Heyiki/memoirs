package com.heyiki.memoirs.app.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal sealed interface UpdateResult {
    data object UpToDate : UpdateResult
    data object Unavailable : UpdateResult
    data class Available(val version: String, val notes: String, val releaseUrl: String) : UpdateResult
}

internal class UpdateChecker(private val read: (String) -> String? = ::readGithubText) {
    private val json = Json { ignoreUnknownKeys = true }

    // Call on an I/O dispatcher.
    fun check(packageName: String, installedVersionCode: Int): UpdateResult {
        val response = read("https://api.github.com/repos/$REPOSITORY/releases/latest")
            ?: return UpdateResult.Unavailable
        val release = json.decodeFromString<Release>(response)
        val tag = release.tag
        if (release.draft || release.prerelease || !tag.matches(Regex("v[0-9A-Za-z][0-9A-Za-z.+_-]{0,79}"))) {
            return UpdateResult.Unavailable
        }
        val files = release.assets.filter { it.state == "uploaded" }.map { it.name }
        if ("update.json" !in files || files.none { it.endsWith(".apk") }) return UpdateResult.Unavailable

        val manifest = read("$PROJECT_URL/releases/download/$tag/update.json") ?: return UpdateResult.Unavailable
        val update = json.decodeFromString<UpdateManifest>(manifest)
        if (update.applicationId != packageName || update.versionCode <= 0 || tag != "v${update.versionName}") {
            return UpdateResult.Unavailable
        }
        if (update.versionCode <= installedVersionCode) return UpdateResult.UpToDate
        return UpdateResult.Available(update.versionName, release.body.orEmpty().trim(), "$PROJECT_URL/releases/tag/$tag")
    }

    @Serializable
    private data class Release(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean,
        val prerelease: Boolean,
        val body: String? = null,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private data class Asset(val name: String, val state: String)

    @Serializable
    private data class UpdateManifest(val applicationId: String, val versionCode: Int, val versionName: String)

    private companion object {
        const val REPOSITORY = "Heyiki/memoirs"
        const val PROJECT_URL = "https://github.com/$REPOSITORY"
    }
}

private fun readGithubText(address: String): String? {
    val connection = URL(address).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        if (address.startsWith("https://api.github.com/")) {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        when (val status = connection.responseCode) {
            404 -> return null
            200 -> Unit
            else -> throw IOException("Release request failed ($status)")
        }
        return connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val buffer = CharArray(4096)
            val text = StringBuilder()
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                if (text.length + count > 256 * 1024) throw IOException("Release response too large")
                text.append(buffer, 0, count)
            }
            text.toString()
        }
    } finally {
        connection.disconnect()
    }
}
