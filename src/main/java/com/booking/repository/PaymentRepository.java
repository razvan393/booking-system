package com.booking.repository;

import com.booking.domain.Payment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByBookingId(Long bookingId);

    Optional<Payment> findByPaymentProviderAndExternalReference(String paymentProvider, String externalReference);
}
