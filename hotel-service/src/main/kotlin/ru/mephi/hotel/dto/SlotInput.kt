package ru.mephi.hotel.dto

import java.time.LocalDate
import java.util.*

data class SlotInput(
    val bookingId: UUID,
    val startDate: LocalDate,
    val endDate: LocalDate,
)
