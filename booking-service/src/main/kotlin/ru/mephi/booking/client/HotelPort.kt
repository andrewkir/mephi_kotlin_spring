package ru.mephi.booking.client

import ru.mephi.booking.dto.HotelRoom
import ru.mephi.booking.dto.SlotCommand
import java.time.LocalDate
import java.util.*

interface HotelPort {
    fun recommend(
        start: LocalDate,
        end: LocalDate,
        hotelId: Long?,
        bearer: String,
    ): List<HotelRoom>

    fun confirm(
        roomId: Long,
        command: SlotCommand,
    )

    fun release(
        roomId: Long,
        bookingId: UUID,
    )
}
