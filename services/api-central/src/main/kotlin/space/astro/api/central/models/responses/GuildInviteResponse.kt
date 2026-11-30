package space.astro.api.central.models.responses

import io.swagger.v3.oas.annotations.media.Schema

data class GuildInviteResponse(
    @field:Schema(description = "Link that adds Astro to the guild, to give to the user as is")
    val url: String,
)
