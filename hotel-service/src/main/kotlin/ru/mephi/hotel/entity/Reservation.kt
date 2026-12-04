package ru.mephi.hotel.entity

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import java.time.LocalDate
import java.util.*

@Entity
@Table(name = "room_reservations", indexes = [Index(columnList = "roomId,active,startDate,endDate")])
class Reservation(
    @Id var bookingId: UUID = UUID.randomUUID(),
    var roomId: Long = 0,
    var startDate: LocalDate? = null,
    var endDate: LocalDate? = null,
    var active: Boolean = true,
)
