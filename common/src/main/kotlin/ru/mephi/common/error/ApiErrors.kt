package ru.mephi.common.error

import org.slf4j.MDC
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import ru.mephi.common.dto.ErrorDto

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler(ApiException::class)
    fun api(e: ApiException) = ResponseEntity.status(e.status).body(ErrorDto(e.status.name, e.message, MDC.get("traceId")))

    @ExceptionHandler(
        MethodArgumentNotValidException::class,
        jakarta.validation.ConstraintViolationException::class,
        org.springframework.web.method.annotation.HandlerMethodValidationException::class,
        org.springframework.http.converter.HttpMessageNotReadableException::class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException::class,
        org.springframework.web.bind.MissingServletRequestParameterException::class,
        IllegalArgumentException::class,
    )
    fun invalid(e: Exception): ResponseEntity<ErrorDto> {
        val message =
            if (e is MethodArgumentNotValidException) {
                e.bindingResult.fieldErrors.joinToString("; ") { "${it.field}: ${it.defaultMessage}" }
            } else {
                "Invalid request parameters or JSON body"
            }
        return ResponseEntity.badRequest().body(ErrorDto("BAD_REQUEST", message, MDC.get("traceId")))
    }

    @ExceptionHandler(
        org.springframework.dao.DataIntegrityViolationException::class,
        org.springframework.dao.PessimisticLockingFailureException::class,
    )
    fun collision(e: Exception) = ResponseEntity.status(409).body(ErrorDto("CONFLICT", "Concurrent update or related records exist", MDC.get("traceId")))

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException::class)
    fun forbidden(e: Exception) = ResponseEntity.status(403).body(ErrorDto("FORBIDDEN", "Access denied", MDC.get("traceId")))

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException::class)
    fun notFound(e: Exception) = ResponseEntity.status(404).body(ErrorDto("NOT_FOUND", "Endpoint not found", MDC.get("traceId")))

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException::class)
    fun method(e: Exception) = ResponseEntity.status(405).body(ErrorDto("METHOD_NOT_ALLOWED", "Method not allowed", MDC.get("traceId")))

    @ExceptionHandler(Exception::class)
    fun unexpected(e: Exception): ResponseEntity<ErrorDto> {
        org.slf4j.LoggerFactory
            .getLogger(javaClass)
            .error("event=unexpected_error", e)
        return ResponseEntity.internalServerError().body(ErrorDto("INTERNAL_SERVER_ERROR", "Unexpected server error", MDC.get("traceId")))
    }
}
