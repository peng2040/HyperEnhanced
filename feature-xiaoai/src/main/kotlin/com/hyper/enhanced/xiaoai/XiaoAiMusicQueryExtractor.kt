package com.hyper.enhanced.xiaoai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class MusicPlayRequest(
    val song: String = "",
    val artist: String = "",
    val album: String = "",
    val rawQuery: String = "",
    val requestedPackage: String = ""
) {
    fun hasSearchIntent(): Boolean =
        song.isNotBlank() || artist.isNotBlank() || album.isNotBlank() || rawQuery.isNotBlank()
}

object XiaoAiMusicQueryExtractor {

    private val jsonParser = Json { ignoreUnknownKeys = true }

    fun buildSearchQuery(request: MusicPlayRequest): String {
        val song = cleanSegment(request.song)
        val artist = cleanSegment(request.artist)
        val album = cleanSegment(request.album)
        val raw = cleanSegment(request.rawQuery)

        return when {
            song.isNotEmpty() && artist.isNotEmpty() -> {
                if (song.contains(artist, ignoreCase = true)) song else "$artist $song"
            }
            song.isNotEmpty() -> song
            artist.isNotEmpty() -> artist
            album.isNotEmpty() -> album
            else -> raw
        }
    }

    fun parseMusicPlayInstructionJson(instructionJson: String): MusicPlayRequest? {
        if (instructionJson.isBlank()) return null
        return runCatching {
            val root = jsonParser.parseToJsonElement(instructionJson).jsonObject
            val mediaType = root.optString("mediaType")
            if (!mediaType.equals("music", ignoreCase = true)) return null

            val pkg = root.optString("packageName").trim()
            val rawQuery = root.optString("query").trim()
            val items = runCatching { root["items"]?.jsonArray }.getOrNull()
            if (items == null || items.isEmpty()) {
                return MusicPlayRequest(
                    rawQuery = rawQuery,
                    requestedPackage = pkg
                )
            }
            val requestedIndex = runCatching { root["playIndex"]?.jsonPrimitive?.intOrNull }.getOrNull() ?: 0
            val index = if (requestedIndex in 0 until items.size) requestedIndex else 0
            val item = runCatching { items[index].jsonObject }.getOrNull()
                ?: runCatching { items[0].jsonObject }.getOrNull()
            if (item == null) {
                return MusicPlayRequest(
                    rawQuery = rawQuery,
                    requestedPackage = pkg
                )
            }
            val song = firstNonBlank(
                item.optString("audio_name"),
                item.optString("song"),
                item.optString("origin_song")
            )
            val artist = firstNonBlank(
                item.optString("artist_name"),
                item.optString("artist")
            )
            val album = firstNonBlank(
                item.optString("album_name"),
                item.optString("album")
            )
            MusicPlayRequest(
                song = song,
                artist = artist,
                album = album,
                rawQuery = rawQuery,
                requestedPackage = pkg
            )
        }.getOrNull()
    }

    private fun JsonObject.optString(key: String): String {
        return runCatching { this[key]?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")
    }

    fun shouldRedirectToCustomApp(
        requestedPkg: String?,
        defaultCustomPkg: String?,
        isRequestedPkgInstalled: Boolean,
        explicitCpSpecified: Boolean = false
    ): Boolean {
        if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(defaultCustomPkg)) return false
        val req = requestedPkg?.trim().orEmpty()
        if (req == defaultCustomPkg) return true
        if (req.isEmpty() || req == XiaoAiMusicSourcePolicy.SMART_PACKAGE) return true
        if (!isRequestedPkgInstalled) return true
        if (req in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES && !explicitCpSpecified) return true
        return false
    }

    private fun firstNonBlank(vararg values: String): String {
        for (value in values) {
            val trimmed = value.trim()
            if (trimmed.isNotEmpty() && !trimmed.equals("null", ignoreCase = true)) {
                return trimmed
            }
        }
        return ""
    }

    private fun cleanSegment(input: String): String {
        var s = input.trim()
        while (s.length >= 2) {
            val first = s.first()
            val last = s.last()
            val paired = (first == '"' && last == '"') ||
                (first == '\'' && last == '\'') ||
                (first == '“' && last == '”') ||
                (first == '《' && last == '》')
            if (paired) {
                s = s.substring(1, s.length - 1).trim()
            } else {
                break
            }
        }
        return s
    }
}
