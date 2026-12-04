package ru.mephi.booking.dto

data class TokenDto(
    val token: String,
    val tokenType: String = "Bearer",
    val expiresIn: Long = 3600,
)
