package ru.mephi.common.security

import com.fasterxml.jackson.databind.ObjectMapper
import com.nimbusds.jose.jwk.source.ImmutableSecret
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.*
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import ru.mephi.common.logging.TraceFilter
import javax.crypto.spec.SecretKeySpec

@Configuration
@EnableMethodSecurity
class ServiceSecurity {
    @Bean
    fun jwtDecoder(
        @Value("\${security.jwt-secret}") secret: String,
    ): JwtDecoder {
        val decoder = NimbusJwtDecoder.withSecretKey(SecretKeySpec(secret.toByteArray(), "HmacSHA256")).macAlgorithm(MacAlgorithm.HS256).build()
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("hotel-platform"))
        return decoder
    }

    @Bean
    fun jwtEncoder(
        @Value("\${security.jwt-secret}") secret: String,
    ): JwtEncoder = NimbusJwtEncoder(ImmutableSecret(secret.toByteArray()))

    @Bean
    fun tokenIssuer(encoder: JwtEncoder) = TokenIssuer(encoder)

    @Bean
    fun security(
        http: HttpSecurity,
        mapper: ObjectMapper,
    ): SecurityFilterChain {
        val roles =
            JwtGrantedAuthoritiesConverter().apply {
                setAuthoritiesClaimName("roles")
                setAuthorityPrefix("ROLE_")
            }
        val converter = JwtAuthenticationConverter().apply { setJwtGrantedAuthoritiesConverter(roles) }
        http
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests {
                it
                    .requestMatchers("/user/register", "/user/auth", "/api/users/register", "/api/users/auth", "/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                    .permitAll()
                    .requestMatchers("/api/rooms/*/confirm-availability", "/api/rooms/*/release")
                    .hasRole("INTERNAL")
                    .anyRequest()
                    .authenticated()
            }.oauth2ResourceServer { it.jwt { j -> j.jwtAuthenticationConverter(converter) }.authenticationEntryPoint { _, res, _ -> securityError(mapper, res, 401) }.accessDeniedHandler { _, res, _ -> securityError(mapper, res, 403) } }
            .exceptionHandling { it.authenticationEntryPoint { _, res, _ -> securityError(mapper, res, 401) }.accessDeniedHandler { _, res, _ -> securityError(mapper, res, 403) } }
            .addFilterBefore(TraceFilter(), UsernamePasswordAuthenticationFilter::class.java)
        return http.build()
    }
}
