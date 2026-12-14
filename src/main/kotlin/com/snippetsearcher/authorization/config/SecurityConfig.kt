package com.snippetsearcher.authorization.config

import com.snippetsearcher.authorization.security.ServiceApiKeyFilter
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.intercept.AuthorizationFilter

@Configuration
@EnableWebSecurity
class SecurityConfig(
    @Value("\${app.security.service-api-key}")
    private val serviceApiKey: String,
) {

    @Bean
    fun corsConfigurationSource(
        @Value("\${app.security.allowed-origins}") origins: String,
    ): org.springframework.web.cors.CorsConfigurationSource {
        val config = org.springframework.web.cors.CorsConfiguration()
        config.allowedOrigins = origins.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        require(config.allowedOrigins?.none { it == "*" } != false)
        config.allowedMethods = listOf("GET", "POST", "DELETE")
        config.allowedHeaders = listOf("Authorization", "Content-Type")
        config.allowCredentials = false
        return org.springframework.web.cors.UrlBasedCorsConfigurationSource().apply {
            registerCorsConfiguration("/users/**", config)
            registerCorsConfiguration("/auth/**", config)
            registerCorsConfiguration("/permissions/**", config)
        }
    }

    @Bean
    @Order(1)
    fun internalSecurityFilterChain(
        http: HttpSecurity,
    ): SecurityFilterChain {

        http
            .securityMatcher("/internal/**")

            .csrf { it.disable() }

            .sessionManagement {
                it.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            }

            .addFilterBefore(
                ServiceApiKeyFilter(serviceApiKey),
                AuthorizationFilter::class.java,
            )

            .authorizeHttpRequests {
                it.requestMatchers(
                    HttpMethod.POST,
                    "/internal/permissions/register",
                ).hasAuthority("ROLE_INTERNAL_SERVICE")

                it.requestMatchers(HttpMethod.GET, "/internal/permissions/*/owner").hasAuthority("ROLE_INTERNAL_SERVICE")

                it.requestMatchers(
                    HttpMethod.DELETE,
                    "/internal/permissions/*",
                ).hasAuthority("ROLE_INTERNAL_SERVICE")

                it.anyRequest().denyAll()
            }

        return http.build()
    }

    @Bean
    @Order(2)
    fun userSecurityFilterChain(
        http: HttpSecurity,
    ): SecurityFilterChain {

        http
            .csrf { it.disable() }
            .cors { }

            .sessionManagement {
                it.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            }

            .authorizeHttpRequests {
                it.requestMatchers(
                    HttpMethod.GET,
                    "/",
                    "/actuator/health",
                ).permitAll()

                it.requestMatchers(
                    HttpMethod.GET,
                    "/auth/validate",
                    "/users",
                    "/users/me",
                    "/permissions",
                    "/permissions/*",
                    "/permissions/*/users",
                ).authenticated()

                it.requestMatchers(
                    HttpMethod.POST,
                    "/permissions/grant",
                ).authenticated()

                it.requestMatchers(HttpMethod.GET, "/internal/permissions/*/owner").hasAuthority("ROLE_INTERNAL_SERVICE")

                it.requestMatchers(
                    HttpMethod.DELETE,
                    "/permissions/*/users/*",
                ).authenticated()

                it.anyRequest().denyAll()
            }

            .oauth2ResourceServer {
                it.jwt { }
            }

        return http.build()
    }
}