package com.booking.repository;

import com.booking.domain.Booking;
import com.booking.domain.BookingStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByCustomerIdOrderByStartsAtDesc(Long customerId);

    List<Booking> findByProviderIdOrderByStartsAtAsc(Long providerId);

    List<Booking> findByProviderIdAndStatusOrderByStartsAtAsc(Long providerId, BookingStatus status);

    /** Provider bookings in the given statuses overlapping the half-open range [from, to). */
    @Query("""
            select b from Booking b
            where b.provider.id = :providerId
              and b.status in :statuses
              and b.startsAt < :to
              and b.endsAt > :from
            order by b.startsAt
            """)
    List<Booking> findOverlapping(@Param("providerId") Long providerId,
                                  @Param("from") Instant from,
                                  @Param("to") Instant to,
                                  @Param("statuses") Collection<BookingStatus> statuses);

    /** Staff bookings in the given statuses overlapping the half-open range [from, to). */
    @Query("""
            select b from Booking b
            where b.staff.id = :staffId
              and b.status in :statuses
              and b.startsAt < :to
              and b.endsAt > :from
            order by b.startsAt
            """)
    List<Booking> findOverlappingForStaff(@Param("staffId") Long staffId,
                                          @Param("from") Instant from,
                                          @Param("to") Instant to,
                                          @Param("statuses") Collection<BookingStatus> statuses);
}
