package ru.mephi.common.security

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import ru.mephi.common.dto.ErrorDto

fun securityError(
    mapper: ObjectMapper,
    response: HttpServletResponse,
    status: Int,
) {
    response.status = status
    response.contentType = "application/json"
    mapper.writeValue(response.outputStream, ErrorDto(if (status == 401) "UNAUTHORIZED" else "FORBIDDEN", if (status == 401) "Authentication required" else "Access denied", MDC.get("traceId")))
}
