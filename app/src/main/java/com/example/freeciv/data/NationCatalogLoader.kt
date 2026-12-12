package com.example.freeciv.data

import android.content.Context
import com.example.freeciv.model.NationLeaderInfo
import com.example.freeciv.net.FreecivStrings

data class CatalogNationInfo(
    val ruleName: String,
    val displayName: String,
    val plural: String,
    val styleName: String,
    val groups: List<String>,
    val isCore: Boolean,
    val leaders: List<NationLeaderInfo>
) {
    val primaryLeader: NationLeaderInfo?
        get() = leaders.firstOrNull()
}

object NationCatalogLoader {
    @Volatile
    private var cachedNations: List<CatalogNationInfo>? = null

    fun loadFromAssets(context: Context): List<CatalogNationInfo> {
        cachedNations?.let { return it }
        val parsed = runCatching {
            val nationListText = context.assets.open("freeciv-data/default/nationlist.ruleset")
                .bufferedReader()
                .use { it.readText() }
            val includes = parseIncludes(nationListText)
            includes.mapNotNull { relPath ->
                runCatching {
                    val assetPath = "freeciv-data/$relPath"
                    val content = context.assets.open(assetPath).bufferedReader().use { it.readText() }
                    parseNationRuleset(relPath, content)
                }.getOrNull()
            }.sortedBy { it.displayName }
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            cachedNations = parsed
        }
        return parsed
    }

    internal fun parseIncludes(nationListText: String): List<String> {
        val includes = mutableListOf<String>()
        val includeRegex = Regex("""^\*include\s+"([^"]+)"""")
        nationListText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith(";")) return@forEach
            val match = includeRegex.find(trimmed)
            if (match != null) {
                includes.add(match.groupValues[1])
            }
        }
        return includes
    }

    internal fun parseNationRuleset(relPath: String, content: String): CatalogNationInfo? {
        val ruleName = relPath.substringAfterLast('/').removeSuffix(".ruleset")
        val lines = content.lines()
        var displayName = ""
        var plural = ""
        var styleName = "European"
        val groups = mutableListOf<String>()
        var isPlayable = true
        val leaders = mutableListOf<NationLeaderInfo>()

        var inLeaders = false
        var leadersHeaderSkipped = false
        var readingGroups = false

        val quotedRegex = Regex(""""([^"]*)"""")

        for (rawLine in lines) {
            val noComment = stripTrailingComment(rawLine).trim()
            if (noComment.isEmpty()) continue

            if (inLeaders) {
                if (noComment.startsWith("}")) {
                    inLeaders = false
                    continue
                }
                val tokens = quotedRegex.findAll(noComment).map { it.groupValues[1] }.toList()
                if (!leadersHeaderSkipped && tokens.size >= 2 &&
                    tokens[0].equals("name", ignoreCase = true) &&
                    tokens[1].equals("sex", ignoreCase = true)
                ) {
                    leadersHeaderSkipped = true
                    continue
                }
                if (tokens.isNotEmpty()) {
                    val lname = FreecivStrings.stripIntlQualifier(tokens[0]).trim()
                    val isMale = tokens.getOrNull(1)?.equals("Female", ignoreCase = true) != true
                    if (lname.isNotEmpty()) {
                        leaders.add(NationLeaderInfo(name = lname, isMale = isMale))
                    }
                }
                continue
            }

            if (readingGroups) {
                groups.addAll(quotedRegex.findAll(noComment).map { FreecivStrings.stripIntlQualifier(it.groupValues[1]) })
                if (!noComment.endsWith(",") && !noComment.endsWith("\\")) {
                    readingGroups = false
                }
                continue
            }

            if (noComment.startsWith("leaders")) {
                if ("{" in noComment) {
                    inLeaders = true
                    leadersHeaderSkipped = false
                }
                continue
            }

            val eqIdx = noComment.indexOf('=')
            if (eqIdx <= 0) continue
            val key = noComment.substring(0, eqIdx).trim()
            val valuePart = noComment.substring(eqIdx + 1).trim()

            when (key) {
                "name" -> {
                    val raw = quotedRegex.find(valuePart)?.groupValues?.get(1) ?: continue
                    displayName = FreecivStrings.stripIntlQualifier(raw).trim()
                }
                "plural" -> {
                    val raw = quotedRegex.find(valuePart)?.groupValues?.get(1) ?: continue
                    plural = FreecivStrings.stripIntlQualifier(raw).trim()
                }
                "style" -> {
                    val raw = quotedRegex.find(valuePart)?.groupValues?.get(1) ?: continue
                    styleName = FreecivStrings.stripIntlQualifier(raw).trim()
                }
                "is_playable" -> {
                    isPlayable = !valuePart.equals("FALSE", ignoreCase = true)
                }
                "barbarian_type" -> {
                    if (!valuePart.equals("NOT_A_BARBARIAN", ignoreCase = true)) {
                        isPlayable = false
                    }
                }
                "groups" -> {
                    groups.addAll(quotedRegex.findAll(valuePart).map { FreecivStrings.stripIntlQualifier(it.groupValues[1]) })
                    if (valuePart.endsWith(",") || valuePart.endsWith("\\")) {
                        readingGroups = true
                    }
                }
            }
        }

        if (!isPlayable || groups.any { it.equals("Barbarian", ignoreCase = true) }) {
            return null
        }
        if (displayName.isBlank()) {
            displayName = ruleName.replaceFirstChar { it.uppercase() }
        }
        if (plural.isBlank()) {
            plural = displayName
        }

        val isCore = groups.any { it.equals("Core", ignoreCase = true) }
        val visibleGroups = groups.filterNot { it.equals("Core", ignoreCase = true) }

        return CatalogNationInfo(
            ruleName = displayName.lowercase(),
            displayName = displayName,
            plural = plural,
            styleName = styleName,
            groups = visibleGroups,
            isCore = isCore,
            leaders = leaders
        )
    }

    private fun stripTrailingComment(line: String): String {
        var inQuotes = false
        var escaped = false
        for (i in line.indices) {
            val ch = line[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            if (ch == '"') {
                inQuotes = !inQuotes
                continue
            }
            if (ch == ';' && !inQuotes) {
                return line.substring(0, i)
            }
        }
        return line
    }
}
