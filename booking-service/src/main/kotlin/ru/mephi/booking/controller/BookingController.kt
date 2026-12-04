package ru.mephi.booking.controller

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.*
import ru.mephi.booking.dto.BookingInput
import ru.mephi.booking.dto.HotelRoom
import ru.mephi.booking.repository.UserRepository
import ru.mephi.booking.service.BookingService
import ru.mephi.booking.service.BookingTransactions
import java.util.*

@RestController
@Validated
@PreAuthorize("hasAnyRole('USER', 'ADMIN')")
class BookingController(
    private val service: BookingService,
    private val tx: BookingTransactions,
    private val users: UserRepository,
) {
    private fun user(jwt: Jwt): Long {
        val id =
            jwt.subject.toLongOrNull() ?: throw ru.mephi.common.error
                .ApiException(HttpStatus.FORBIDDEN, "User token required")
        if (users.findById(id).orElse(null)?.enabled != true) {
            throw ru.mephi.common.error
                .ApiException(HttpStatus.FORBIDDEN, "User disabled")
        }
        return id
    }

    @GetMapping("/api/bookings/recommend", "/booking/recommend")
    fun recommend(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam startDate: java.time.LocalDate,
        @RequestParam endDate: java.time.LocalDate,
        @RequestParam(required = false) hotelId: Long?,
    ): List<HotelRoom> {
        user(jwt)
        return service.recommend(startDate, endDate, hotelId, jwt.tokenValue)
    }

    @PostMapping("/booking", "/api/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestBody input: BookingInput,
    ) = service.create(user(jwt), input, jwt.tokenValue)

    @GetMapping("/bookings", "/api/bookings")
    fun history(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(defaultValue = "0") @Min(0) page: Int,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) size: Int,
    ) = tx.history(user(jwt), page, size)

    @GetMapping("/booking/{id}", "/api/bookings/{id}")
    fun get(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
    ) = tx.get(id, user(jwt))

    @DeleteMapping("/booking/{id}", "/api/bookings/{id}")
    fun cancel(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
    ) = service.cancel(user(jwt), id)
}
