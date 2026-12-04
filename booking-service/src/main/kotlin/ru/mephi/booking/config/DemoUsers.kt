package ru.mephi.booking.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component
import ru.mephi.booking.dto.CreateUser
import ru.mephi.booking.entity.Role
import ru.mephi.booking.repository.UserRepository
import ru.mephi.booking.service.UserService

@Component
class DemoUsers(
    private val service: UserService,
    private val users: UserRepository,
    @Value("\${demo.enabled:true}") private val enabled: Boolean,
) : ApplicationRunner {
    override fun run(args: ApplicationArguments) {
        if (!enabled || users.count() > 0) return
        service.create(CreateUser("admin", "Admin12345!", Role.ADMIN))
        service.create(CreateUser("alice", "User12345!"))
        service.create(CreateUser("bob", "User12345!"))
    }
}
