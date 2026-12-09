package com.booking.service.mapper;

import com.booking.domain.ServiceOffering;
import com.booking.dto.ServiceResponse;
import org.springframework.stereotype.Component;

@Component
public class ServiceOfferingMapper {

    public ServiceResponse toResponse(ServiceOffering service) {
        return new ServiceResponse(
                service.getId(),
                service.getName(),
                service.getDescription(),
                service.getDurationMinutes(),
                service.getPrice(),
                service.getCurrency()
        );
    }
}
