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
        require(expectedApiKey.isNotBlank()) {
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

        filterChain.doFilter(request, response)
    }
}