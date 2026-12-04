package ru.mephi.hotel.entity

import jakarta.persistence.*

@Entity
@Table(name = "hotels")
class Hotel(
    @Column(nullable = false) var name: String = "",
    @Column(nullable = false) var address: String = "",
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)
