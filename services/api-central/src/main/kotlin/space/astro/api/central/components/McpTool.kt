package space.astro.api.central.components

/**
 * Exposes the endpoint as a tool of the MCP server. The other endpoints get `x-forge-skip` in the OpenAPI spec,
 * so new endpoints stay out of the MCP server until they are marked.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class McpTool
