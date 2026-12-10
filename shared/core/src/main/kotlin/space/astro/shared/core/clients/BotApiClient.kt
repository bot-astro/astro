package space.astro.shared.core.clients

import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import org.springframework.web.client.body
import space.astro.shared.core.exceptions.ABadRequestException
import space.astro.shared.core.exceptions.AErrorResponse
import space.astro.shared.core.exceptions.AException
import space.astro.shared.core.exceptions.ANotFoundException
import space.astro.shared.core.exceptions.AServiceUnavailableException
import space.astro.shared.core.exceptions.AUnknownException
import space.astro.shared.core.models.api.bot.request.ChannelCreateBotApiRequest
import space.astro.shared.core.models.api.bot.request.GuildProfileUpdateBotApiRequest
import space.astro.shared.core.models.api.bot.request.InterfaceCreateBotApiRequest
import space.astro.shared.core.models.api.bot.request.InterfaceMoveBotApiRequest
import space.astro.shared.core.models.api.bot.request.UpdatesChannelUpdateBotApiRequest
import space.astro.shared.core.models.api.bot.response.DiscordGuildBotApiResponse
import space.astro.shared.core.models.api.bot.response.DiscordGuildChannelBotApiResponse
import space.astro.shared.core.models.api.bot.response.DiscordGuildRoleBotApiResponse
import space.astro.shared.core.models.api.bot.response.SetupBotApiResponse
import space.astro.shared.core.models.api.bot.response.UpdatesChannelBotApiResponse
import space.astro.shared.core.models.database.guildSettings.InterfaceData
import space.astro.shared.core.models.database.guildSettings.UpdatesChannelData
import space.astro.shared.core.properties.bot.BotEndpointProperties
import space.astro.shared.core.properties.bot.BotShardProperties
import space.astro.shared.core.utils.api.BotApiEndpoint
import tools.jackson.databind.json.JsonMapper

class BotApiClient(
    private val botEndpointProperties: BotEndpointProperties,
    private val botShardProperties: BotShardProperties,
    jsonMapper: JsonMapper,
) {
    // the injected mapper uses snake_case, same as the bot API
    private val client =
        RestClient
            .builder()
            .configureMessageConverters { converters ->
                converters.withJsonConverter(JacksonJsonHttpMessageConverter(jsonMapper))
            }.build()

    private fun baseUrl(podId: Long): String =
        if (botEndpointProperties.localhost) {
            "http://localhost:${botEndpointProperties.port}"
        } else {
            "http://${botEndpointProperties.podName}-$podId.${botEndpointProperties.serviceName}.${botEndpointProperties.namespace}:${botEndpointProperties.port}"
        }

    private fun baseUrlForGuild(guildId: String): String {
        val shardId = calculateShardIdFromGuildId(guildId)
        val shardsPerPod = botShardProperties.totalShards.floorDiv(botShardProperties.totalPods)

        return baseUrl(shardId.floorDiv(shardsPerPod))
    }

    // the bot answers expected failures (like missing permissions) with a 4xx and an AErrorResponse, forward them as they are
    // except 401, which means the service auth key is wrong and must stay a server error
    private fun toAException(
        e: RestClientException,
        message: String,
    ): AException =
        when {
            e is RestClientResponseException && e.statusCode.is4xxClientError && e.statusCode.value() != 401 -> {
                val body = runCatching { e.getResponseBodyAs(AErrorResponse::class.java) }.getOrNull()
                if (body != null) {
                    AException(e.statusCode.value(), body.code, body.message ?: message, e)
                } else {
                    ABadRequestException(message, e)
                }
            }

            // the bot pod is restarting or being replaced during a deploy
            e is ResourceAccessException ->
                AServiceUnavailableException("Astro is temporarily unreachable, retry shortly", retryAfterSeconds = 10, cause = e)

            else -> AUnknownException(message, e)
        }

    fun calculateShardIdFromGuildId(guildId: String): Long = (guildId.toLong() shr 22) % botShardProperties.totalShards

    fun getGuild(guildId: String): DiscordGuildBotApiResponse {
        try {
            return client
                .get()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD, guildId)
                .retrieve()
                .body()
                ?: throw AUnknownException("Failed to fetch guild")
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild with id $guildId not found")
            }

            throw toAException(e, "Failed to fetch guild")
        }
    }

    fun updateGuildProfile(
        guildId: String,
        request: GuildProfileUpdateBotApiRequest,
    ) {
        try {
            client
                .post()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_PROFILE, guildId)
                .body(request)
                .retrieve()
                .toBodilessEntity()
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild with id $guildId not found")
            }

            throw toAException(e, "Failed to update guild profile")
        }
    }

    fun getGuildChannels(guildId: String): List<DiscordGuildChannelBotApiResponse> {
        try {
            return client
                .get()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_CHANNELS, guildId)
                .retrieve()
                .body()
                ?: throw AUnknownException("Failed to fetch guild channels")
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild with id $guildId not found")
            }

            throw toAException(e, "Failed to fetch guild channels")
        }
    }

    fun createChannel(
        guildId: String,
        request: ChannelCreateBotApiRequest,
    ): DiscordGuildChannelBotApiResponse {
        try {
            return client
                .post()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_CHANNELS, guildId)
                .body(request)
                .retrieve()
                .body()
                ?: throw AUnknownException("Failed to create channel")
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild with id $guildId not found")
            }

            throw toAException(e, "Failed to create channel")
        }
    }

    fun deleteChannel(
        guildId: String,
        channelId: String,
    ) {
        try {
            client
                .delete()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_CHANNEL, guildId, channelId)
                .retrieve()
                .toBodilessEntity()
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild with id $guildId not found")
            }

            throw toAException(e, "Failed to delete channel")
        }
    }

    fun getGuildRoles(guildId: String): List<DiscordGuildRoleBotApiResponse> {
        try {
            return client
                .get()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_ROLES, guildId)
                .retrieve()
                .body()
                ?: throw AUnknownException("Failed to fetch guild roles")
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild with id $guildId not found")
            }

            throw toAException(e, "Failed to fetch guild roles")
        }
    }

    fun setup(guildId: String): SetupBotApiResponse {
        try {
            return client
                .post()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_SETUP, guildId)
                .retrieve()
                .body()
                ?: throw AUnknownException("Failed to set up the guild")
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild with id $guildId not found")
            }

            throw toAException(e, "Failed to set up the guild")
        }
    }

    fun createInterface(
        guildId: String,
        request: InterfaceCreateBotApiRequest,
    ): InterfaceData {
        try {
            return client
                .post()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_INTERFACE, guildId)
                .body(request)
                .retrieve()
                .body()
                ?: throw AUnknownException("Failed to create interface")
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild or channel not found for guild with id $guildId")
            }

            throw toAException(e, "Failed to create interface")
        }
    }

    fun updateInterface(
        guildId: String,
        interfaceData: InterfaceData,
    ) {
        try {
            client
                .put()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_INTERFACE, guildId)
                .body(interfaceData)
                .retrieve()
                .toBodilessEntity()
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild, channel or message not found for guild with id $guildId")
            }

            throw toAException(e, "Failed to update interface")
        }
    }

    fun moveInterface(
        guildId: String,
        request: InterfaceMoveBotApiRequest,
    ): InterfaceData {
        try {
            return client
                .post()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_INTERFACE_MOVE, guildId)
                .body(request)
                .retrieve()
                .body()
                ?: throw AUnknownException("Failed to move interface")
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild or channel not found for guild with id $guildId")
            }

            throw toAException(e, "Failed to move interface")
        }
    }

    fun deleteInterface(
        guildId: String,
        channelId: String,
        messageId: String,
    ) {
        try {
            client
                .delete()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_INTERFACE_MESSAGE, guildId, channelId, messageId)
                .retrieve()
                .toBodilessEntity()
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild with id $guildId not found")
            }

            throw toAException(e, "Failed to delete interface")
        }
    }

    /**
     * @return the new data of the updates channel, null if it has been disabled
     */
    fun updateUpdatesChannel(
        guildId: String,
        request: UpdatesChannelUpdateBotApiRequest,
    ): UpdatesChannelData? {
        try {
            return client
                .put()
                .uri(baseUrlForGuild(guildId) + BotApiEndpoint.DISCORD_GUILD_UPDATES_CHANNEL, guildId)
                .body(request)
                .retrieve()
                .body<UpdatesChannelBotApiResponse>()
                ?.updatesChannel
        } catch (e: RestClientException) {
            if (e is RestClientResponseException && e.statusCode.value() == 404) {
                throw ANotFoundException("Guild or channel not found for guild with id $guildId")
            }

            throw toAException(e, "Failed to update the updates channel")
        }
    }
}
