package com.booking.service;

import com.booking.domain.ServiceOffering;
import com.booking.dto.ServiceResponse;
import com.booking.exception.ResourceNotFoundException;
import com.booking.repository.ProviderRepository;
import com.booking.repository.ServiceOfferingRepository;
import com.booking.service.mapper.ServiceOfferingMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ServiceOfferingService {

    private final ServiceOfferingRepository repository;
    private final ServiceOfferingMapper mapper;
    private final ProviderRepository providerRepository;

    public ServiceOfferingService(ServiceOfferingRepository repository, ServiceOfferingMapper mapper, ProviderRepository provider) {
        this.repository = repository;
        this.mapper = mapper;
        this.providerRepository = provider;
    }

    @Transactional(readOnly = true)
    public List<ServiceResponse> getActiveServices(Long providerId) {
        if (!providerRepository.existsById(providerId)) {
            throw new ResourceNotFoundException("Provider", providerId);
        }

        List<ServiceOffering> services = repository.findByProviderIdAndActiveTrueOrderByName(providerId);

        return services.stream()
                .map(mapper::toResponse)
                .toList();
    }
}
