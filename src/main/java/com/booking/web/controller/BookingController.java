package com.booking.web.controller;

import com.booking.domain.BookingStatus;
import com.booking.dto.BookingResponse;
import com.booking.dto.CancelBookingRequest;
import com.booking.dto.CreateBookingRequest;
import com.booking.service.BookingService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * All endpoints need a bearer token. {@code @AuthenticationPrincipal Jwt} is the decoded token;
 * its subject is the caller's user id (see TokenService).
 */
@RestController
@RequestMapping("/api")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/bookings")
    public ResponseEntity<BookingResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                  @Valid @RequestBody CreateBookingRequest request) {
        BookingResponse booking = bookingService.create(userId(jwt), request);
        return ResponseEntity.created(URI.create("/api/bookings/" + booking.id())).body(booking);
    }

    // "/bookings/my" is a literal path, so Spring prefers it over "/bookings/{bookingId}".
    @GetMapping("/bookings/my")
    public List<BookingResponse> getMyBookings(@AuthenticationPrincipal Jwt jwt) {
        return bookingService.getCustomerBookings(userId(jwt));
    }

    @GetMapping("/bookings/{bookingId}")
    public BookingResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long bookingId) {
        return bookingService.get(bookingId, userId(jwt));
    }

    @PatchMapping("/bookings/{bookingId}/cancel")
    public BookingResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long bookingId,
                                  @Valid @RequestBody(required = false) CancelBookingRequest request) {
        String reason = request == null ? null : request.reason();
        return bookingService.cancel(bookingId, userId(jwt), reason);
    }

    @PatchMapping("/bookings/{bookingId}/confirm")
    public BookingResponse confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable Long bookingId) {
        return bookingService.confirm(bookingId, userId(jwt));
    }

    @GetMapping("/providers/{providerId}/bookings")
    public List<BookingResponse> getProviderBookings(@AuthenticationPrincipal Jwt jwt,
                                                     @PathVariable Long providerId,
                                                     @RequestParam(required = false) BookingStatus status) {
        return bookingService.getProviderBookings(providerId, userId(jwt), status);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
