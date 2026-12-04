package ru.mephi.booking.dto

data class StartedBooking(
    val booking: BookingDto,
    val created: Boolean,
)
