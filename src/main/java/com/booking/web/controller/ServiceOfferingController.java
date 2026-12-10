package com.booking.web.controller;

import com.booking.dto.ServiceResponse;
import com.booking.service.ServiceOfferingService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ServiceOfferingController {

    private final ServiceOfferingService serviceOfferingService;

    public ServiceOfferingController(ServiceOfferingService serviceOfferingService) {
        this.serviceOfferingService = serviceOfferingService;
    }

    @GetMapping("/providers/{providerId}/services")
    public List<ServiceResponse> getServices(@PathVariable Long providerId) {
        return serviceOfferingService.getActiveServices(providerId);
    }
}
