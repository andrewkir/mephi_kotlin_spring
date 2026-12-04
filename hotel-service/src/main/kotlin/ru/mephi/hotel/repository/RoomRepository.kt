package ru.mephi.hotel.repository

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import ru.mephi.hotel.entity.Room
import java.time.LocalDate

interface RoomRepository : JpaRepository<Room, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.id = :id")
    fun locked(id: Long): Room?

    @Query("select r from Room r where r.available = true and (:hotelId is null or r.hotel.id = :hotelId) and not exists (select s from Reservation s where s.roomId = r.id and s.active = true and s.startDate < :end and s.endDate > :start)")
    fun free(
        start: LocalDate,
        end: LocalDate,
        hotelId: Long?,
    ): List<Room>
}
