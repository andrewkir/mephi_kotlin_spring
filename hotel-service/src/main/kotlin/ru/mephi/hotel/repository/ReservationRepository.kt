package ru.mephi.hotel.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import ru.mephi.hotel.entity.Reservation
import java.time.LocalDate
import java.util.*

interface ReservationRepository : JpaRepository<Reservation, UUID> {
    @Modifying
    @Query(
        value = "insert into room_reservations (booking_id, room_id, start_date, end_date, active) values (:bookingId, :roomId, :startDate, :endDate, :active)",
        nativeQuery = true,
    )
    fun insert(
        bookingId: UUID,
        roomId: Long,
        startDate: LocalDate?,
        endDate: LocalDate?,
        active: Boolean,
    )

    @Query("select count(s) > 0 from Reservation s where s.roomId = :roomId and s.active = true and s.startDate < :end and s.endDate > :start")
    fun overlaps(
        roomId: Long,
        start: LocalDate,
        end: LocalDate,
    ): Boolean

    fun findAllByRoomIdAndActiveTrue(roomId: Long): List<Reservation>
}
