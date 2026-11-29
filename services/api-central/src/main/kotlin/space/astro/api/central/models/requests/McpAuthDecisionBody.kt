package space.astro.api.central.models.requests

import io.swagger.v3.oas.annotations.media.Schema

data class McpAuthDecisionBody(
    val approve: Boolean,
    @field:Schema(description = "Scopes to grant, a subset of the requested ones. All the requested ones if null")
    val scopes: List<String>? = null,
)
