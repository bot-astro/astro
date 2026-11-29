package space.astro.api.central.components

import jakarta.servlet.DispatcherType
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import space.astro.api.central.controllers.OAuthServerController
import space.astro.api.central.models.auth.AuthPrincipal
import space.astro.shared.core.exceptions.AUnauthorizedException

/**
 * Exposes the endpoint as a tool of the MCP server. The other endpoints get `x-forge-skip` in the OpenAPI spec,
 * so new endpoints stay out of the MCP server until they are marked.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class McpTool

/**
 * Limits the tokens of MCP clients to the [McpTool] endpoints. The client holds the token and can call api-central
 * directly, so without this a read only token would reach billing, premium and the connected apps too.
 */
@Component
class McpToolInterceptor :
    HandlerInterceptor,
    WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(this)
    }

    override fun preHandle(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
    ): Boolean {
        val principal = SecurityContextHolder.getContext().authentication?.principal as? AuthPrincipal
        if (principal?.mcpGrantId == null || request.dispatcherType != DispatcherType.REQUEST) {
            return true
        }
        if (handler is HandlerMethod &&
            !handler.hasMethodAnnotation(McpTool::class.java) &&
            handler.beanType != OAuthServerController::class.java
        ) {
            throw AUnauthorizedException("Not available to MCP clients, only with the dashboard session")
        }
        return true
    }
}
