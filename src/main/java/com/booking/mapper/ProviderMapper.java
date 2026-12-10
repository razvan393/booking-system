package com.booking.mapper;

import com.booking.domain.Provider;
import com.booking.dto.ProviderResponse;
import org.springframework.stereotype.Component;

@Component
public class ProviderMapper {

    public ProviderResponse toResponse(Provider provider) {
        return new ProviderResponse(
                provider.getId(),
                provider.getBusinessName(),
                provider.getDescription(),
                provider.getTimezone()
        );
    }
}
