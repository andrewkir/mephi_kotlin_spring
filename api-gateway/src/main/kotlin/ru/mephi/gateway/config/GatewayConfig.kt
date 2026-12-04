package ru.mephi.gateway.config

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.beans.factory.annotation.Value
import org.springframework.cloud.gateway.route.RouteLocator
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.config.web.server.ServerHttpSecurity
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverter
import org.springframework.security.web.server.SecurityWebFilterChain
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import ru.mephi.gateway.logging.RequestTraceFilter
import java.time.Instant
import javax.crypto.spec.SecretKeySpec

@Configuration
class GatewayConfig {
    @Bean
    fun routes(builder: RouteLocatorBuilder): RouteLocator =
        builder
            .routes()
            .route("booking") { it.path("/api/bookings", "/api/bookings/**", "/api/users", "/api/users/**", "/booking", "/booking/**", "/bookings", "/user", "/user/**").uri("lb://booking-service") }
            .route("hotel") {
                it
                    .path("/api/hotels", "/api/hotels/**", "/api/rooms", "/api/rooms/**")
                    .and()
                    .not { paths -> paths.path("/api/rooms/*/confirm-availability", "/api/rooms/*/release") }
                    .uri("lb://hotel-service")
            }.build()

    @Bean
    fun decoder(
        @Value("\${security.jwt-secret}") secret: String,
    ): ReactiveJwtDecoder {
        val decoder = NimbusReactiveJwtDecoder.withSecretKey(SecretKeySpec(secret.toByteArray(), "HmacSHA256")).macAlgorithm(MacAlgorithm.HS256).build()
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("hotel-platform"))
        return decoder
    }

    @Bean
    fun security(
        http: ServerHttpSecurity,
        mapper: ObjectMapper,
    ): SecurityWebFilterChain {
        val roles =
            JwtGrantedAuthoritiesConverter().apply {
                setAuthoritiesClaimName("roles")
                setAuthorityPrefix("ROLE_")
            }
        val converter =
            ReactiveJwtAuthenticationConverter().apply {
                setJwtGrantedAuthoritiesConverter {
                    Mono.justOrEmpty(roles.convert(it)).flatMapMany { r ->
                        reactor.core.publisher.Flux
                            .fromIterable(r)
                    }
                }
            }
        return http
            .csrf { it.disable() }
            .authorizeExchange {
                it
                    .pathMatchers("/api/rooms/*/confirm-availability", "/api/rooms/*/release")
                    .denyAll()
                    .pathMatchers("/user/register", "/user/auth", "/api/users/register", "/api/users/auth", "/actuator/health")
                    .permitAll()
                    .anyExchange()
                    .hasAnyRole("USER", "ADMIN")
            }.oauth2ResourceServer { it.jwt { j -> j.jwtAuthenticationConverter(converter) }.authenticationEntryPoint { exchange, _ -> error(exchange, mapper, HttpStatus.UNAUTHORIZED) }.accessDeniedHandler { exchange, _ -> error(exchange, mapper, HttpStatus.FORBIDDEN) } }
            .exceptionHandling { it.authenticationEntryPoint { exchange, _ -> error(exchange, mapper, HttpStatus.UNAUTHORIZED) }.accessDeniedHandler { exchange, _ -> error(exchange, mapper, HttpStatus.FORBIDDEN) } }
            .build()
    }

    internal fun error(
        exchange: ServerWebExchange,
        mapper: ObjectMapper,
        status: HttpStatus,
    ): Mono<Void> {
        exchange.response.statusCode = status
        exchange.response.headers.contentType = MediaType.APPLICATION_JSON
        val bytes = mapper.writeValueAsBytes(mapOf("code" to status.name, "message" to status.reasonPhrase, "traceId" to (exchange.request.headers.getFirst("X-Request-Id") ?: exchange.request.id), "timestamp" to Instant.now().toString()))
        return exchange.response.writeWith(Mono.just(exchange.response.bufferFactory().wrap(bytes)))
    }

    @Bean
    fun tracing(): org.springframework.web.server.WebFilter = RequestTraceFilter()

    @Bean
    @org.springframework.core.annotation.Order(-2)
    fun gatewayErrors(mapper: ObjectMapper): org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler =
        org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler { exchange, exception ->
            if (exchange.response.isCommitted) {
                Mono.error(exception)
            } else {
                val status =
                    if (exception is org.springframework.web.server.ResponseStatusException) {
                        HttpStatus.resolve(exception.statusCode.value()) ?: HttpStatus.INTERNAL_SERVER_ERROR
                    } else {
                        HttpStatus.BAD_GATEWAY
                    }
                error(exchange, mapper, status)
            }
        }
}
