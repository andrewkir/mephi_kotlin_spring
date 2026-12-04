package ru.mephi.booking.client

import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpHeaders
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import ru.mephi.booking.dto.HotelRoom
import ru.mephi.booking.dto.ReleaseCommand
import ru.mephi.booking.dto.SlotCommand
import ru.mephi.common.security.TokenIssuer
import java.time.Duration
import java.time.LocalDate
import java.util.*

@Component
class HttpHotelClient(
    builder: RestClient.Builder,
    private val tokens: TokenIssuer,
    @Value("\${hotel.base-url}") baseUrl: String,
    @Value("\${hotel.timeout-ms:1500}") timeoutMs: Int,
    @Value("\${hotel.retry-attempts:3}") private val attempts: Int,
    @Value("\${hotel.retry-delay-ms:100}") private val delayMs: Long,
) : HotelPort {
    private val log = LoggerFactory.getLogger(javaClass)
    private val client =
        (if (baseUrl == "http://hotel-service") builder else RestClient.builder())
            .requestFactory(
                SimpleClientHttpRequestFactory().apply {
                    setConnectTimeout(timeoutMs)
                    setReadTimeout(timeoutMs)
                },
            ).baseUrl(baseUrl)
            .build()
    private val breaker =
        CircuitBreaker.of(
            "hotel",
            CircuitBreakerConfig
                .custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50f)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .ignoreExceptions(HotelFailure::class.java)
                .build(),
        )

    override fun recommend(
        start: LocalDate,
        end: LocalDate,
        hotelId: Long?,
        bearer: String,
    ): List<HotelRoom> =
        resilient {
            client
                .get()
                .uri { b ->
                    b
                        .path("/api/rooms/recommend")
                        .queryParam("startDate", start)
                        .queryParam("endDate", end)
                        .apply { if (hotelId != null) queryParam("hotelId", hotelId) }
                        .build()
                }.header(HttpHeaders.AUTHORIZATION, "Bearer $bearer")
                .header("X-Request-Id", MDC.get("traceId") ?: UUID.randomUUID().toString())
                .retrieve()
                .body(Array<HotelRoom>::class.java)!!
                .toList()
        }

    override fun confirm(
        roomId: Long,
        command: SlotCommand,
    ) {
        resilient {
            client
                .post()
                .uri("/api/rooms/{id}/confirm-availability", roomId)
                .headers { internal(it, command.bookingId) }
                .body(command)
                .retrieve()
                .toBodilessEntity()
        }
    }

    override fun release(
        roomId: Long,
        bookingId: UUID,
    ) {
        resilient {
            client
                .post()
                .uri("/api/rooms/{id}/release", roomId)
                .headers { internal(it, bookingId) }
                .body(ReleaseCommand(bookingId))
                .retrieve()
                .onStatus({ it.value() == 404 }) { _, _ -> }
                .toBodilessEntity()
        }
    }

    private fun internal(
        headers: HttpHeaders,
        bookingId: UUID,
    ) {
        headers.set("X-Booking-Id", bookingId.toString())
        headers.setBearerAuth(tokens.issue("booking-service", "INTERNAL", 60))
        headers.set("X-Request-Id", MDC.get("traceId") ?: bookingId.toString())
    }

    private fun <T> resilient(action: () -> T): T {
        var last: Exception? = null
        repeat(attempts.coerceIn(1, 5)) { attempt ->
            try {
                return breaker.executeSupplier {
                    try {
                        action()
                    } catch (e: RestClientResponseException) {
                        if (e.statusCode.is4xxClientError) throw HotelFailure(e.statusCode.value() == 409, "Hotel rejected request (${e.statusCode.value()})", e, e.statusCode.value())
                        throw e
                    }
                }
            } catch (e: HotelFailure) {
                throw e
            } catch (e: Exception) {
                last = e
                log.warn("event=hotel_call_failed attempt={} cause={}", attempt + 1, e.javaClass.simpleName)
                if (attempt + 1 < attempts.coerceIn(1, 5)) Thread.sleep(delayMs * (1L shl attempt))
            }
        }
        throw HotelFailure(false, "Hotel unavailable after retries", last)
    }
}
