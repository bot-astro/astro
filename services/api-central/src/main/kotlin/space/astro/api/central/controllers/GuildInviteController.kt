package space.astro.api.central.controllers

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.util.UriComponentsBuilder
import space.astro.api.central.components.McpTool
import space.astro.api.central.components.middlewares.CanManageGuildMiddleware
import space.astro.api.central.models.responses.GuildInviteResponse
import space.astro.shared.core.properties.FrontendProperties
import space.astro.shared.core.utils.api.CentralApiEndpoint

@RestController
@Tag(name = "Guild invite")
class GuildInviteController(
    private val frontendProperties: FrontendProperties,
) {
    @McpTool
    @Operation(
        operationId = "guilds.invite.get",
        summary = "Get invite link",
        description =
            "Returns the link that adds Astro to the guild. Use it when the user wants to add Astro to a server or " +
                "another tool fails with 404 BOT_NOT_IN_GUILD. Give the user the url exactly as returned, never write " +
                "an invite link yourself. The user opens it, authorizes Astro on Discord, then you can retry.",
    )
    @GetMapping(CentralApiEndpoint.GUILD_INVITE)
    @CanManageGuildMiddleware
    fun getGuildInvite(
        @PathVariable guildId: String,
    ): ResponseEntity<GuildInviteResponse> {
        val url =
            UriComponentsBuilder
                .fromUriString(frontendProperties.baseUrl)
                .path("/invite")
                .queryParam("guild_id", guildId)
                .queryParam("src", "mcp")
                .toUriString()

        return ResponseEntity.ok(GuildInviteResponse(url))
    }
}
