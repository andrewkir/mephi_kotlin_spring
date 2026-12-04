package ru.mephi.hotel.mapper

import ru.mephi.hotel.dto.HotelDto
import ru.mephi.hotel.dto.RoomDto
import ru.mephi.hotel.entity.Hotel
import ru.mephi.hotel.entity.Room

fun Hotel.dto() = HotelDto(id, name, address)

fun Room.dto() = RoomDto(id, hotel.id, number, available, timesBooked)
