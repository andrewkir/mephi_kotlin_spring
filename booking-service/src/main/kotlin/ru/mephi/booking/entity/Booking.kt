package ru.mephi.booking.entity

import jakarta.persistence.*
import java.time.Instant
import java.time.LocalDate
import java.util.*

@Entity
@Table(name = "bookings", uniqueConstraints = [UniqueConstraint(columnNames = ["requestId"])], indexes = [Index(columnList = "user_id,createdAt"), Index(columnList = "status,compensationNeeded,createdAt")])
class Booking(
    @Id var id: UUID = UUID.randomUUID(),
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id") var user: User = User(),
    @Column(nullable = false) var requestId: UUID = UUID.randomUUID(),
    var roomId: Long? = null,
    var requestedRoomId: Long? = null,
    var hotelId: Long? = null,
    var autoSelect: Boolean = false,
    var startDate: LocalDate = LocalDate.now(),
    var endDate: LocalDate = LocalDate.now().plusDays(1),
    @Enumerated(EnumType.STRING) var status: BookingStatus = BookingStatus.PENDING,
    var createdAt: Instant = Instant.now(),
    var compensationNeeded: Boolean = false,
    var failureReason: String? = null,
    var failureStatus: Int? = null,
)
