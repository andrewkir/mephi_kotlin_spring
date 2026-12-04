package ru.mephi.booking.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import ru.mephi.booking.entity.Role

data class CreateUser(
    @field:NotBlank @field:Size(min = 3, max = 60) val username: String,
    @field:Size(min = 8, max = 72) val password: String,
    val role: Role = Role.USER,
)
