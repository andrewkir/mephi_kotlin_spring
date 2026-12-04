package ru.mephi.booking

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import ru.mephi.booking.client.HotelFailure
import ru.mephi.booking.client.HotelPort
import ru.mephi.booking.dto.BookingInput
import ru.mephi.booking.dto.CreateUser
import ru.mephi.booking.dto.HotelRoom
import ru.mephi.booking.dto.SlotCommand
import ru.mephi.booking.entity.BookingStatus
import ru.mephi.booking.repository.BookingRepository
import ru.mephi.booking.repository.UserRepository
import ru.mephi.booking.service.BookingService
import ru.mephi.booking.service.BookingTransactions
import ru.mephi.booking.service.UserService
import ru.mephi.common.error.ApiException
import ru.mephi.common.security.TokenIssuer
import java.time.Instant
import java.time.LocalDate
import java.util.*
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@SpringBootTest(properties = ["eureka.client.enabled=false", "demo.enabled=false", "booking.recovery-delay-ms=3600000"])
@AutoConfigureMockMvc
class BookingIntegrationTest {
    @Autowired lateinit var service: BookingService

    @Autowired lateinit var tx: BookingTransactions

    @Autowired lateinit var users: UserService

    @Autowired lateinit var userRepo: UserRepository

    @Autowired lateinit var bookings: BookingRepository

    @Autowired lateinit var mvc: MockMvc

    @Autowired lateinit var tokens: TokenIssuer

    @MockitoBean lateinit var hotel: HotelPort
    private var userId = 0L

    private fun input() = BookingInput(UUID.randomUUID(), LocalDate.now().plusDays(1), LocalDate.now().plusDays(3), roomId = 1)

    @BeforeEach fun setup() {
        bookings.deleteAll()
        userRepo.deleteAll()
        reset(hotel)
        userId = users.create(CreateUser("alice", "Password123!")).id
    }

    @Test fun `success commits pending before remote call and confirms once`() {
        val request = input()
        doAnswer { call ->
            val command = call.getArgument<SlotCommand>(1)
            assertEquals(BookingStatus.PENDING, tx.get(command.bookingId).status)
            assertEquals(command.bookingId.toString(), org.slf4j.MDC.get("bookingId"))
            null
        }.`when`(hotel).confirm(eq(1L), any<SlotCommand>())
        val first = service.create(userId, request, "token")
        val duplicate = service.create(userId, request, "token")
        assertEquals(BookingStatus.CONFIRMED, first.status)
        assertEquals(first.id, duplicate.id)
        assertEquals(1L, bookings.count())
        verify(hotel, times(1)).confirm(eq(1L), any<SlotCommand>())
    }

    @Test fun `hotel failure cancels and compensates then recovers deferred release`() {
        doThrow(HotelFailure(false, "Timeout")).`when`(hotel).confirm(eq(1L), any<SlotCommand>())
        doThrow(HotelFailure(false, "Offline")).`when`(hotel).release(eq(1L), any<UUID>())
        assertEquals(503, assertThrows(ApiException::class.java) { service.create(userId, input(), "token") }.status.value())
        val failed = bookings.findAll().single().id
        assertEquals(BookingStatus.CANCELLED, tx.get(failed).status)
        assertTrue(tx.get(failed).compensationNeeded)
        doNothing().`when`(hotel).release(eq(1L), any<UUID>())
        service.compensate(tx.get(failed))
        assertFalse(tx.get(failed).compensationNeeded)
    }

    @Test fun `parallel duplicate requests create one booking and call hotel once`() {
        val request = input()
        val pool = Executors.newFixedThreadPool(8)
        try {
            val results = (1..8).map { pool.submit(Callable { service.create(userId, request, "token") }) }.map { it.get() }
            assertEquals(1, results.map { it.id }.distinct().size)
            assertEquals(1L, bookings.count())
            verify(hotel, times(1)).confirm(eq(1L), any<SlotCommand>())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun `auto selection tries next candidate on conflict and ignores roomId`() {
        val request = input().copy(autoSelect = true, roomId = 999)
        `when`(hotel.recommend(request.startDate, request.endDate, null, "token")).thenReturn(listOf(HotelRoom(1, 1, "101", true, 0), HotelRoom(2, 1, "102", true, 0)))
        doThrow(HotelFailure(true, "Occupied")).`when`(hotel).confirm(eq(1L), any<SlotCommand>())
        val result = service.create(userId, request, "token")
        assertEquals(2L, result.roomId)
        assertEquals(BookingStatus.CONFIRMED, result.status)
    }

    @Test fun `reused requestId with changed payload rejected and cancellation idempotent`() {
        val request = input()
        val first = service.create(userId, request, "token")
        assertEquals(409, assertThrows(ApiException::class.java) { service.create(userId, request.copy(roomId = 2), "token") }.status.value())
        service.cancel(userId, first.id)
        service.cancel(userId, first.id)
        verify(hotel, times(1)).release(1, first.id)
        assertEquals(BookingStatus.CANCELLED, tx.get(first.id).status)
    }

    @Test fun `recovery cancels abandoned pending but preserves confirmed`() {
        val pending = tx.start(userId, input()).booking
        tx.assign(pending.id, 1)
        val recovered = tx.recoverable(pending.id, Instant.now().plusSeconds(1))!!
        service.compensate(recovered)
        assertEquals(BookingStatus.CANCELLED, tx.get(pending.id).status)
        val confirmed = service.create(userId, input(), "token")
        assertNull(tx.recoverable(confirmed.id, Instant.now().plusSeconds(1)))
    }

    @Test fun `owner isolation auth roles and date validation`() {
        val first = service.create(userId, input(), "token")
        val bob = users.create(CreateUser("bob", "Password123!"))
        val bobToken = tokens.issue(bob.id.toString(), "USER")
        val aliceToken = tokens.issue(userId.toString(), "USER")
        mvc.perform(get("/api/bookings")).andExpect(status().isUnauthorized)
        mvc.perform(get("/api/bookings/${first.id}").header("Authorization", "Bearer $bobToken")).andExpect(status().isNotFound)
        mvc.perform(delete("/api/bookings/${first.id}").header("Authorization", "Bearer $bobToken")).andExpect(status().isNotFound)
        mvc.perform(get("/api/bookings").header("Authorization", "Bearer $bobToken")).andExpect(jsonPath("$.totalElements").value(0))
        mvc.perform(get("/api/bookings").header("Authorization", "Bearer $aliceToken")).andExpect(jsonPath("$.totalElements").value(1))
        mvc.perform(post("/api/users").header("Authorization", "Bearer $bobToken").contentType("application/json").content("""{"username":"test","password":"Password123!"}""")).andExpect(status().isForbidden)
        assertThrows(ApiException::class.java) { service.create(userId, input().copy(endDate = LocalDate.now()), "token") }
    }

    @Test fun `registration cannot assign admin and invalid login returns 401`() {
        mvc.perform(post("/user/register").header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json").content("""{"username":"newuser","password":"Password123!","role":"ADMIN"}""")).andExpect(status().isBadRequest)
        mvc.perform(post("/user/register").header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json").content("""{"username":"newuser","password":"Password123!"}""")).andExpect(status().isCreated).andExpect(jsonPath("$.token").isString)
        mvc.perform(post("/user/auth").contentType("application/json").content("""{"username":"alice","password":"Incorrect123!"}""")).andExpect(status().isUnauthorized)
    }

    @Test fun `hotel business status survives compensation and replay`() {
        val request = input()
        doThrow(HotelFailure(false, "Room not found", status = 404)).`when`(hotel).confirm(eq(1L), any<SlotCommand>())
        repeat(2) {
            assertEquals(404, assertThrows(ApiException::class.java) { service.create(userId, request, "token") }.status.value())
        }
        verify(hotel, times(1)).confirm(eq(1L), any<SlotCommand>())
    }

    @Test fun `registration replays token without creating another user`() {
        val key = UUID.randomUUID().toString()
        val body = """{"username":"repeat_user","password":"Password123!"}"""
        val responses =
            (1..2).map {
                mvc
                    .perform(post("/user/register").header("Idempotency-Key", key).contentType("application/json").content(body))
                    .andExpect(status().isCreated)
                    .andReturn()
                    .response.contentAsString
            }
        assertEquals(responses[0], responses[1])
        assertEquals(2L, userRepo.count())
    }

    @Test fun `booking recommendations are sorted and exposed to the user`() {
        val request = input()
        `when`(hotel.recommend(request.startDate, request.endDate, null, "token"))
            .thenReturn(listOf(HotelRoom(3, 1, "103", true, 2), HotelRoom(2, 1, "102", true, 0), HotelRoom(1, 1, "101", true, 0)))
        assertEquals(listOf(1L, 2L, 3L), service.recommend(request.startDate, request.endDate, null, "token").map { it.id })
    }
}
