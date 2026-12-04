package ru.mephi.gateway.logging

import org.slf4j.LoggerFactory
import org.springframework.core.Ordered
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import java.util.*

class RequestTraceFilter :
    org.springframework.web.server.WebFilter,
    Ordered {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun getOrder() = Ordered.HIGHEST_PRECEDENCE

    override fun filter(
        exchange: ServerWebExchange,
        chain: org.springframework.web.server.WebFilterChain,
    ): Mono<Void> {
        val trace =
            exchange.request.headers
                .getFirst("X-Request-Id")
                ?.takeIf { it.matches(Regex("[a-zA-Z0-9._-]{1,80}")) } ?: UUID.randomUUID().toString()
        val next = exchange.mutate().request { it.headers { h -> h.set("X-Request-Id", trace) } }.build()
        exchange.response.headers.set("X-Request-Id", trace)
        return chain.filter(next).doFinally { log.info("event=gateway_request traceId={} method={} path={} status={}", trace, exchange.request.method, exchange.request.path, exchange.response.statusCode) }
    }
}
