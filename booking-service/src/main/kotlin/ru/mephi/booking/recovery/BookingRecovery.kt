package ru.mephi.booking.recovery

import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.beans.factory.annotation.Value
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import ru.mephi.booking.service.BookingService
import ru.mephi.booking.service.BookingTransactions
import java.time.Instant

@Service
class BookingRecovery(
    private val tx: BookingTransactions,
    private val service: BookingService,
    @Value("\${booking.pending-timeout-seconds:60}") private val timeout: Long,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${booking.recovery-delay-ms:10000}")
    fun recover() {
        for (id in tx.recoveryIds(Instant.now().minusSeconds(timeout))) {
            MDC.put("traceId", id.toString())
            try {
                tx.recoverable(id, Instant.now().minusSeconds(timeout))?.let { service.compensate(it) }
            } catch (e: Exception) {
                log.warn("event=recovery_failed bookingId={}", id, e)
            } finally {
                MDC.remove("traceId")
            }
        }
    }
}
