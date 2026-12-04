package ru.mephi.hotel

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import ru.mephi.common.security.TokenIssuer
import java.util.*
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest(properties = ["eureka.client.enabled=false", "demo.enabled=false"])
@AutoConfigureMockMvc
class CrudIdempotencyTest {
    @Autowired lateinit var mvc: MockMvc

    @Autowired lateinit var tokens: TokenIssuer

    @Autowired lateinit var mapper: ObjectMapper

    @Test fun `parallel creates replay one response and reject altered payload`() {
        val key = UUID.randomUUID().toString()
        val admin = tokens.issue("admin", "ADMIN")
        val pool = Executors.newFixedThreadPool(8)
        val gate = CountDownLatch(1)
        try {
            val calls =
                (1..8).map {
                    pool.submit(
                        Callable {
                            gate.await()
                            mvc
                                .perform(
                                    post("/api/hotels")
                                        .header("Authorization", "Bearer $admin")
                                        .header("Idempotency-Key", key)
                                        .contentType("application/json")
                                        .content("""{"name":"Same request","address":"Moscow"}"""),
                                ).andExpect(status().isCreated)
                                .andReturn()
                                .response.contentAsString
                        },
                    )
                }
            gate.countDown()
            val bodies = calls.map { it.get(15, TimeUnit.SECONDS) }
            assertEquals(1, bodies.distinct().size)
            mvc
                .perform(
                    post("/api/hotels")
                        .header("Authorization", "Bearer $admin")
                        .header("Idempotency-Key", key)
                        .contentType("application/json")
                        .content("""{"name":"Changed","address":"Moscow"}"""),
                ).andExpect(status().isConflict)
            val id = mapper.readTree(bodies.first())["id"].asLong()
            val deleteKey = UUID.randomUUID().toString()
            repeat(2) {
                mvc
                    .perform(delete("/api/hotels/$id").header("Authorization", "Bearer $admin").header("Idempotency-Key", deleteKey))
                    .andExpect(status().isNoContent)
            }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun `cached response cannot bypass authorization and missing key returns 400`() {
        val key = UUID.randomUUID().toString()
        val body = """{"name":"Access test","address":"Moscow"}"""
        mvc
            .perform(
                post("/api/hotels")
                    .header("Authorization", "Bearer ${tokens.issue("42", "ADMIN")}")
                    .header("Idempotency-Key", key)
                    .contentType("application/json")
                    .content(body),
            ).andExpect(status().isCreated)
        mvc
            .perform(
                post("/api/hotels")
                    .header("Authorization", "Bearer ${tokens.issue("42", "USER")}")
                    .header("Idempotency-Key", key)
                    .contentType("application/json")
                    .content(body),
            ).andExpect(status().isForbidden)
        mvc.perform(post("/api/hotels").header("Authorization", "Bearer ${tokens.issue("42", "ADMIN")}").contentType("application/json").content(body)).andExpect(status().isBadRequest)
    }
}
