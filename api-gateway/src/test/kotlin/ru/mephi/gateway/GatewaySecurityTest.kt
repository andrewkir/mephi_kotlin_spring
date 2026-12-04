package ru.mephi.gateway

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt
import org.springframework.test.web.reactive.server.WebTestClient

@SpringBootTest(properties = ["eureka.client.enabled=false"])
@AutoConfigureWebTestClient
class GatewaySecurityTest {
    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("routes")
    lateinit var routes: org.springframework.cloud.gateway.route.RouteLocator

    @Autowired lateinit var client: WebTestClient

    @Test fun `unauthenticated requests return unified 401`() {
        client
            .get()
            .uri("/api/hotels")
            .exchange()
            .expectStatus()
            .isUnauthorized
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("UNAUTHORIZED")
    }

    @Test fun `internal routes forbidden even to admin`() {
        client
            .mutateWith(mockJwt().authorities(SimpleGrantedAuthority("ROLE_ADMIN")))
            .post()
            .uri("/api/rooms/1/release")
            .exchange()
            .expectStatus()
            .isForbidden
        client
            .mutateWith(mockJwt().authorities(SimpleGrantedAuthority("ROLE_USER")))
            .post()
            .uri("/api/rooms/1/confirm-availability")
            .exchange()
            .expectStatus()
            .isForbidden
    }

    @Test fun `internal paths do not match hotel route at all`() {
        val route = routes.routes.filter { it.id == "hotel" }.blockFirst()!!
        for (path in listOf("/api/rooms/1/release", "/api/rooms/1/confirm-availability")) {
            val exchange =
                org.springframework.mock.web.server.MockServerWebExchange
                    .from(
                        org.springframework.mock.http.server.reactive.MockServerHttpRequest
                            .post(path),
                    )
            org.junit.jupiter.api.Assertions
                .assertFalse(
                    reactor.core.publisher.Mono
                        .from(route.predicate.apply(exchange))
                        .block()!!,
                )
        }
    }
}
