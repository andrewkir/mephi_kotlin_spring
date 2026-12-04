package ru.mephi.hotel.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive

data class RoomInput(
    @field:Positive val hotelId: Long,
    @field:NotBlank val number: String,
    val available: Boolean = true,
)
