package ru.mephi.booking.service

import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.mephi.booking.dto.BookingDto
import ru.mephi.booking.dto.BookingInput
import ru.mephi.booking.dto.StartedBooking
import ru.mephi.booking.entity.Booking
import ru.mephi.booking.entity.BookingStatus
import ru.mephi.booking.mapper.dto
import ru.mephi.booking.repository.BookingRepository
import ru.mephi.booking.repository.UserRepository
import ru.mephi.common.error.ApiException
import ru.mephi.common.error.conflict
import ru.mephi.common.error.missing
import ru.mephi.common.validation.validateDates
import java.time.Instant
import java.util.*

@Service
@Transactional
class BookingTransactions(
    private val bookings: BookingRepository,
    private val users: UserRepository,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun start(
        userId: Long,
        input: BookingInput,
    ): StartedBooking {
        val user = users.locked(userId) ?: missing("User not found")
        if (!user.enabled) throw ApiException(HttpStatus.FORBIDDEN, "User disabled")
        val existing = bookings.findByRequestId(input.requestId)
        if (existing != null) {
            val requestedRoomId = if (input.autoSelect) null else input.roomId
            val samePayload =
                existing.user.id == userId &&
                    existing.startDate == input.startDate &&
                    existing.endDate == input.endDate &&
                    existing.autoSelect == input.autoSelect &&
                    existing.requestedRoomId == requestedRoomId &&
                    existing.hotelId == input.hotelId
            if (!samePayload) conflict("requestId was used with a different payload")
            return StartedBooking(existing.dto(), false)
        }
        validateDates(input.startDate, input.endDate)
        if (!input.autoSelect && (input.roomId == null || input.roomId <= 0)) throw ApiException(HttpStatus.BAD_REQUEST, "roomId is required when autoSelect=false")
        if (input.hotelId != null && input.hotelId <= 0) throw ApiException(HttpStatus.BAD_REQUEST, "hotelId must be positive")
        val booking = bookings.saveAndFlush(Booking(user = user, requestId = input.requestId, requestedRoomId = if (input.autoSelect) null else input.roomId, hotelId = input.hotelId, autoSelect = input.autoSelect, startDate = input.startDate, endDate = input.endDate))
        log.info("event=booking_pending bookingId={} requestId={}", booking.id, input.requestId)
        return StartedBooking(booking.dto(), true)
    }

    fun assign(
        id: UUID,
        roomId: Long,
    ): Boolean {
        val booking = bookings.locked(id) ?: missing("Booking not found")
        if (booking.status != BookingStatus.PENDING) return false
        booking.roomId = roomId
        return true
    }

    fun confirm(id: UUID): BookingDto {
        val booking = bookings.locked(id) ?: missing("Booking not found")
        if (booking.status == BookingStatus.PENDING) {
            booking.status = BookingStatus.CONFIRMED
            log.info("event=booking_confirmed bookingId={}", id)
        }
        return booking.dto()
    }

    fun cancel(
        id: UUID,
        reason: String,
        userId: Long? = null,
        failureStatus: Int? = null,
    ): BookingDto {
        val booking = bookings.locked(id) ?: missing("Booking not found")
        if (userId != null && booking.user.id != userId) missing("Booking not found")
        if (booking.status != BookingStatus.CANCELLED) {
            booking.status = BookingStatus.CANCELLED
            booking.failureReason = reason.take(255)
            booking.failureStatus = failureStatus
            booking.compensationNeeded = booking.roomId != null
            log.info("event=booking_cancelled bookingId={} reason={}", id, reason)
        }
        return booking.dto()
    }

    fun recoverable(
        id: UUID,
        cutoff: Instant,
    ): BookingDto? {
        val booking = bookings.locked(id) ?: return null
        if (booking.status == BookingStatus.CANCELLED) return booking.dto()
        if (booking.status != BookingStatus.PENDING || !booking.createdAt.isBefore(cutoff)) return null
        return cancel(id, "Recovery of interrupted booking", failureStatus = 503)
    }

    fun compensated(id: UUID) {
        bookings.locked(id)?.let { if (it.status == BookingStatus.CANCELLED) it.compensationNeeded = false }
    }

    @Transactional(readOnly = true)
    fun get(
        id: UUID,
        userId: Long? = null,
    ): BookingDto {
        val booking = bookings.findById(id).orElseThrow { ApiException(HttpStatus.NOT_FOUND, "Booking not found") }
        if (userId != null && booking.user.id != userId) missing("Booking not found")
        return booking.dto()
    }

    @Transactional(readOnly = true)
    fun history(
        userId: Long,
        page: Int,
        size: Int,
    ) = bookings.findAllByUserId(userId, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))).map { it.dto() }

    @Transactional(readOnly = true)
    fun recoveryIds(cutoff: Instant) = bookings.recoveryIds(cutoff)
}
