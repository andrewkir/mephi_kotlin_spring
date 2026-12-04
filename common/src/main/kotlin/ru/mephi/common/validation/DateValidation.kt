package ru.mephi.common.validation

import org.springframework.http.HttpStatus
import ru.mephi.common.error.ApiException
import java.time.LocalDate

fun validateDates(
    start: LocalDate,
    end: LocalDate,
) {
    if (!start.isBefore(end) || start.isBefore(LocalDate.now())) {
        throw ApiException(HttpStatus.BAD_REQUEST, "Dates must satisfy today <= startDate < endDate")
    }
}
