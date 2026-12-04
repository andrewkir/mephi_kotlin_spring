package ru.mephi.hotel.controller

import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.enums.ParameterIn
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.*
import ru.mephi.common.idempotency.IdempotentWrite
import ru.mephi.hotel.dto.HotelInput
import ru.mephi.hotel.dto.ReleaseInput
import ru.mephi.hotel.dto.RoomInput
import ru.mephi.hotel.dto.SlotInput
import ru.mephi.hotel.service.HotelService
import java.time.LocalDate

@RestController
@Validated
@PreAuthorize("hasAnyRole('USER', 'ADMIN')")
class HotelController(
    private val service: HotelService,
) {
    @GetMapping("/api/hotels")
    fun hotels(
        @RequestParam(defaultValue = "0") @Min(0) page: Int,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) size: Int,
        @RequestParam(required = false) query: String?,
    ) = service.hotels(page, size, query)

    @GetMapping("/api/hotels/{id}")
    fun hotel(
        @PathVariable id: Long,
    ) = service.hotel(id)

    @PostMapping("/api/hotels")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun createHotel(
        @Valid @RequestBody input: HotelInput,
    ) = service.createHotel(input)

    @PutMapping("/api/hotels/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun updateHotel(
        @PathVariable id: Long,
        @Valid @RequestBody input: HotelInput,
    ) = service.updateHotel(id, input)

    @DeleteMapping("/api/hotels/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun deleteHotel(
        @PathVariable id: Long,
    ) = service.deleteHotel(id)

    @PostMapping("/api/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun createRoom(
        @Valid @RequestBody input: RoomInput,
    ) = service.createRoom(input)

    @PutMapping("/api/rooms/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun updateRoom(
        @PathVariable id: Long,
        @Valid @RequestBody input: RoomInput,
    ) = service.updateRoom(id, input)

    @DeleteMapping("/api/rooms/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun deleteRoom(
        @PathVariable id: Long,
    ) = service.deleteRoom(id)

    @GetMapping("/api/rooms/{id}")
    fun room(
        @PathVariable id: Long,
    ) = service.room(id)

    @GetMapping("/api/rooms")
    fun rooms(
        @RequestParam startDate: LocalDate,
        @RequestParam endDate: LocalDate,
        @RequestParam(required = false) hotelId: Long?,
    ) = service.free(startDate, endDate, hotelId, false)

    @GetMapping("/api/rooms/recommend")
    fun recommend(
        @RequestParam startDate: LocalDate,
        @RequestParam endDate: LocalDate,
        @RequestParam(required = false) hotelId: Long?,
    ) = service.free(startDate, endDate, hotelId, true)

    @GetMapping("/api/rooms/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    fun stats(
        @RequestParam startDate: LocalDate,
        @RequestParam endDate: LocalDate,
    ) = service.stats(startDate, endDate)

    @PostMapping("/api/rooms/{id}/confirm-availability")
    @PreAuthorize("hasRole('INTERNAL')")
    fun confirm(
        @PathVariable id: Long,
        @RequestBody input: SlotInput,
    ) = service.confirm(id, input)

    @PostMapping("/api/rooms/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('INTERNAL')")
    fun release(
        @PathVariable id: Long,
        @RequestBody input: ReleaseInput,
    ) = service.release(id, input.bookingId)
}
