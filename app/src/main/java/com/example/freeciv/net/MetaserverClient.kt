package com.example.freeciv.net

import com.example.freeciv.model.MetaserverEntry
import com.example.freeciv.model.ProtocolType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class MetaserverClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    /**
     * Queries the official Freeciv Metaserver (meta.freeciv.org) for active multiplayer games
     * compatible with standard Freeciv 3.2.x TCP and Freeciv-web servers.
     */
    suspend fun fetchPublicServers(): Result<List<MetaserverEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://meta.freeciv.org/metaserver.php")
                .header("User-Agent", "Freeciv3D-Android/3.2.7")
                .build()

            val body = http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Metaserver HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }

            parseMetaserverHtml(body)
        }
    }

    private fun parseMetaserverHtml(html: String): List<MetaserverEntry> {
        val entries = mutableListOf<MetaserverEntry>()
        val rowRegex = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val cellRegex = Regex("<td[^>]*>(.*?)</td>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val tagStrip = Regex("<[^>]+>")

        for (rowMatch in rowRegex.findAll(html)) {
            val cells = cellRegex.findAll(rowMatch.groupValues[1])
                .map { it.groupValues[1].replace(tagStrip, " ").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim() }
                .toList()
            if (cells.size >= 6) {
                val hostPort = cells[0]
                val parts = hostPort.split(":")
                val host = parts.getOrNull(0)?.trim().orEmpty()
                val port = parts.getOrNull(1)?.toIntOrNull() ?: 5556
                if (host.isBlank() || host.equals("Server", ignoreCase = true) || host.equals("Host", ignoreCase = true)) {
                    continue
                }
                val version = cells.getOrElse(1) { "" }
                val state = cells.getOrElse(3) { "" }
                val players = cells.getOrElse(4) { "" }
                val msg = cells.getOrElse(5) { "" }
                val isWeb = "web" in version.lowercase() || "web" in msg.lowercase() || port == 80 || port == 443 || port == 8000
                entries.add(
                    MetaserverEntry(
                        host = host,
                        port = port,
                        version = version.ifBlank { "3.2.x" },
                        state = state.ifBlank { "Pregame" },
                        players = players,
                        message = msg,
                        protocol = if (isWeb) ProtocolType.FREECIV_WEB_WS else ProtocolType.STANDARD_TCP_3_2
                    )
                )
            }
        }
        return entries
    }
}
