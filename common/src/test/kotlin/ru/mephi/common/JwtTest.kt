package ru.mephi.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.JwtException
import ru.mephi.common.security.ServiceSecurity
import ru.mephi.common.security.TokenIssuer
import java.time.Duration
import java.time.Instant

class JwtTest {
    private val config = ServiceSecurity()
    private val secret = "test-only-secret-with-more-than-32-bytes"
    private val issuer = TokenIssuer(config.jwtEncoder(secret))

    @Test fun `token contains role issuer and one hour lifetime`() {
        val jwt = config.jwtDecoder(secret).decode(issuer.issue("42", "USER"))
        assertEquals("42", jwt.subject)
        assertEquals("hotel-platform", jwt.getClaimAsString("iss"))
        assertEquals(listOf("USER"), jwt.getClaimAsStringList("roles"))
        assertEquals(3600L, Duration.between(jwt.issuedAt, jwt.expiresAt).seconds)
    }

    @Test fun `expired tokens rejected`() {
        val now = Instant.now()
        val claims =
            JwtClaimsSet
                .builder()
                .issuer("hotel-platform")
                .subject("42")
                .issuedAt(now.minusSeconds(7200))
                .expiresAt(now.minusSeconds(3600))
                .build()
        val token = config.jwtEncoder(secret).encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).tokenValue
        assertThrows(JwtException::class.java) { config.jwtDecoder(secret).decode(token) }
    }

    @Test fun `tokens signed with different secret rejected`() {
        val otherIssuer = TokenIssuer(config.jwtEncoder("another-test-secret-with-more-than-32-bytes"))
        assertThrows(JwtException::class.java) { config.jwtDecoder(secret).decode(otherIssuer.issue("42", "ADMIN")) }
    }
}
