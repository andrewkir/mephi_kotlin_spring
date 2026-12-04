package ru.mephi.hotel.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import ru.mephi.hotel.entity.Hotel

interface HotelRepository : JpaRepository<Hotel, Long> {
    @Query("select h from Hotel h where lower(h.name) like lower(concat('%', :query, '%')) or lower(h.address) like lower(concat('%', :query, '%'))")
    fun search(
        query: String,
        pageable: org.springframework.data.domain.Pageable,
    ): org.springframework.data.domain.Page<Hotel>
}
