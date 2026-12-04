package ru.mephi.hotel.service

import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.mephi.common.error.ApiException
import ru.mephi.common.error.conflict
import ru.mephi.common.error.missing
import ru.mephi.common.validation.validateDates
import ru.mephi.hotel.dto.*
import ru.mephi.hotel.entity.Hotel
import ru.mephi.hotel.entity.Room
import ru.mephi.hotel.mapper.dto
import ru.mephi.hotel.repository.HotelRepository
import ru.mephi.hotel.repository.ReservationRepository
import ru.mephi.hotel.repository.RoomRepository
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.*

@Service
@Transactional
class HotelService(
    private val hotels: HotelRepository,
    private val rooms: RoomRepository,
    private val reservations: ReservationRepository,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun createHotel(input: HotelInput) = hotels.save(Hotel(input.name, input.address)).dto()

    fun updateHotel(
        id: Long,
        input: HotelInput,
    ): HotelDto {
        val hotel = hotels.findById(id).orElseThrow { ApiException(HttpStatus.NOT_FOUND, "Hotel not found") }
        hotel.name = input.name
        hotel.address = input.address
        return hotel.dto()
    }

    fun deleteHotel(id: Long) {
        if (!hotels.existsById(id)) missing("Hotel not found")
        hotels.deleteById(id)
        hotels.flush()
    }

    @Transactional(readOnly = true)
    fun hotels(
        page: Int,
        size: Int,
        query: String?,
    ): Page<HotelDto> {
        val pageable = PageRequest.of(page, size, Sort.by("id"))
        val result = if (query.isNullOrBlank()) hotels.findAll(pageable) else hotels.search(query, pageable)
        return result.map { it.dto() }
    }

    @Transactional(readOnly = true)
    fun hotel(id: Long) = hotels.findById(id).orElseThrow { ApiException(HttpStatus.NOT_FOUND, "Hotel not found") }.dto()

    fun createRoom(input: RoomInput) = rooms.save(Room(hotels.findById(input.hotelId).orElseThrow { ApiException(HttpStatus.NOT_FOUND, "Hotel not found") }, input.number, input.available)).dto()

    fun updateRoom(
        id: Long,
        input: RoomInput,
    ): RoomDto {
        val room = rooms.locked(id) ?: missing("Room not found")
        room.hotel = hotels.findById(input.hotelId).orElseThrow { ApiException(HttpStatus.NOT_FOUND, "Hotel not found") }
        room.number = input.number
        room.available = input.available
        return room.dto()
    }

    fun deleteRoom(id: Long) {
        val room = rooms.locked(id) ?: missing("Room not found")
        if (reservations.findAllByRoomIdAndActiveTrue(id).isNotEmpty()) conflict("Room has reservations")
        rooms.delete(room)
    }

    @Transactional(readOnly = true)
    fun room(id: Long) = (rooms.findById(id).orElseThrow { ApiException(HttpStatus.NOT_FOUND, "Room not found") }).dto()

    @Transactional(readOnly = true)
    fun free(
        start: LocalDate,
        end: LocalDate,
        hotelId: Long?,
        recommend: Boolean,
    ): List<RoomDto> {
        validateDates(start, end)
        val free = rooms.free(start, end, hotelId)
        val sorted =
            if (recommend) {
                free.sortedWith(compareBy<Room> { it.timesBooked }.thenBy { it.id })
            } else {
                free.sortedBy { it.id }
            }
        return sorted.map { it.dto() }
    }

    fun confirm(
        id: Long,
        input: SlotInput,
    ): RoomDto {
        val room = rooms.locked(id) ?: missing("Room not found")
        val previous = reservations.findById(input.bookingId).orElse(null)
        if (previous != null) {
            if (previous.roomId != id || !previous.active || previous.startDate != input.startDate || previous.endDate != input.endDate) conflict("Reservation already released or payload differs")
            return room.dto()
        }
        validateDates(input.startDate, input.endDate)
        if (!room.available || reservations.overlaps(id, input.startDate, input.endDate)) conflict("Room unavailable on requested dates")
        reservations.insert(input.bookingId, id, input.startDate, input.endDate, active = true)
        room.timesBooked++
        log.info("event=slot_confirmed bookingId={} roomId={}", input.bookingId, id)
        return room.dto()
    }

    fun release(
        id: Long,
        bookingId: UUID,
    ) {
        val room = rooms.locked(id) ?: missing("Room not found")
        val reservation = reservations.findById(bookingId).orElse(null)
        if (reservation == null) {
            reservations.insert(bookingId, id, null, null, active = false)
        } else {
            if (reservation.roomId != id) conflict("Reservation belongs to another room")
            if (reservation.active) {
                reservation.active = false
                room.timesBooked--
            }
        }
        log.info("event=slot_released bookingId={} roomId={}", bookingId, id)
    }

    @Transactional(readOnly = true)
    fun stats(
        start: LocalDate,
        end: LocalDate,
    ): List<RoomStats> {
        if (!start.isBefore(end)) throw ApiException(HttpStatus.BAD_REQUEST, "startDate must precede endDate")
        val nights = ChronoUnit.DAYS.between(start, end)
        return rooms.findAll(Sort.by("id")).map { room ->
            val booked =
                reservations.findAllByRoomIdAndActiveTrue(room.id).sumOf { slot ->
                    val from = maxOf(start, slot.startDate!!)
                    val to = minOf(end, slot.endDate!!)
                    maxOf(0L, ChronoUnit.DAYS.between(from, to))
                }
            RoomStats(room.id, room.timesBooked, booked, booked * 100.0 / nights)
        }
    }
}
