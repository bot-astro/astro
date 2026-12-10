package space.astro.support.bot.api.controllers

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.request
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import space.astro.shared.core.utils.api.SupportBotApiEndpoint
import space.astro.support.bot.api.components.security.AuthFilter
import space.astro.support.bot.api.components.security.SecurityConfig
import space.astro.support.bot.components.PremiumRoleService
import space.astro.support.bot.properties.SupportBotApiProperties

private const val AUTH = "test-auth"

@WebMvcTest(
    controllers = [PremiumRoleController::class],
    properties = ["support.bot.api.auth=$AUTH", "SB__LOG_LEVEL=INFO"],
)
@Import(SecurityConfig::class, AuthFilter::class)
@EnableConfigurationProperties(SupportBotApiProperties::class)
class PremiumRoleControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockitoBean
    private lateinit var premiumRoleService: PremiumRoleService

    @Test
    fun `authenticated request stays authenticated on the async dispatch of the suspend controller`() {
        val result =
            mockMvc
                .perform(put(SupportBotApiEndpoint.PREMIUM_ROLE_USER, "123").header(HttpHeaders.AUTHORIZATION, AUTH))
                .andExpect(request().asyncStarted())
                .andReturn()

        mockMvc
            .perform(asyncDispatch(result))
            .andExpect(status().isNoContent)
    }

    @Test
    fun `request with a wrong key is rejected`() {
        mockMvc
            .perform(put(SupportBotApiEndpoint.PREMIUM_ROLE_USER, "123").header(HttpHeaders.AUTHORIZATION, "wrong"))
            .andExpect(status().isUnauthorized)
    }
}
