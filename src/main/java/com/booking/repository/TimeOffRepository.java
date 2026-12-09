package com.booking.repository;

import com.booking.domain.TimeOff;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TimeOffRepository extends JpaRepository<TimeOff, Long> {

    /** Time off entries overlapping the half-open range [from, to). */
    @Query("""
            select t from TimeOff t
            where t.provider.id = :providerId
              and t.startsAt < :to
              and t.endsAt > :from
            order by t.startsAt
            """)
    List<TimeOff> findOverlapping(@Param("providerId") Long providerId,
                                  @Param("from") Instant from,
                                  @Param("to") Instant to);
}
