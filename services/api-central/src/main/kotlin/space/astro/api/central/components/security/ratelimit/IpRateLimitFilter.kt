package space.astro.api.central.components.security.ratelimit

import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.util.matcher.IpAddressMatcher
import org.springframework.stereotype.Component
import space.astro.api.central.components.ControllersExceptionHandler
import space.astro.api.central.models.auth.AuthPrincipal
import space.astro.api.central.services.RateLimitingService
import java.net.InetAddress

/**
 * Rate limit of anonymous requests, the authenticated ones are limited by [UserIdRateLimitFilter]
 *
 * In production requests go through Cloudflare, the Hetzner load balancer (proxy protocol) and Traefik, so the
 * remote address is always Traefik. Traefik appends the address it received the request from to `X-Forwarded-For`:
 * when that is a Cloudflare edge the client is in `CF-Connecting-IP`, otherwise the request skipped Cloudflare and
 * that address is the client, so a forged header can't pick the bucket.
 */
@Component
class IpRateLimitFilter(
    rateLimitingService: RateLimitingService,
    exceptionHandler: ControllersExceptionHandler,
) : BaseRateLimitFilter(rateLimitingService, exceptionHandler) {
    private companion object {
        // https://www.cloudflare.com/ips
        val CLOUDFLARE_RANGES =
            listOf(
                "173.245.48.0/20",
                "103.21.244.0/22",
                "103.22.200.0/22",
                "103.31.4.0/22",
                "141.101.64.0/18",
                "108.162.192.0/18",
                "190.93.240.0/20",
                "188.114.96.0/20",
                "197.234.240.0/22",
                "198.41.128.0/17",
                "162.158.0.0/15",
                "104.16.0.0/13",
                "104.24.0.0/14",
                "172.64.0.0/13",
                "131.0.72.0/22",
                "2400:cb00::/32",
                "2606:4700::/32",
                "2803:f800::/32",
                "2405:b500::/32",
                "2405:8100::/32",
                "2a06:98c0::/29",
                "2c0f:f248::/32",
            ).map { IpAddressMatcher(it) }
    }

    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        super.shouldNotFilter(request) || SecurityContextHolder.getContext().authentication?.principal is AuthPrincipal

    override fun resolveClientId(request: HttpServletRequest): String {
        val remoteAddr = request.remoteAddr
        val fromProxy = runCatching { InetAddress.getByName(remoteAddr) }.getOrNull()?.let { it.isSiteLocalAddress || it.isLoopbackAddress }
        if (fromProxy != true) return remoteAddr

        val peer =
            request
                .getHeader("X-Forwarded-For")
                ?.split(",")
                ?.lastOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() } ?: return remoteAddr
        val fromCloudflare = runCatching { CLOUDFLARE_RANGES.any { it.matches(peer) } }.getOrDefault(false)
        return if (fromCloudflare) request.getHeader("CF-Connecting-IP")?.trim()?.takeIf { it.isNotEmpty() } ?: peer else peer
    }
}
