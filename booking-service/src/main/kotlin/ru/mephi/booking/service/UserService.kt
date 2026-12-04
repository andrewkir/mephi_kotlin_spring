package ru.mephi.booking.service

import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.mephi.booking.dto.*
import ru.mephi.booking.entity.User
import ru.mephi.booking.mapper.dto
import ru.mephi.booking.repository.UserRepository
import ru.mephi.common.error.ApiException
import ru.mephi.common.error.conflict
import ru.mephi.common.error.missing
import ru.mephi.common.security.TokenIssuer

@Service
@Transactional
class UserService(
    private val users: UserRepository,
    private val passwords: PasswordEncoder,
    private val tokens: TokenIssuer,
) {
    fun create(input: CreateUser): UserDto {
        if (users.findByUsername(input.username) != null) conflict("Username already exists")
        return users.saveAndFlush(User(input.username, passwords.encode(input.password), input.role)).dto()
    }

    fun register(input: Credentials): TokenDto {
        val user = create(CreateUser(input.username, input.password))
        return TokenDto(tokens.issue(user.id.toString(), user.role.name))
    }

    @Transactional(readOnly = true)
    fun auth(input: Credentials): TokenDto {
        val user = users.findByUsername(input.username)
        if (user == null || !user.enabled || !passwords.matches(input.password, user.password)) throw ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials")
        return TokenDto(tokens.issue(user.id.toString(), user.role.name))
    }

    fun update(input: UpdateUser): UserDto {
        val user = users.locked(input.id) ?: missing("User not found")
        input.username?.let {
            if (it.isBlank()) throw ApiException(HttpStatus.BAD_REQUEST, "Username cannot be blank")
            user.username = it
        }
        input.password?.let { user.password = passwords.encode(it) }
        input.role?.let { user.role = it }
        users.flush()
        return user.dto()
    }

    fun delete(id: Long) {
        val user = users.locked(id) ?: missing("User not found")
        user.enabled = false
    }

    @Transactional(readOnly = true)
    fun list(
        page: Int,
        size: Int,
    ) = users
        .findAll(
            org.springframework.data.domain.PageRequest
                .of(page, size),
        ).map { it.dto() }
}
