package ru.mephi.booking

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.web.client.RestClient
import ru.mephi.booking.client.HotelFailure
import ru.mephi.booking.client.HttpHotelClient
import ru.mephi.common.security.TokenIssuer
import java.net.InetSocketAddress
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class HotelHttpClientTest {
    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    private val executor = Executors.newCachedThreadPool()
    private val count = AtomicInteger()

    @AfterEach fun stop() {
        server.stop(0)
        executor.shutdownNow()
    }

    private fun client(
        status: Int,
        delay: Long = 0,
    ): HttpHotelClient {
        server.executor = executor
        server.createContext("/api/rooms/recommend") { exchange ->
            count.incrementAndGet()
            try {
                if (delay > 0) Thread.sleep(delay)
                val body = "[]".toByteArray()
                exchange.responseHeaders.set("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            } catch (_: Exception) {
                exchange.close()
            }
        }
        server.start()
        return HttpHotelClient(RestClient.builder(), TokenIssuer(mock(JwtEncoder::class.java)), "http://localhost:${server.address.port}", 80, 3, 5)
    }

    @Test fun `server errors retried three times and circuit opens`() {
        val client = client(500)
        val start = LocalDate.now().plusDays(1)
        assertThrows(HotelFailure::class.java) { client.recommend(start, start.plusDays(1), null, "token") }
        assertEquals(3, count.get())
        assertThrows(HotelFailure::class.java) { client.recommend(start, start.plusDays(1), null, "token") }
        assertEquals(5, count.get())
        assertThrows(HotelFailure::class.java) { client.recommend(start, start.plusDays(1), null, "token") }
        assertEquals(5, count.get())
    }

    @Test fun `read timeout is bounded and retried`() {
        val client = client(200, 300)
        val start = LocalDate.now().plusDays(1)
        val before = System.nanoTime()
        assertThrows(HotelFailure::class.java) { client.recommend(start, start.plusDays(1), null, "token") }
        assertTrue((System.nanoTime() - before) / 1_000_000 < 2000)
        assertEquals(3, count.get())
    }

    @Test fun `business conflict not retried`() {
        val client = client(409)
        val start = LocalDate.now().plusDays(1)
        val failure = assertThrows(HotelFailure::class.java) { client.recommend(start, start.plusDays(1), null, "token") }
        assertTrue(failure.conflict)
        assertEquals(1, count.get())
    }
}
