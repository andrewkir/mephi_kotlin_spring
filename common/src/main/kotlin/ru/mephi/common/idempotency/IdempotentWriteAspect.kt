package ru.mephi.common.idempotency

import com.fasterxml.jackson.databind.ObjectMapper
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.reflect.MethodSignature
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import ru.mephi.common.error.ApiException
import ru.mephi.common.error.conflict
import java.security.MessageDigest
import java.util.*

@Aspect
@Component
@Order(1000) // Method security must authorize even a cached response.
class IdempotentWriteAspect(
    private val jdbc: JdbcTemplate,
    private val mapper: ObjectMapper,
    manager: PlatformTransactionManager,
) {
    private val transaction = TransactionTemplate(manager)

    init {
        jdbc.execute("CREATE TABLE IF NOT EXISTS request_mutex (id INT PRIMARY KEY)")
        jdbc.update("MERGE INTO request_mutex KEY(id) VALUES (1)")
        jdbc.execute("CREATE TABLE IF NOT EXISTS request_results (scope_key VARCHAR(64) PRIMARY KEY, payload_hash VARCHAR(64) NOT NULL, response_json CLOB NOT NULL)")
    }

    @Around("@annotation(ru.mephi.common.idempotency.IdempotentWrite)")
    fun execute(join: ProceedingJoinPoint): Any? {
        val request = (RequestContextHolder.currentRequestAttributes() as ServletRequestAttributes).request
        val key =
            request.getHeader("Idempotency-Key")
                ?: throw ApiException(HttpStatus.BAD_REQUEST, "Idempotency-Key header (UUID) is required")
        val requestId =
            try {
                UUID.fromString(key).toString()
            } catch (_: IllegalArgumentException) {
                throw ApiException(HttpStatus.BAD_REQUEST, "Idempotency-Key must be a UUID")
            }
        val method = (join.signature as MethodSignature).method
        val actor = SecurityContextHolder.getContext().authentication?.name ?: "anonymous"
        val scope = hash("$actor|${method.declaringClass.name}|${method.name}|$requestId")
        // Store a digest, never passwords or the original request body.
        val payload = hash(mapper.writeValueAsString(join.args))
        return transaction.execute {
            jdbc.queryForObject("SELECT id FROM request_mutex WHERE id = 1 FOR UPDATE", Int::class.java)
            val previous = jdbc.query("SELECT payload_hash, response_json FROM request_results WHERE scope_key = ?", { row, _ -> row.getString(1) to row.getString(2) }, scope).firstOrNull()
            if (previous != null) {
                if (previous.first != payload) conflict("Idempotency-Key was used with a different payload")
                if (method.returnType == Void.TYPE || method.returnType == Unit::class.java) Unit else mapper.readValue(previous.second, method.returnType)
            } else {
                val result = join.proceed()
                val json = if (result == null || result == Unit) "null" else mapper.writeValueAsString(result)
                jdbc.update("INSERT INTO request_results(scope_key, payload_hash, response_json) VALUES (?, ?, ?)", scope, payload, json)
                result
            }
        }
    }

    private fun hash(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
