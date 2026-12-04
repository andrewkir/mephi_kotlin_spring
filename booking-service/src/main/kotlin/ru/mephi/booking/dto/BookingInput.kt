package ru.mephi.booking.dto

import java.time.LocalDate
import java.util.*

data class BookingInput(
    val requestId: UUID,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val autoSelect: Boolean = false,
    val roomId: Long? = null,
    val hotelId: Long? = null,
)
