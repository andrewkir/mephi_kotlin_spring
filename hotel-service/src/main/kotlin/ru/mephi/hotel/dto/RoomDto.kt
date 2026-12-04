package ru.mephi.hotel.dto

data class RoomDto(
    val id: Long,
    val hotelId: Long,
    val number: String,
    val available: Boolean,
    val timesBooked: Long,
)
