package ru.mephi.booking.dto

data class HotelRoom(
    val id: Long,
    val hotelId: Long,
    val number: String,
    val available: Boolean,
    val timesBooked: Long,
)
