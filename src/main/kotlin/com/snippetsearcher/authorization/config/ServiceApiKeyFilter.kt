package com.snippetsearcher.authorization.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.web.filter.OncePerRequestFilter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

class ServiceApiKeyFilter(
    private val expectedApiKey: String,
) : OncePerRequestFilter() {

    init {
        require(expectedApiKey.length >= 32 && !expectedApiKey.lowercase().contains("changeme") && !expectedApiKey.lowercase().contains("placeholder") && !expectedApiKey.lowercase().contains("replace-with")) {
            "Service API key must not be empty"
        }
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {

        val providedApiKey =
            request.getHeader("X-API-Key")

        val valid =
            providedApiKey != null &&
                    MessageDigest.isEqual(
                        expectedApiKey.toByteArray(
                            StandardCharsets.UTF_8
                        ),
                        providedApiKey.toByteArray(
                            StandardCharsets.UTF_8
                        ),
                    )

        if (!valid) {
            response.sendError(
                HttpServletResponse.SC_UNAUTHORIZED,
                "Invalid or missing service API key",
            )
            return
        }

        val context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext()
        context.authentication = org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
            "internal-service", null,
            listOf(org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_INTERNAL_SERVICE")),
        )
        org.springframework.security.core.context.SecurityContextHolder.setContext(context)
        filterChain.doFilter(request, response)
    }
}