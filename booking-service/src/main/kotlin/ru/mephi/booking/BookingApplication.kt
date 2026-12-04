package ru.mephi.booking

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication(scanBasePackages = ["ru.mephi.booking", "ru.mephi.common"])
@EnableScheduling
class BookingApplication

fun main(args: Array<String>) {
    runApplication<BookingApplication>(*args)
}
