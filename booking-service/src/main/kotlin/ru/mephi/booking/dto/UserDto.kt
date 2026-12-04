package ru.mephi.booking.dto

import ru.mephi.booking.entity.Role

data class UserDto(
    val id: Long,
    val username: String,
    val role: Role,
    val enabled: Boolean,
)
