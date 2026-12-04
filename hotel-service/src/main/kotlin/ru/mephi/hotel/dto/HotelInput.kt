package ru.mephi.hotel.dto

import jakarta.validation.constraints.NotBlank

data class HotelInput(
    @field:NotBlank val name: String,
    @field:NotBlank val address: String,
)
