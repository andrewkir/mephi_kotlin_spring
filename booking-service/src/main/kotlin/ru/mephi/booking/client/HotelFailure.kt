package ru.mephi.booking.client

class HotelFailure(
    val conflict: Boolean,
    message: String,
    cause: Throwable? = null,
    val status: Int = if (conflict) 409 else 503,
) : RuntimeException(message, cause)
