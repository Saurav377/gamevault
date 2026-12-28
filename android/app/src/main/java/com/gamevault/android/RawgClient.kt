package com.gamevault.android

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RawgGame(
    val id: Int,
    val name: String,
    val image: String?,
    val released: String?,
    val metacritic: Int?,
    val publicRating: Double?,
    val description: String?,
    val genres: String,
    val developers: String,
    val publishers: String
) {
    fun toEntity() = GameEntity(rawgId = id, name = name, posterUrl = image, released = released,
        metacritic = metacritic, publicRating = publicRating, description = description, genres = genres,
        developers = developers, publishers = publishers)
}

class RawgClient(private val apiKey: String) {
    suspend fun trending(): List<RawgGame> = request("games?ordering=-added&page_size=12")
    suspend fun search(query: String): List<RawgGame> = request(
        "games?search=${URLEncoder.encode(query, "UTF-8")}&page_size=12"
    )

    suspend fun details(id: Int): RawgGame = withContext(Dispatchers.IO) {
        val json = getJson("games/$id?key=${URLEncoder.encode(apiKey, "UTF-8")}")
        parse(json)
    }

    private suspend fun request(path: String): List<RawgGame> = withContext(Dispatchers.IO) {
        val response = getJson("$path&key=${URLEncoder.encode(apiKey, "UTF-8")}")
        val results = response.optJSONArray("results") ?: return@withContext emptyList()
        (0 until results.length()).map { index -> parse(results.getJSONObject(index)) }
    }

    private fun getJson(path: String): JSONObject {
        require(apiKey.isNotBlank()) { "Set RAWG_API_KEY in android/local.properties before using Discover." }
        val connection = URL("https://api.rawg.io/api/$path")
            .openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 12000
        connection.setRequestProperty("Accept", "application/json")
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (status !in 200..299) error("RAWG request failed ($status). Check the API key and connection.")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(json: JSONObject): RawgGame {
        val genresJson = json.optJSONArray("genres")
        fun names(key: String): String {
            val items = json.optJSONArray(key)
            return (0 until (items?.length() ?: 0)).mapNotNull {
                items?.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank)
            }.joinToString(", ")
        }
        val genres = (0 until (genresJson?.length() ?: 0)).mapNotNull {
            genresJson?.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank)
        }.joinToString(", ")
        val metacritic = json.opt("metacritic")?.let { if (it == JSONObject.NULL) null else (it as? Number)?.toInt() }
        val publicRating = json.opt("rating")?.let { if (it == JSONObject.NULL) null else (it as? Number)?.toDouble() }
        return RawgGame(json.optInt("id"), json.optString("name"), json.optString("background_image").ifBlank { null },
            json.optString("released").ifBlank { null }, metacritic, publicRating,
            json.optString("description_raw").ifBlank { null }, genres,
            names("developers"), names("publishers"))
    }
}
