package com.booking.service;

import com.booking.dto.ProviderResponse;
import com.booking.mapper.ProviderMapper;
import com.booking.repository.ProviderRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProviderService {

    private final ProviderRepository repository;
    private final ProviderMapper mapper;

    public ProviderService(ProviderRepository repository, ProviderMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<ProviderResponse> getActiveProviders() {
        return repository.findAllByActiveTrueOrderByBusinessName().stream()
                .map(mapper::toResponse)
                .toList();
    }
}
