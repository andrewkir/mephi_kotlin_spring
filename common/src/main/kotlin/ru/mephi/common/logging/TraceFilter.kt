package ru.mephi.common.logging

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import org.springframework.web.filter.OncePerRequestFilter
import java.util.*

class TraceFilter : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val trace = request.getHeader("X-Request-Id")?.takeIf { it.matches(Regex("[a-zA-Z0-9._-]{1,80}")) } ?: UUID.randomUUID().toString()
        MDC.put("traceId", trace)
        request.getHeader("X-Booking-Id")?.let { value ->
            runCatching { UUID.fromString(value) }.getOrNull()?.let { MDC.put("bookingId", it.toString()) }
        }
        response.setHeader("X-Request-Id", trace)
        try {
            chain.doFilter(request, response)
        } finally {
            MDC.remove("traceId")
            MDC.remove("bookingId")
        }
    }
}
