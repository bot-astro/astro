package space.astro.api.central.models.responses

import io.swagger.v3.oas.annotations.media.Schema

data class McpAuthRequestResponse(
    @field:Schema(description = "URL of the client metadata document")
    val clientId: String,
    val clientName: String,
    @field:Schema(description = "Host of the client metadata document, the domain the client belongs to")
    val clientHost: String,
    val scopes: List<String>,
)

data class McpAuthDecisionResponse(
    @field:Schema(description = "Where to send the browser to give the answer to the client")
    val redirectUrl: String,
)
