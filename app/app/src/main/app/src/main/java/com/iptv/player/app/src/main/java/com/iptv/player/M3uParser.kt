package com.iptv.player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URL

data class Channel(
    val name: String,
    val group: String,
    val logoUrl: String?,
    val streamUrl: String
)

object M3uParser {
    private val groupRegex = Regex("""group-title="([^"]*)"""")
    private val logoRegex = Regex("""tvg-logo="([^"]*)"""")

    suspend fun parseFromUrl(m3uUrl: String): List<Channel> = withContext(Dispatchers.IO) {
        val channels = mutableListOf<Channel>()
        val connection = URL(m3uUrl).openConnection().apply {
            connectTimeout = 10000
            readTimeout = 15000
        }

        BufferedReader(InputStreamReader(connection.getInputStream())).use { reader ->
            var line: String?
            var currentName = ""
            var currentGroup = "Geral"
            var currentLogo: String? = null

            while (reader.readLine().also { line = it } != null) {
                val trimmed = line!!.trim()
                if (trimmed.startsWith("#EXTINF:")) {
                    currentName = trimmed.substringAfterLast(",").trim()
                    currentGroup = groupRegex.find(trimmed)?.groupValues?.get(1)
                        ?.takeIf { it.isNotBlank() } ?: "Geral"
                    currentLogo = logoRegex.find(trimmed)?.groupValues?.get(1)
                } else if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                    channels.add(Channel(currentName, currentGroup, currentLogo, trimmed))
                    currentName = ""
                    currentGroup = "Geral"
                    currentLogo = null
                }
            }
        }
        channels
    }
}
