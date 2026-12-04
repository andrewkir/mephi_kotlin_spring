package ru.mephi.booking.mapper

import ru.mephi.booking.dto.BookingDto
import ru.mephi.booking.dto.UserDto
import ru.mephi.booking.entity.Booking
import ru.mephi.booking.entity.User

fun Booking.dto() = BookingDto(id, requestId, user.id, roomId, startDate, endDate, status, createdAt, compensationNeeded, failureReason, failureStatus)

fun User.dto() = UserDto(id, username, role, enabled)
