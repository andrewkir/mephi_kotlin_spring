package ru.mephi.booking

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.web.client.RestClient
import ru.mephi.booking.client.HotelPort
import ru.mephi.booking.client.HttpHotelClient
import ru.mephi.booking.dto.BookingInput
import ru.mephi.booking.dto.CreateUser
import ru.mephi.booking.entity.BookingStatus
import ru.mephi.booking.repository.BookingRepository
import ru.mephi.booking.service.BookingService
import ru.mephi.booking.service.BookingTransactions
import ru.mephi.booking.service.UserService
import ru.mephi.common.error.ApiException
import ru.mephi.common.security.TokenIssuer
import ru.mephi.hotel.HotelApplication
import ru.mephi.hotel.dto.HotelInput
import ru.mephi.hotel.dto.RoomInput
import ru.mephi.hotel.dto.SlotInput
import ru.mephi.hotel.service.HotelService
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.LocalDate
import java.util.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@SpringBootTest(properties = ["eureka.client.enabled=false", "demo.enabled=false", "booking.recovery-delay-ms=3600000"])
class LostResponseIntegrationTest {
    @Autowired lateinit var tx: BookingTransactions

    @Autowired lateinit var users: UserService

    @Autowired lateinit var tokens: TokenIssuer

    @Autowired lateinit var bookings: BookingRepository

    @MockitoBean lateinit var unusedHotelPort: HotelPort

    @Test fun `committed slot survives lost response until deferred compensation and cannot be resurrected`() {
        val hotelContext =
            SpringApplicationBuilder(HotelApplication::class.java).run(
                "--server.port=0",
                "--eureka.client.enabled=false",
                "--demo.enabled=false",
                "--spring.datasource.url=jdbc:h2:mem:lost-response-hotel;DB_CLOSE_DELAY=-1",
                "--spring.application.name=hotel-fault-test",
                "--spring.jmx.enabled=false",
            ) as ServletWebServerApplicationContext
        val executor = Executors.newCachedThreadPool()
        val proxy = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        val releaseOffline = AtomicBoolean(true)
        val committed = CountDownLatch(1)
        try {
            val realHotel = hotelContext.getBean(HotelService::class.java)
            val hotel = realHotel.createHotel(HotelInput("Lost reply", "Test"))
            val room = realHotel.createRoom(RoomInput(hotel.id, "101"))
            val http = HttpClient.newHttpClient()
            proxy.executor = executor
            proxy.createContext("/api/rooms") { exchange ->
                try {
                    val payload = exchange.requestBody.readAllBytes()
                    if (exchange.requestURI.path.endsWith("/release") && releaseOffline.get()) {
                        exchange.sendResponseHeaders(503, -1)
                    } else {
                        val request =
                            HttpRequest
                                .newBuilder(URI("http://localhost:${hotelContext.webServer.port}${exchange.requestURI}"))
                                .header("Content-Type", "application/json")
                                .header("Authorization", exchange.requestHeaders.getFirst("Authorization"))
                                .header("X-Booking-Id", exchange.requestHeaders.getFirst("X-Booking-Id"))
                                .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                                .build()
                        val response = http.send(request, HttpResponse.BodyHandlers.ofByteArray())
                        if (exchange.requestURI.path.endsWith("/confirm-availability") && response.statusCode() == 200) {
                            committed.countDown()
                            Thread.sleep(1500) // Hotel committed; Booking's read timeout loses this reply.
                        }
                        val bytes = response.body()
                        exchange.sendResponseHeaders(response.statusCode(), if (bytes.isEmpty()) -1 else bytes.size.toLong())
                        if (bytes.isNotEmpty()) exchange.responseBody.write(bytes)
                    }
                } catch (_: Exception) {
                    // A closed socket is expected when Booking times out.
                } finally {
                    exchange.close()
                }
            }
            proxy.start()
            val client = HttpHotelClient(RestClient.builder(), tokens, "http://localhost:${proxy.address.port}", 750, 1, 1)
            val service = BookingService(tx, client)
            val user = users.create(CreateUser("lost_${UUID.randomUUID()}", "Password123!"))
            val input = BookingInput(UUID.randomUUID(), LocalDate.now().plusDays(5), LocalDate.now().plusDays(7), roomId = room.id)
            assertEquals(503, assertThrows(ApiException::class.java) { service.create(user.id, input, "unused") }.status.value())
            assertTrue(committed.await(5, TimeUnit.SECONDS))
            val failed = bookings.findByRequestId(input.requestId)!!
            assertEquals(BookingStatus.CANCELLED, tx.get(failed.id).status)
            assertTrue(tx.get(failed.id).compensationNeeded)
            assertEquals(1L, realHotel.room(room.id).timesBooked)
            releaseOffline.set(false)
            service.compensate(tx.get(failed.id))
            service.compensate(tx.get(failed.id))
            assertFalse(tx.get(failed.id).compensationNeeded)
            assertEquals(0L, realHotel.room(room.id).timesBooked)
            assertThrows(ApiException::class.java) { realHotel.confirm(room.id, SlotInput(failed.id, input.startDate, input.endDate)) }
            assertEquals(503, assertThrows(ApiException::class.java) { service.create(user.id, input, "unused") }.status.value())
        } finally {
            proxy.stop(0)
            executor.shutdownNow()
            hotelContext.close()
        }
    }
}
