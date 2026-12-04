package ru.mephi.common.security

import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import java.time.Instant

class TokenIssuer(
    private val encoder: JwtEncoder,
) {
    fun issue(
        subject: String,
        role: String,
        seconds: Long = 3600,
    ): String {
        val now = Instant.now()
        return encoder
            .encode(
                JwtEncoderParameters.from(
                    JwsHeader.with(MacAlgorithm.HS256).build(),
                    JwtClaimsSet
                        .builder()
                        .issuer("hotel-platform")
                        .subject(subject)
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(seconds))
                        .claim("roles", listOf(role))
                        .build(),
                ),
            ).tokenValue
    }
}
