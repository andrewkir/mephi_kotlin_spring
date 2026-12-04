package ru.mephi.hotel.entity

import jakarta.persistence.*

@Entity
@Table(name = "rooms", uniqueConstraints = [UniqueConstraint(columnNames = ["hotel_id", "number"])], indexes = [Index(columnList = "timesBooked,id")])
class Room(
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "hotel_id") var hotel: Hotel = Hotel(),
    @Column(nullable = false) var number: String = "",
    var available: Boolean = true,
    var timesBooked: Long = 0,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)
