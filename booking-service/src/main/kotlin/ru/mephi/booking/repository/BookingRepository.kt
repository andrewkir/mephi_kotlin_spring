package ru.mephi.booking.repository

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import ru.mephi.booking.entity.Booking
import java.time.Instant
import java.util.*

interface BookingRepository : JpaRepository<Booking, UUID> {
    fun findByRequestId(requestId: UUID): Booking?

    fun findAllByUserId(
        userId: Long,
        pageable: Pageable,
    ): Page<Booking>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    fun locked(id: UUID): Booking?

    @Query("select b.id from Booking b where (b.status = ru.mephi.booking.entity.BookingStatus.PENDING and b.createdAt < :cutoff) or b.compensationNeeded = true")
    fun recoveryIds(cutoff: Instant): List<UUID>
}
