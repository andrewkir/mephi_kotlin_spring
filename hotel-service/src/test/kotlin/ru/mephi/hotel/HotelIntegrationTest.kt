package ru.mephi.hotel

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import ru.mephi.common.error.ApiException
import ru.mephi.common.security.TokenIssuer
import ru.mephi.hotel.dto.HotelInput
import ru.mephi.hotel.dto.RoomInput
import ru.mephi.hotel.dto.SlotInput
import ru.mephi.hotel.entity.Reservation
import ru.mephi.hotel.repository.HotelRepository
import ru.mephi.hotel.repository.ReservationRepository
import ru.mephi.hotel.repository.RoomRepository
import ru.mephi.hotel.service.HotelService
import java.time.LocalDate
import java.util.*
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest(properties = ["eureka.client.enabled=false", "demo.enabled=false"])
@AutoConfigureMockMvc
class HotelIntegrationTest {
    @Autowired lateinit var service: HotelService

    @Autowired lateinit var hotels: HotelRepository

    @Autowired lateinit var rooms: RoomRepository

    @Autowired lateinit var reservations: ReservationRepository

    @Autowired lateinit var mvc: MockMvc

    @Autowired lateinit var tokens: TokenIssuer
    private var roomId: Long = 0
    private val start = LocalDate.now().plusDays(10)
    private val end = start.plusDays(3)

    @BeforeEach fun setup() {
        reservations.deleteAll()
        rooms.deleteAll()
        hotels.deleteAll()
        val hotel = service.createHotel(HotelInput("Test", "Moscow"))
        roomId = service.createRoom(RoomInput(hotel.id, "101")).id
    }

    @Autowired lateinit var transactionManager: PlatformTransactionManager

    @Test fun `competing confirmation cannot overwrite a committed reservation`() {
        assertCrossRoomInsertConflict(active = true)
    }

    @Test fun `competing compensation cannot replace another room reservation with a tombstone`() {
        assertCrossRoomInsertConflict(active = false)
    }

    private fun assertCrossRoomInsertConflict(active: Boolean) {
        val otherRoom = service.createRoom(RoomInput(service.room(roomId).hotelId, "102")).id
        val slot = SlotInput(UUID.randomUUID(), start, end)
        val checked = CountDownLatch(1)
        val confirmed = CountDownLatch(1)
        val pool = Executors.newSingleThreadExecutor()
        try {
            val contender =
                pool.submit(
                    Callable {
                        assertThrows(DataIntegrityViolationException::class.java) {
                            TransactionTemplate(transactionManager).executeWithoutResult {
                                val room = rooms.locked(otherRoom)!!
                                assertTrue(reservations.findById(slot.bookingId).isEmpty)
                                checked.countDown()
                                assertTrue(confirmed.await(15, TimeUnit.SECONDS))
                                reservations.insert(slot.bookingId, otherRoom, start.takeIf { active }, end.takeIf { active }, active)
                                if (active) room.timesBooked++
                            }
                        }
                    },
                )
            assertTrue(checked.await(15, TimeUnit.SECONDS))
            service.confirm(roomId, slot)
            confirmed.countDown()
            contender.get(15, TimeUnit.SECONDS)

            val reservation = reservations.findById(slot.bookingId).orElseThrow()
            assertEquals(roomId, reservation.roomId)
            assertTrue(reservation.active)
            assertEquals(1L, reservations.count())
            assertEquals(1L, service.room(roomId).timesBooked)
            assertEquals(0L, service.room(otherRoom).timesBooked)

            repeat(2) { service.release(roomId, slot.bookingId) }
            assertFalse(reservations.findById(slot.bookingId).orElseThrow().active)
            assertEquals(0L, service.room(roomId).timesBooked)
            assertThrows(ApiException::class.java) { service.confirm(otherRoom, slot) }
        } finally {
            confirmed.countDown()
            pool.shutdownNow()
        }
    }

    @Test fun `parallel overlapping bookings have exactly one winner`() {
        val pool = Executors.newFixedThreadPool(8)
        val gate = CountDownLatch(1)
        try {
            val results =
                (1..8).map {
                    pool.submit(
                        Callable {
                            gate.await()
                            runCatching { service.confirm(roomId, SlotInput(UUID.randomUUID(), start, end)) }.isSuccess
                        },
                    )
                }
            gate.countDown()
            assertEquals(1, results.count { it.get() })
            assertEquals(1L, service.room(roomId).timesBooked)
            assertEquals(1L, reservations.count())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun `duplicate confirmation and release are idempotent and tombstone prevents late confirm`() {
        val id = UUID.randomUUID()
        val input = SlotInput(id, start, end)
        service.confirm(roomId, input)
        service.confirm(roomId, input)
        assertEquals(1L, service.room(roomId).timesBooked)
        service.release(roomId, id)
        service.release(roomId, id)
        assertEquals(0L, service.room(roomId).timesBooked)
        assertThrows(ApiException::class.java) { service.confirm(roomId, input) }
        val lateId = UUID.randomUUID()
        service.release(roomId, lateId)
        assertThrows(ApiException::class.java) { service.confirm(roomId, SlotInput(lateId, start, end)) }
    }

    @Test fun `adjacent ranges allowed and recommendation ordered by count then id`() {
        val hotelId = service.room(roomId).hotelId
        val second = service.createRoom(RoomInput(hotelId, "102"))
        val third = service.createRoom(RoomInput(hotelId, "103"))
        service.confirm(roomId, SlotInput(UUID.randomUUID(), start, end))
        service.confirm(roomId, SlotInput(UUID.randomUUID(), end, end.plusDays(2)))
        assertEquals(listOf(second.id, third.id, roomId), service.free(end.plusDays(5), end.plusDays(7), null, true).map { it.id })
        assertEquals(100.0, service.stats(start, end).first { it.roomId == roomId }.occupancyPercent)
    }

    @Test fun `recommendation balances repeated stays over different dates`() {
        val second = service.createRoom(RoomInput(service.room(roomId).hotelId, "102"))
        repeat(12) { day ->
            val from = start.plusDays(day * 2L)
            val to = from.plusDays(1)
            val candidate = service.free(from, to, null, true).first()
            service.confirm(candidate.id, SlotInput(UUID.randomUUID(), from, to))
        }
        assertEquals(6L, service.room(roomId).timesBooked)
        assertEquals(6L, service.room(second.id).timesBooked)
    }

    @Test fun `replay of an existing reservation remains valid after arrival date`() {
        val id = UUID.randomUUID()
        val past = LocalDate.now().minusDays(2)
        reservations.saveAndFlush(Reservation(id, roomId, past, past.plusDays(1)))
        val before = service.room(roomId).timesBooked
        service.confirm(roomId, SlotInput(id, past, past.plusDays(1)))
        assertEquals(before, service.room(roomId).timesBooked)
        assertEquals(1L, reservations.count())
        assertThrows(ApiException::class.java) {
            service.confirm(roomId, SlotInput(UUID.randomUUID(), past, past.plusDays(1)))
        }
    }

    @Test fun `invalid pagination returns 400 rather than 500`() {
        mvc
            .perform(get("/api/hotels").header("Authorization", "Bearer ${tokens.issue("1", "USER")}").param("size", "0"))
            .andExpect(status().isBadRequest)
    }

    @Test fun `security enforces roles and validation`() {
        mvc.perform(get("/api/hotels")).andExpect(status().isUnauthorized).andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
        val user = tokens.issue("1", "USER")
        mvc
            .perform(
                post("/api/hotels")
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .header("Authorization", "Bearer $user")
                    .contentType("application/json")
                    .content("""{"name":"New","address":"X"}"""),
            ).andExpect(status().isForbidden)
        mvc.perform(get("/api/hotels").header("Authorization", "Bearer $user")).andExpect(status().isOk)
        mvc.perform(get("/api/rooms").header("Authorization", "Bearer $user").param("startDate", end.toString()).param("endDate", start.toString())).andExpect(status().isBadRequest)
        mvc.perform(post("/api/rooms/$roomId/release").header("Authorization", "Bearer $user").contentType("application/json").content("""{"bookingId":"${UUID.randomUUID()}"}""")).andExpect(status().isForbidden)
        val admin = tokens.issue("1", "ADMIN")
        mvc
            .perform(
                post("/api/hotels")
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .header("Authorization", "Bearer $admin")
                    .contentType("application/json")
                    .content("""{"name":"New","address":"X"}"""),
            ).andExpect(status().isCreated)
        mvc
            .perform(
                post("/api/hotels")
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .header("Authorization", "Bearer $admin")
                    .contentType("application/json")
                    .content("""{"name":"","address":"X"}"""),
            ).andExpect(status().isBadRequest)
    }
}
