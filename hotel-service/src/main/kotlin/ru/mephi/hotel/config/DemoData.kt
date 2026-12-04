package ru.mephi.hotel.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import ru.mephi.hotel.entity.Hotel
import ru.mephi.hotel.entity.Room
import ru.mephi.hotel.repository.HotelRepository
import ru.mephi.hotel.repository.RoomRepository

@Component
class DemoData(
    private val hotels: HotelRepository,
    private val rooms: RoomRepository,
    @Value("\${demo.enabled:true}") private val enabled: Boolean,
) : ApplicationRunner {
    @Transactional
    override fun run(args: ApplicationArguments) {
        if (!enabled || hotels.count() > 0) return
        val first = hotels.save(Hotel("National Hotel", "15/1 Mokhovaya Str. Bld. 1"))
        val second = hotels.save(Hotel("Riverside", "Moscow, Riverside 10"))
        rooms.saveAll(listOf(Room(first, "101"), Room(first, "102"), Room(first, "103"), Room(first, "104", false), Room(second, "201"), Room(second, "202")))
    }
}
