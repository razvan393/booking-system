package com.booking.repository;

import com.booking.domain.Provider;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderRepository extends JpaRepository<Provider, Long> {

    Optional<Provider> findByUserId(Long userId);

    List<Provider> findAllByActiveTrueOrderByBusinessName();

    Optional<Provider> findByIdAndActiveTrue(Long id);
}
