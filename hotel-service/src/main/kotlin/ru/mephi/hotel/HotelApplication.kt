package ru.mephi.hotel

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication(scanBasePackages = ["ru.mephi.hotel", "ru.mephi.common"])
@EnableScheduling
class HotelApplication

fun main(args: Array<String>) {
    runApplication<HotelApplication>(*args)
}
