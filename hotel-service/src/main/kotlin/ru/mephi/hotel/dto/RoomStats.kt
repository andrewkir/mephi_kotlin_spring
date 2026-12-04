package ru.mephi.hotel.dto

data class RoomStats(
    val roomId: Long,
    val timesBooked: Long,
    val bookedNights: Long,
    val occupancyPercent: Double,
)
