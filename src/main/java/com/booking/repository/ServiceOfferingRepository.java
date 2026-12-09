package com.booking.repository;

import com.booking.domain.ServiceOffering;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceOfferingRepository extends JpaRepository<ServiceOffering, Long> {

    List<ServiceOffering> findByProviderIdAndActiveTrueOrderByName(Long providerId);

    Optional<ServiceOffering> findByIdAndProviderId(Long id, Long providerId);
}
