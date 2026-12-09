package com.booking.provider;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderStaffRepository extends JpaRepository<ProviderStaff, Long> {

    List<ProviderStaff> findByProviderId(Long providerId);

    Optional<ProviderStaff> findByProviderIdAndUserId(Long providerId, Long userId);
}
