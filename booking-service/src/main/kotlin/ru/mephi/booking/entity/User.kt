package ru.mephi.booking.entity

import jakarta.persistence.*

@Entity
@Table(name = "users", uniqueConstraints = [UniqueConstraint(columnNames = ["username"])])
class User(
    @Column(nullable = false) var username: String = "",
    @Column(nullable = false) var password: String = "",
    @Enumerated(EnumType.STRING) var role: Role = Role.USER,
    var enabled: Boolean = true,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)
