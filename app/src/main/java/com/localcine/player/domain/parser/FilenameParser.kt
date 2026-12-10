package com.localcine.player.domain.parser

import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.ParsedFilename

/**
 * Pure Kotlin filename & folder heuristic parser for local movies and TV episodes.
 *
 * Examples:
 * - `Severance.S02E03.1080p.WEB-DL.mkv` -> title="Severance", TV S02E03, quality="1080p", source="WEB-DL"
 * - `Blade.Runner.2049.2017.2160p.UHD.BluRay.x265-SPARKS.mkv` -> title="Blade Runner 2049", year=2017, quality="2160p"
 * - `1917.2019.1080p.BluRay.mkv` -> title="1917", year=2019
 */
object FilenameParser {

    private val videoExtensionsRegex = Regex("""\.(mkv|mp4|avi|mov|wmv|flv|webm|m4v|ts|m2ts)$""", RegexOption.IGNORE_CASE)

    // TV episode patterns ordered from highest confidence to lowest
    private val sxxExxMultiRegex = Regex(
        """^(.*?)[.\s_-]+[Ss](\d{1,2})[.\s_-]*[Ee](\d{1,3})(?:[-Ee]+(\d{1,3}))?(.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val nxnnRegex = Regex(
        """^(.*?)[.\s_-]+(\d{1,2})[xX](\d{1,3})(.*)$"""
    )
    private val verboseSeasonEpisodeRegex = Regex(
        """^(.*?)[.\s_-]+Season[.\s_-]*(\d{1,2})[.\s_-]+Episode[.\s_-]*(\d{1,3})(.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val folderSeasonEpisodeRegex = Regex(
        """^[Ss]eason[.\s_-]*(\d{1,2})$""",
        RegexOption.IGNORE_CASE
    )

    private val qualityRegex = Regex("""\b(2160p|4K|UHD|1080p|720p|480p|576p)\b""", RegexOption.IGNORE_CASE)
    private val sourceRegex = Regex(
        """\b(WEB[-.\s]?DL|WEB[-.\s]?Rip|BluRay|BDRip|BRRip|DVDRip|HDTV|REMUX|CAMRip|TS)\b""",
        RegexOption.IGNORE_CASE
    )
    private val videoCodecRegex = Regex(
        """\b([xh]\.?265|HEVC|[xh]\.?264|AVC|AV1|VP9|XviD|10bit|HDR10\+?|DV|Dolby[.\s]?Vision)\b""",
        RegexOption.IGNORE_CASE
    )
    private val audioCodecRegex = Regex(
        """\b(TrueHD|Atmos|DTS[-.\s]?HD(?:[.\s]?MA)?|DTS|EAC3|DDP?5\.1|AC3|AAC|FLAC|Opus)\b""",
        RegexOption.IGNORE_CASE
    )
    private val releaseGroupRegex = Regex("""-([A-Za-z0-9]{2,15})$""")
    private val yearTokenRegex = Regex("""[\(\[\.\s_-]((19|20)\d{2})(?=[\)\]\.\s_-]|$)""")

    private val noiseTokensRegex = Regex(
        """\b(PROPER|REPACK|EXTENDED|UNRATED|DIRECTORS\.?CUT|THEATRICAL|INTERNAL|MULTI|DUAL|SUBBED|DUBBED|HDR|SDR|IMAX|AAC\d\.\d|DDP?\d\.\d)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(fileName: String, parentFolderName: String? = null): ParsedFilename {
        val baseName = fileName.trim().replace(videoExtensionsRegex, "")
        val quality = qualityRegex.find(baseName)?.value?.uppercase()
        val source = sourceRegex.find(baseName)?.value?.let(::normalizeSourceTag)
        val videoCodec = videoCodecRegex.find(baseName)?.value?.uppercase()
        val audioCodec = audioCodecRegex.find(baseName)?.value?.uppercase()
        val releaseGroup = extractReleaseGroup(baseName)

        // 1. Check S02E03 / S01E01E02
        sxxExxMultiRegex.matchEntire(baseName)?.let { match ->
            val rawTitle = match.groupValues[1]
            val season = match.groupValues[2].toIntOrNull()
            val episode = match.groupValues[3].toIntOrNull()
            val endEp = match.groupValues[4].toIntOrNull()
            val (cleanTitle, year) = cleanTitleAndTrailingYear(rawTitle)
            return ParsedFilename(
                originalFilename = fileName,
                title = cleanTitle.ifBlank { fallbackTitleFromParent(parentFolderName, baseName) },
                year = year,
                mediaType = MediaType.EPISODE,
                season = season,
                episode = episode,
                endEpisode = endEp,
                quality = quality,
                source = source,
                videoCodec = videoCodec,
                audioCodec = audioCodec,
                releaseGroup = releaseGroup
            )
        }

        // 2. Check 2x03
        nxnnRegex.matchEntire(baseName)?.let { match ->
            val rawTitle = match.groupValues[1]
            val season = match.groupValues[2].toIntOrNull()
            val episode = match.groupValues[3].toIntOrNull()
            val (cleanTitle, year) = cleanTitleAndTrailingYear(rawTitle)
            return ParsedFilename(
                originalFilename = fileName,
                title = cleanTitle.ifBlank { fallbackTitleFromParent(parentFolderName, baseName) },
                year = year,
                mediaType = MediaType.EPISODE,
                season = season,
                episode = episode,
                quality = quality,
                source = source,
                videoCodec = videoCodec,
                audioCodec = audioCodec,
                releaseGroup = releaseGroup
            )
        }

        // 3. Check "Season 2 Episode 3"
        verboseSeasonEpisodeRegex.matchEntire(baseName)?.let { match ->
            val rawTitle = match.groupValues[1]
            val season = match.groupValues[2].toIntOrNull()
            val episode = match.groupValues[3].toIntOrNull()
            val (cleanTitle, year) = cleanTitleAndTrailingYear(rawTitle)
            return ParsedFilename(
                originalFilename = fileName,
                title = cleanTitle.ifBlank { fallbackTitleFromParent(parentFolderName, baseName) },
                year = year,
                mediaType = MediaType.EPISODE,
                season = season,
                episode = episode,
                quality = quality,
                source = source,
                videoCodec = videoCodec,
                audioCodec = audioCodec,
                releaseGroup = releaseGroup
            )
        }

        // 4. Folder heuristic: e.g. parent folder is "Season 02" and filename is "E03 - Title" or "03 - Title"
        val folderSeason = parentFolderName?.let { folderSeasonEpisodeRegex.matchEntire(it.trim()) }?.groupValues?.get(1)?.toIntOrNull()
        if (folderSeason != null) {
            val epOnly = Regex("""^[Ee]?(\d{1,3})[.\s_-]+(.*)$""").matchEntire(baseName)
            if (epOnly != null) {
                val epNum = epOnly.groupValues[1].toIntOrNull()
                return ParsedFilename(
                    originalFilename = fileName,
                    title = cleanTitle(epOnly.groupValues[2]).ifBlank { "Episode ${epNum ?: 1}" },
                    mediaType = MediaType.EPISODE,
                    season = folderSeason,
                    episode = epNum,
                    quality = quality,
                    source = source,
                    videoCodec = videoCodec,
                    audioCodec = audioCodec,
                    releaseGroup = releaseGroup
                )
            }
        }

        // 5. Movie parsing: locate release year carefully so titles like "1917" or "Blade Runner 2049" keep their title digits
        val (movieTitle, movieYear) = parseMovieTitleAndYear(baseName)
        return ParsedFilename(
            originalFilename = fileName,
            title = movieTitle,
            year = movieYear,
            mediaType = MediaType.MOVIE,
            quality = quality,
            source = source,
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            releaseGroup = releaseGroup
        )
    }

    private fun parseMovieTitleAndYear(baseName: String): Pair<String, Int?> {
        // Cut off technical tags first so codecs/resolutions don't interfere
        val earliestTechIndex = listOfNotNull(
            qualityRegex.find(baseName)?.range?.first,
            sourceRegex.find(baseName)?.range?.first,
            videoCodecRegex.find(baseName)?.range?.first,
            audioCodecRegex.find(baseName)?.range?.first,
            noiseTokensRegex.find(baseName)?.range?.first
        ).minOrNull() ?: baseName.length

        val head = baseName.substring(0, earliestTechIndex).trimEnd('.', ' ', '_', '-')

        // Look for year matches in head; prefer parenthesized/bracketed year or the last valid year token
        // that does NOT start at index 0 (e.g. "1917 (2019)" -> 2019, "1917.2019" -> 2019, "2001 A Space Odyssey 1968" -> 1968).
        val parenYear = Regex("""[\(\[]((19|20)\d{2})[\)\]]""").findAll(head).lastOrNull()
        if (parenYear != null) {
            val year = parenYear.groupValues[1].toIntOrNull()
            val titlePart = head.substring(0, parenYear.range.first)
            val cleaned = cleanTitle(titlePart)
            if (cleaned.isNotBlank()) return cleaned to year
        }

        val yearMatches = yearTokenRegex.findAll(head).toList()
        val chosenYearMatch = yearMatches.lastOrNull { match ->
            val y = match.groupValues[1].toIntOrNull() ?: return@lastOrNull false
            // Year must be plausible release year (1900..2035) and there must be non-empty title before it
            y in 1900..2035 && head.substring(0, match.range.first).isNotBlank()
        }

        return if (chosenYearMatch != null) {
            val year = chosenYearMatch.groupValues[1].toIntOrNull()
            val titlePart = head.substring(0, chosenYearMatch.range.first)
            val cleaned = cleanTitle(titlePart)
            if (cleaned.isNotBlank()) cleaned to year else cleanTitle(head) to null
        } else {
            cleanTitle(head).ifBlank { cleanTitle(baseName) } to null
        }
    }

    private fun cleanTitleAndTrailingYear(raw: String): Pair<String, Int?> {
        val parenYear = Regex("""[\(\[]((19|20)\d{2})[\)\]]""").find(raw)
        if (parenYear != null) {
            val year = parenYear.groupValues[1].toIntOrNull()
            val titlePart = raw.replace(parenYear.value, " ")
            return cleanTitle(titlePart) to year
        }
        val trailingYear = Regex("""[.\s_-]((19|20)\d{2})$""").find(raw.trimEnd('.', ' ', '_', '-'))
        return if (trailingYear != null && trailingYear.range.first > 0) {
            cleanTitle(raw.substring(0, trailingYear.range.first)) to trailingYear.groupValues[1].toIntOrNull()
        } else {
            cleanTitle(raw) to null
        }
    }

    private fun cleanTitle(raw: String): String {
        return raw
            .replace(Regex("""[\[\(][^\]\)]*[\]\)]"""), " ")
            .replace('.', ' ')
            .replace('_', ' ')
            .replace(Regex("""\s*-\s*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun extractReleaseGroup(baseName: String): String? {
        val cleaned = baseName.trim()
        val match = releaseGroupRegex.find(cleaned) ?: return null
        val group = match.groupValues[1]
        // Avoid misidentifying codecs/sources like WEB-DL as a release group
        if (group.equals("DL", ignoreCase = true) ||
            group.equals("Rip", ignoreCase = true) ||
            group.equals("MA", ignoreCase = true) ||
            group.equals("HD", ignoreCase = true)
        ) {
            return null
        }
        return group
    }

    private fun normalizeSourceTag(raw: String): String {
        val upper = raw.uppercase().replace('.', '-').replace(' ', '-')
        return when {
            upper.contains("WEB-DL") || upper == "WEBDL" -> "WEB-DL"
            upper.contains("WEBRIP") || upper.contains("WEB-RIP") -> "WEBRip"
            upper.contains("BLURAY") -> "BluRay"
            upper.contains("REMUX") -> "REMUX"
            else -> raw
        }
    }

    private fun fallbackTitleFromParent(parentFolderName: String?, baseName: String): String {
        return parentFolderName?.let(::cleanTitle)?.takeIf { it.isNotBlank() } ?: cleanTitle(baseName)
    }
}
