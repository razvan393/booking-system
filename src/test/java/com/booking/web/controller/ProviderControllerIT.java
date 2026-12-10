package com.booking.web.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.booking.domain.Provider;
import com.booking.domain.User;
import com.booking.repository.ProviderRepository;
import com.booking.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calls GET /api/providers through the full Spring stack
 * (controller → service → repository → Postgres), without starting a real HTTP server.
 * {@code @Transactional} rolls back each test's data afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("its")
@Transactional
class ProviderControllerIT {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository users;
    @Autowired ProviderRepository providers;

    @Test
    void getProviders_withActiveProviders_shouldReturnThemSortedByBusinessName() throws Exception {
        provider("dan@barber.example", "Barber Dan");
        Provider salon = provider("ana@salon.example", "Abc Salon");
        salon.setDescription("Hair salon in Bucharest");

        mockMvc.perform(get("/api/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(salon.getId()))
                .andExpect(jsonPath("$[0].businessName").value("Abc Salon"))
                .andExpect(jsonPath("$[0].description").value("Hair salon in Bucharest"))
                .andExpect(jsonPath("$[0].timezone").value("Europe/Bucharest"))
                .andExpect(jsonPath("$[1].businessName").value("Barber Dan"));
    }

    @Test
    void getProviders_withInactiveProvider_shouldExcludeIt() throws Exception {
        provider("ana@salon.example", "Abc Salon");
        Provider closed = provider("dan@barber.example", "Barber Dan");
        closed.setActive(false);

        mockMvc.perform(get("/api/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].businessName").value("Abc Salon"));
    }

    @Test
    void getProviders_withNoProviders_shouldReturnEmptyList() throws Exception {
        mockMvc.perform(get("/api/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void getProviders_shouldNotExposeOwnerUser() throws Exception {
        provider("ana@salon.example", "Abc Salon");

        mockMvc.perform(get("/api/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].user").doesNotExist())
                .andExpect(jsonPath("$[0].active").doesNotExist());
    }

    private Provider provider(String email, String businessName) {
        User owner = users.save(new User(email, "hash", "First", "Last"));
        return providers.save(new Provider(owner, businessName));
    }
}
