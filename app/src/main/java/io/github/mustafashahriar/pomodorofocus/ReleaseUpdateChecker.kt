package io.github.mustafashahriar.pomodorofocus

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal sealed interface ReleaseUpdateStatus {
    object Idle : ReleaseUpdateStatus
    object Checking : ReleaseUpdateStatus
    data class Available(val version: String) : ReleaseUpdateStatus
    data class Current(val version: String) : ReleaseUpdateStatus
    data class Failed(val message: String) : ReleaseUpdateStatus
}

internal object ReleaseUpdateChecker {
    private const val RELEASE_API_URL =
        "https://api.github.com/repos/mustafa-shahriar/focus-native/releases/latest"

    fun check(installedVersion: String): ReleaseUpdateStatus {
        val connection = URL(RELEASE_API_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "FocusNative-Android")

        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                return ReleaseUpdateStatus.Failed("GitHub returned HTTP $responseCode.")
            }

            val tag = connection.inputStream.bufferedReader().use {
                JSONObject(it.readText()).optString("tag_name", "")
            }
            val latestVersion = tag.removePrefix("v")
            val comparison = compareVersions(latestVersion, installedVersion)
                ?: return ReleaseUpdateStatus.Failed("GitHub returned an invalid release version.")

            return if (comparison > 0) {
                ReleaseUpdateStatus.Available(latestVersion)
            } else {
                ReleaseUpdateStatus.Current(installedVersion)
            }
        } catch (_: IOException) {
            return ReleaseUpdateStatus.Failed("Could not reach GitHub. Check your connection and try again.")
        } catch (_: JSONException) {
            return ReleaseUpdateStatus.Failed("GitHub returned an invalid release response.")
        } finally {
            connection.disconnect()
        }
    }

    private fun compareVersions(first: String, second: String): Int? {
        val firstParts = parseVersion(first) ?: return null
        val secondParts = parseVersion(second) ?: return null
        val partCount = maxOf(firstParts.size, secondParts.size)

        for (index in 0 until partCount) {
            val comparison = firstParts.getOrElse(index) { 0 }
                .compareTo(secondParts.getOrElse(index) { 0 })
            if (comparison != 0) return comparison
        }
        return 0
    }

    private fun parseVersion(version: String): List<Int>? {
        val parts = version.split(".")
        if (parts.isEmpty() || parts.any { part -> part.isEmpty() || part.any { it !in '0'..'9' } }) {
            return null
        }
        return parts.map { it.toIntOrNull() ?: return null }
    }
}
