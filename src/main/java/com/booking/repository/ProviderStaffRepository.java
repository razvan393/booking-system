package com.booking.repository;

import com.booking.domain.ProviderStaff;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderStaffRepository extends JpaRepository<ProviderStaff, Long> {

    List<ProviderStaff> findByProviderId(Long providerId);

    Optional<ProviderStaff> findByProviderIdAndUserId(Long providerId, Long userId);

    boolean existsByProviderIdAndUserId(Long providerId, Long userId);
}
