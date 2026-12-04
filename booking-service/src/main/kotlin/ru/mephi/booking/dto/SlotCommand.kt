package ru.mephi.booking.dto

import java.time.LocalDate
import java.util.*

data class SlotCommand(
    val bookingId: UUID,
    val startDate: LocalDate,
    val endDate: LocalDate,
)
