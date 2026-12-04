package ru.mephi.booking.dto

import ru.mephi.booking.entity.BookingStatus
import java.time.Instant
import java.time.LocalDate
import java.util.*

data class BookingDto(
    val id: UUID,
    val requestId: UUID,
    val userId: Long,
    val roomId: Long?,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val status: BookingStatus,
    val createdAt: Instant,
    val compensationNeeded: Boolean,
    val failureReason: String?,
    val failureStatus: Int? = null,
)
