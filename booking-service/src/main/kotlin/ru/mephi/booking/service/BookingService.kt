package ru.mephi.booking.service

import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import ru.mephi.booking.client.HotelFailure
import ru.mephi.booking.client.HotelPort
import ru.mephi.booking.dto.BookingDto
import ru.mephi.booking.dto.BookingInput
import ru.mephi.booking.dto.HotelRoom
import ru.mephi.booking.dto.SlotCommand
import ru.mephi.booking.entity.BookingStatus
import ru.mephi.common.error.ApiException
import ru.mephi.common.error.conflict
import ru.mephi.common.validation.validateDates
import java.time.LocalDate
import java.util.*

@Service
class BookingService(
    private val tx: BookingTransactions,
    private val hotel: HotelPort,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun recommend(
        start: LocalDate,
        end: LocalDate,
        hotelId: Long?,
        bearer: String,
    ): List<HotelRoom> {
        validateDates(start, end)
        try {
            return hotel.recommend(start, end, hotelId, bearer).sortedWith(compareBy<HotelRoom> { it.timesBooked }.thenBy { it.id })
        } catch (e: HotelFailure) {
            throw ApiException(HttpStatus.valueOf(e.status), e.message ?: "Hotel unavailable")
        }
    }

    fun create(
        userId: Long,
        input: BookingInput,
        bearer: String,
    ): BookingDto {
        val started = tx.start(userId, input)
        if (!started.created) {
            started.booking.failureStatus?.let { throw ApiException(HttpStatus.valueOf(it), started.booking.failureReason ?: "Booking failed") }
            return started.booking
        }
        val id = started.booking.id
        val previousBookingId = MDC.get("bookingId")
        MDC.put("bookingId", id.toString())
        try {
            val candidates = if (input.autoSelect) hotel.recommend(input.startDate, input.endDate, input.hotelId, bearer).map { it.id } else listOf(input.roomId!!)
            if (candidates.isEmpty()) conflict("No available rooms")
            for (roomId in candidates) {
                if (!tx.assign(id, roomId)) return tx.get(id)
                try {
                    hotel.confirm(roomId, SlotCommand(id, input.startDate, input.endDate))
                } catch (e: HotelFailure) {
                    if (e.conflict && input.autoSelect) continue
                    throw e
                }
                val result = tx.confirm(id)
                if (result.status == BookingStatus.CANCELLED) compensate(result)
                return tx.get(id)
            }
            conflict("No available rooms after concurrent reservations")
        } catch (e: Exception) {
            val status =
                when (e) {
                    is ApiException -> e.status
                    is HotelFailure -> HttpStatus.valueOf(e.status)
                    else -> HttpStatus.SERVICE_UNAVAILABLE
                }
            val message = if (status == HttpStatus.SERVICE_UNAVAILABLE) "Hotel unavailable; booking cancelled" else e.message ?: "Booking failed"
            compensate(tx.cancel(id, message, failureStatus = status.value()))
            throw ApiException(status, message)
        } finally {
            if (previousBookingId == null) MDC.remove("bookingId") else MDC.put("bookingId", previousBookingId)
        }
    }

    fun cancel(
        userId: Long,
        id: UUID,
    ): BookingDto {
        compensate(tx.cancel(id, "Cancelled by user", userId))
        return tx.get(id, userId)
    }

    fun compensate(booking: BookingDto) {
        if (!booking.compensationNeeded || booking.roomId == null) return
        val previousBookingId = MDC.get("bookingId")
        MDC.put("bookingId", booking.id.toString())
        try {
            hotel.release(booking.roomId, booking.id)
            tx.compensated(booking.id)
            log.info("event=compensation_succeeded bookingId={}", booking.id)
        } catch (e: Exception) {
            log.warn("event=compensation_deferred bookingId={} cause={}", booking.id, e.message)
        } finally {
            if (previousBookingId == null) MDC.remove("bookingId") else MDC.put("bookingId", previousBookingId)
        }
    }
}
