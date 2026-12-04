package ru.mephi.common.dto

import java.time.Instant

data class ErrorDto(
    val code: String,
    val message: String,
    val traceId: String?,
    val timestamp: Instant = Instant.now(),
)
