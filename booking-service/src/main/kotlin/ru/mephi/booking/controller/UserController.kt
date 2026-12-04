package ru.mephi.booking.controller

import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.enums.ParameterIn
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import ru.mephi.booking.dto.CreateUser
import ru.mephi.booking.dto.Credentials
import ru.mephi.booking.dto.UpdateUser
import ru.mephi.booking.service.UserService
import ru.mephi.common.idempotency.IdempotentWrite

@RestController
@RequestMapping("/user", "/api/users")
class UserController(
    private val service: UserService,
) {
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun register(
        @Valid @RequestBody input: Credentials,
    ) = service.register(input)

    @PostMapping("/auth")
    fun auth(
        @Valid @RequestBody input: Credentials,
    ) = service.auth(input)

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun create(
        @Valid @RequestBody input: CreateUser,
    ) = service.create(input)

    @PatchMapping
    @PreAuthorize("hasRole('ADMIN')")
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun update(
        @Valid @RequestBody input: UpdateUser,
    ) = service.update(input)

    @DeleteMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @IdempotentWrite
    @Parameter(name = "Idempotency-Key", required = true, `in` = ParameterIn.HEADER, description = "UUID; reuse for retries of the same operation")
    fun delete(
        @RequestParam id: Long,
    ) = service.delete(id)

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun list(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ) = service.list(page, size.coerceIn(1, 100))
}
