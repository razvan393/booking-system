package com.booking.web.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.booking.domain.Provider;
import com.booking.domain.ServiceOffering;
import com.booking.domain.User;
import com.booking.repository.ProviderRepository;
import com.booking.repository.ServiceOfferingRepository;
import com.booking.repository.UserRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calls GET /api/providers/{providerId}/services through the full Spring stack
 * (controller → service → repository → Postgres), without starting a real HTTP server.
 * {@code @Transactional} rolls back each test's data afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("its")
@Transactional
class ServiceOfferingControllerIT {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository users;
    @Autowired ProviderRepository providers;
    @Autowired ServiceOfferingRepository services;

    private Provider salon;

    @BeforeEach
    void setUp() {
        salon = provider("ana@salon.example", "Salon Ana");
    }

    @Test
    void getServices_withActiveServices_shouldReturnThemSortedByName() throws Exception {
        services.save(new ServiceOffering(salon, "Haircut", 60, new BigDecimal("80.00"), "RON"));
        ServiceOffering coloring = new ServiceOffering(salon, "Coloring", 120, new BigDecimal("250.00"), "RON");
        coloring.setDescription("Full color with toner");
        services.save(coloring);

        mockMvc.perform(get("/api/providers/{providerId}/services", salon.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Coloring"))
                .andExpect(jsonPath("$[0].description").value("Full color with toner"))
                .andExpect(jsonPath("$[0].durationMinutes").value(120))
                .andExpect(jsonPath("$[0].price").value(250.00))
                .andExpect(jsonPath("$[0].currency").value("RON"))
                .andExpect(jsonPath("$[1].name").value("Haircut"))
                .andExpect(jsonPath("$[1].description").value(nullValue()));
    }

    @Test
    void getServices_withInactiveService_shouldExcludeIt() throws Exception {
        services.save(new ServiceOffering(salon, "Haircut", 60, new BigDecimal("80.00"), "RON"));
        ServiceOffering retired = new ServiceOffering(salon, "Beard trim", 30, new BigDecimal("40.00"), "RON");
        retired.setActive(false);
        services.save(retired);

        mockMvc.perform(get("/api/providers/{providerId}/services", salon.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Haircut"));
    }

    @Test
    void getServices_withOtherProvidersServices_shouldNotReturnThem() throws Exception {
        Provider other = provider("dan@barber.example", "Barber Dan");
        services.save(new ServiceOffering(other, "Shave", 20, new BigDecimal("30.00"), "RON"));

        mockMvc.perform(get("/api/providers/{providerId}/services", salon.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void getServices_withUnknownProvider_shouldReturnNotFound() throws Exception {
        long unknownId = 999_999L;

        mockMvc.perform(get("/api/providers/{providerId}/services", unknownId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value(containsString(String.valueOf(unknownId))));
    }

    private Provider provider(String email, String businessName) {
        User owner = users.save(new User(email, "hash", "First", "Last"));
        return providers.save(new Provider(owner, businessName));
    }
}
