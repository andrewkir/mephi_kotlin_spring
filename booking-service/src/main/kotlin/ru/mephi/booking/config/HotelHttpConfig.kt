package ru.mephi.booking.config

import org.springframework.cloud.client.loadbalancer.LoadBalanced
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.client.RestClient

@Configuration
class HotelHttpConfig {
    @Bean @LoadBalanced
    fun hotelRestBuilder(): RestClient.Builder = RestClient.builder()
}
