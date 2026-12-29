package com.hyper.enhanced.xiaoai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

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

    private val OFFICIAL_CP_ALIASES: Set<String> = setOf(
        "miui",
        "xiaomi",
        "xiaomi_music",
        "qqlite",
        "xiaowei",
        "qq",
        "qq_music",
        "qqmusic",
        "wangyiyun",
        "netease",
        "netease_music",
        "kugou",
        "kugou_music",
        "kuwo",
        "kuwo_music"
    )

    private val NEUTRAL_CP_VALUES: Set<String> = setOf(
        "smart",
        "intelligent_select",
        "auto",
        "default",
        "none",
        "null"
    )

    private val GENERIC_PLAY_PHRASES: Set<String> = setOf(
        "放首歌",
        "放一首歌",
        "放点歌",
        "放点音乐",
        "播放音乐",
        "放音乐",
        "听歌",
        "听音乐",
        "听首歌",
        "随便放首歌",
        "随便放点歌",
        "随便放点音乐",
        "随便听听",
        "随便放一首歌",
        "来首歌",
        "来一首歌",
        "来点音乐",
        "继续播放",
        "播放歌曲",
        "play music",
        "play some music",
        "play a song"
    )

    fun isExplicitOtherCpSpecified(
        specifiedCp: String?,
        defaultCustomPkg: String?,
        defaultCustomLabel: String? = null
    ): Boolean {
        val raw = cleanSegment(specifiedCp.orEmpty())
        if (raw.isEmpty()) return false
        val lower = raw.lowercase()
        if (lower in NEUTRAL_CP_VALUES) return false
        if (!defaultCustomPkg.isNullOrBlank() && raw.equals(defaultCustomPkg.trim(), ignoreCase = true)) {
            return false
        }
        if (!defaultCustomLabel.isNullOrBlank() && raw.equals(defaultCustomLabel.trim(), ignoreCase = true)) {
            return false
        }
        if (lower in OFFICIAL_CP_ALIASES) return true
        if (raw in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES) return true
        if (raw.contains('.')) return true
        return false
    }

    fun ensurePlayInstructionInSearchResponse(
        responseJson: String?,
        defaultCustomPkg: String,
        fallbackRequest: MusicPlayRequest?
    ): String? {
        if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(defaultCustomPkg)) return responseJson
        if (fallbackRequest == null || !fallbackRequest.hasSearchIntent()) return responseJson
        val rootMap = LinkedHashMap<String, JsonElement>()
        if (!responseJson.isNullOrBlank()) {
            val parsedObj = runCatching { jsonParser.parseToJsonElement(responseJson).jsonObject }.getOrNull()
            if (parsedObj != null) {
                val existing = parsedObj["playInstruction"]
                if (existing is JsonObject && existing.isNotEmpty()) {
                    return responseJson
                }
                rootMap.putAll(parsedObj)
            }
        }
        if (!rootMap.containsKey("mediaType")) {
            rootMap["mediaType"] = jsonParser.parseToJsonElement("\"music\"")
        }
        val query = buildSearchQuery(fallbackRequest)
        val songName = fallbackRequest.song.ifBlank { query }
        val playInstruction = buildJsonObject {
            put("version", "1.0")
            put("action", "play_list")
            put("mediaType", "music")
            put("packageName", defaultCustomPkg)
            put("playIndex", 0)
            put("query", query)
            put("items", buildJsonArray {
                add(buildJsonObject {
                    put("song_id", "he_local_0")
                    put("audio_name", songName)
                    put("artist_name", fallbackRequest.artist)
                    put("album_name", fallbackRequest.album)
                })
            })
        }
        rootMap["playInstruction"] = playInstruction
        return JsonObject(rootMap).toString()
    }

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
            raw.lowercase() in GENERIC_PLAY_PHRASES -> ""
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
