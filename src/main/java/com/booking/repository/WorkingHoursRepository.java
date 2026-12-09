package com.booking.repository;

import com.booking.domain.WorkingHours;
import java.time.DayOfWeek;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkingHoursRepository extends JpaRepository<WorkingHours, Long> {

    List<WorkingHours> findByProviderIdOrderByDayOfWeekAscStartTimeAsc(Long providerId);

    List<WorkingHours> findByProviderIdAndDayOfWeekOrderByStartTimeAsc(Long providerId, DayOfWeek dayOfWeek);
}
