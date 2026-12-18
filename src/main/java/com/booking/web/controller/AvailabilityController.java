package com.booking.web.controller;

import com.booking.dto.AvailabilityResponse;
import com.booking.service.AvailabilityService;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    public AvailabilityController(AvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    /** Example: GET /api/providers/1/availability?serviceId=2&date=2027-01-04 */
    @GetMapping("/providers/{providerId}/availability")
    public AvailabilityResponse getAvailability(@PathVariable Long providerId,
                                                @RequestParam Long serviceId,
                                                @RequestParam LocalDate date,
                                                @RequestParam(required = false) Long staffId) {
        return availabilityService.getAvailability(providerId, serviceId, date, staffId);
    }
}
