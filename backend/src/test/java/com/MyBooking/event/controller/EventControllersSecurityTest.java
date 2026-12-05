package com.MyBooking.event.controller;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.hotel_management.HotelManagementApplication;
import com.MyBooking.installation.domain.Installation;
import com.MyBooking.installation.domain.InstallationType;
import com.MyBooking.installation.repository.InstallationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * IDP-T09 (T-06, T-07, T-08, T-12):
 * MockMvc security & UUIDv7 contract tests across EventController,
 * EventBookingController, and AdminEventController.
 */
@SpringBootTest(classes = HotelManagementApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventControllersSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private InstallationRepository installationRepository;

    @Test
    @DisplayName("IDP-T09: Event & EventBooking endpoints use UUIDv7, reject numeric IDs (400), and enforce uniform anti-oracle 404 on peer bookings")
    void eventAndBookingEndpoints_ShouldEnforceUuidV7BolaAndAntiOracle() throws Exception {
        User clientA = saveUser("evt-a-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User clientB = saveUser("evt-b-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User admin = saveUser("evt-admin-" + UUID.randomUUID() + "@test.com", Role.ADMIN);

        Authentication authA = authFor(clientA, null, false, Set.of());
        Authentication authB = authFor(clientB, null, false, Set.of());
        Authentication adminAuth = authFor(admin, Department.MANAGEMENT, false, Set.of(1L));

        Installation inst = new Installation(
            "Overlook Ballroom " + UUID.randomUUID().toString().substring(0, 6),
            InstallationType.CONFERENCE_ROOM,
            40,
            new BigDecimal("120.00"),
            "EUR"
        );
        inst = installationRepository.saveAndFlush(inst);

        // Numeric ID rejected with 400
        mockMvc.perform(get("/api/events/1").with(authentication(authA)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'eventPublicId'"));
        mockMvc.perform(get("/api/event-bookings/1").with(authentication(authA)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'bookingPublicId'"));

        // Client cannot create admin events (403)
        LocalDateTime start = LocalDateTime.now().plusDays(5).withNano(0);
        LocalDateTime end = start.plusHours(2);
        String createEventPayload = """
            {
              "name": "Winter Jazz Gala",
              "description": "Evening gala",
              "eventType": "CONFERENCE",
              "startAt": "%s",
              "endAt": "%s",
              "capacity": 30,
              "price": 75.00,
              "currency": "EUR",
              "installationPublicId": "%s"
            }
            """.formatted(start, end, inst.getPublicId());

        mockMvc.perform(post("/api/admin/events")
                .with(authentication(authA))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createEventPayload))
            .andExpect(status().isForbidden());

        // Admin creates event -> 201 with UUIDv7 publicId & installationPublicId, zero internal id
        MvcResult eventResult = mockMvc.perform(post("/api/admin/events")
                .with(authentication(adminAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createEventPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.installationPublicId").value(inst.getPublicId().toString()))
            .andReturn();
        JsonNode eventJson = objectMapper.readTree(eventResult.getResponse().getContentAsString());
        assertThat(eventJson.has("id")).isFalse();
        assertThat(eventJson.has("installationId")).isFalse();
        UUID eventPublicId = UUID.fromString(eventJson.get("publicId").asText());

        // Client A books event -> 201 with UUIDv7 only
        String bookingPayload = """
            {
              "eventPublicId": "%s",
              "numberOfParticipants": 2
            }
            """.formatted(eventPublicId);

        MvcResult bookingResult = mockMvc.perform(post("/api/event-bookings")
                .with(authentication(authA))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bookingPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.eventPublicId").value(eventPublicId.toString()))
            .andExpect(jsonPath("$.clientPublicId").value(clientA.getPublicId().toString()))
            .andReturn();
        JsonNode bookingJson = objectMapper.readTree(bookingResult.getResponse().getContentAsString());
        assertThat(bookingJson.has("id")).isFalse();
        assertThat(bookingJson.has("eventId")).isFalse();
        assertThat(bookingJson.has("userId")).isFalse();
        UUID bookingPublicId = UUID.fromString(bookingJson.get("publicId").asText());

        // Client B requesting or cancelling Client A's booking -> uniform anti-oracle 404
        mockMvc.perform(get("/api/event-bookings/" + bookingPublicId).with(authentication(authB)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));
        mockMvc.perform(put("/api/event-bookings/" + bookingPublicId + "/cancel").with(authentication(authB)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // Client A can read and cancel their own booking
        mockMvc.perform(get("/api/event-bookings/" + bookingPublicId).with(authentication(authA)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(bookingPublicId.toString()));
        mockMvc.perform(put("/api/event-bookings/" + bookingPublicId + "/cancel").with(authentication(authA)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    private User saveUser(String email, Role role) {
        User user = new User("Test", role.name(), email, null,
            "+33612345678", "10 Main St", LocalDate.of(1990, 1, 1), role);
        user.setEnabled(true);
        return userRepository.saveAndFlush(user);
    }

    private Authentication authFor(User user, Department dept, boolean activeEmployee, Set<Long> propertyIds) {
        UserPrincipal principal = new UserPrincipal(
            user.getId(),
            user.getPublicId(),
            user.getEmail(),
            user.getRole(),
            dept,
            activeEmployee,
            propertyIds,
            user.isEnabled()
        );
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }
}
