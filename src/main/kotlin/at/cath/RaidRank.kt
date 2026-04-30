package at.cath

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.util.*
import java.util.concurrent.TimeUnit

data class Raid(
    val name: String,
    val reqName: String,
    val iconUrl: String,
    var currentPosition: Int = -1,
)

private val raids = mutableListOf(
    Raid(
        name = "The Canyon Colossus",
        reqName = "colossus",
        iconUrl = "https://static.wikia.nocookie.net/wynncraft_gamepedia_en/images/2/2d/TheCanyonColossusIcon.png"
    ),
    Raid(
        name = "The Nameless Anomaly",
        reqName = "nameless",
        iconUrl = "https://static.wikia.nocookie.net/wynncraft_gamepedia_en/images/9/92/TheNamelessAnomalyIcon.png"
    ),
    Raid(
        name = "Orphion's Nexus of Light",
        reqName = "orphion",
        iconUrl = "https://static.wikia.nocookie.net/wynncraft_gamepedia_en/images/6/63/Orphion%27sNexusofLightIcon.png"
    ),
    Raid(
        name = "Nest of the Grootslangs",
        reqName = "grootslang",
        iconUrl = "https://static.wikia.nocookie.net/wynncraft_gamepedia_en/images/5/52/NestoftheGrootslangsIcon.png"
    ),
    Raid(
        name = "The Wartorn Palace",
        reqName = "fruma",
        iconUrl = "https://wynncraft.wiki.gg/images/TheWartornPalaceIcon.png"
    )
)

const val URL_FORMAT = "https://api.wynncraft.com/v3/leaderboards/{}SrGuilds?resultLimit=50"

fun main() {
    val webhookUrl =
        System.getenv("DISCORD_WEBHOOK_URL") ?: throw IllegalArgumentException("DISCORD_WEBHOOK_URL is required")
    val guildName = System.getenv("GUILD_NAME")
        ?: throw IllegalArgumentException("GUILD_NAME is required")

    Timer().schedule(object : TimerTask() {
        override fun run() {
            val client = HttpClient.newBuilder().build()

            raids.forEach { raid ->
                val url = URL_FORMAT.replace("{}", raid.reqName)
                val request = HttpRequest.newBuilder()
                    .uri(URI(url))
                    .header("Content-Type", "application/json")
                    .GET()
                    .build()

                try {
                    val response: HttpResponse<String> = client.send(request, BodyHandlers.ofString())
                    if (response.statusCode() != 200) {
                        println("Failed to fetch leaderboard for ${raid.name}: ${response.statusCode()}")
                        return@forEach
                    }

                    val rawJson = Json.decodeFromString<JsonObject>(response.body())
                    rawJson.values.forEachIndexed { position, guildObj ->
                        if (guildObj.jsonObject["name"]?.jsonPrimitive?.content != guildName) return@forEachIndexed
                        if (position == raid.currentPosition) return@forEachIndexed
                        val oldPos = raid.currentPosition
                        raid.currentPosition = position
                        println("Updated position for ${raid.name} to ${position + 1} (was ${oldPos + 1})")
                        if (oldPos == -1) return@forEachIndexed

                        HttpRequest.newBuilder().uri(URI(webhookUrl))
                        val webhookReq = HttpRequest.newBuilder()
                            .uri(URI(webhookUrl))
                            .headers("Content-Type", "application/json")
                            .POST(
                                HttpRequest.BodyPublishers.ofString(
                                    lbMsg(
                                        raid,
                                        oldPos + 1,
                                        raid.currentPosition + 1
                                    )
                                )
                            )
                            .build()
                        try {
                            val response: HttpResponse<String> = client.send(webhookReq, BodyHandlers.ofString())
                            println(response.body())
                        } catch (e: Exception) {
                            println("Failed to send webhook: ${e.message}")
                        }
                    }
                } catch (e: Exception) {
                    println("Failed to fetch leaderboard for ${raid.name}: ${e.message}")
                }
            }
        }


    }, 0, TimeUnit.MINUTES.toMillis(10)) // = TTL
}

private fun lbMsg(raid: Raid, oldPos: Int, newPos: Int): String {
    var hexCode = "#000000"
    val message = if (newPos < oldPos) {
        hexCode = "#00FF00"
        "Congratulations, we've moved from #$oldPos to #$newPos for ${raid.name}!"
    } else {
        hexCode = "#FF0000"
        "Uh oh, we've dropped from #$oldPos to #$newPos for ${raid.name}!"
    }

    return """
        {
            "content": null,
            "embeds": [
                {
                    "title": "",
                    "color": "${hexToDiscordColor(hexCode)}",
                    "description": "$message",
                    "author": {
                        "name": "Guild Leaderboard Notification",
                        "icon_url": "${raid.iconUrl}"
                    }
                }
            ],
            "attachments": []
        }
    """
}

fun hexToDiscordColor(hex: String): Int {
    return Integer.parseInt(hex.removePrefix("#"), 16)
}
