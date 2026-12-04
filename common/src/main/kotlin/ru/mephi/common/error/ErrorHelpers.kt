package ru.mephi.common.error

import org.springframework.http.HttpStatus

fun missing(message: String): Nothing = throw ApiException(HttpStatus.NOT_FOUND, message)

fun conflict(message: String): Nothing = throw ApiException(HttpStatus.CONFLICT, message)
