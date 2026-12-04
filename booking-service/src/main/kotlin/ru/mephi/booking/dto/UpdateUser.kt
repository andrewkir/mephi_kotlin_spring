package ru.mephi.booking.dto

import jakarta.validation.constraints.Size
import ru.mephi.booking.entity.Role

data class UpdateUser(
    val id: Long,
    @field:Size(min = 3, max = 60) val username: String? = null,
    @field:Size(min = 8, max = 72) val password: String? = null,
    val role: Role? = null,
)
