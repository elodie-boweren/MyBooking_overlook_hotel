package com.MyBooking.room.controller;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.hotel_management.HotelManagementApplication;
import com.MyBooking.installation.domain.Installation;
import com.MyBooking.installation.domain.InstallationType;
import com.MyBooking.installation.repository.InstallationRepository;
import com.MyBooking.room.domain.Room;
import com.MyBooking.room.domain.RoomStatus;
import com.MyBooking.room.domain.RoomType;
import com.MyBooking.room.repository.RoomRepository;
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
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * IDP-T08: RoomController and InstallationController UUIDv7 contract,
 * raw-entity elimination (Discrepancy D-05), mass-assignment defense (API3:2023),
 * active-employee / single-property guards, and numeric-ID 400 rejection.
 */
@SpringBootTest(classes = HotelManagementApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoomAndInstallationControllerSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoomRepository roomRepository;
    @Autowired private InstallationRepository installationRepository;
    @Autowired private UserRepository userRepository;

    @Test
    @DisplayName("IDP-T08: Room endpoints expose UUIDv7 publicId with zero internal id/version and reject numeric IDs")
    void roomEndpoints_ShouldExposeUuidV7AndRejectNumericIds() throws Exception {
        User client = saveUser("room-client-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User admin = saveUser("room-admin-" + UUID.randomUUID() + "@test.com", Role.ADMIN);
        Authentication clientAuth = authFor(client, null, false, Set.of());
        Authentication adminAuth = authFor(admin, Department.MANAGEMENT, false, Set.of(1L));

        Room room = saveRoom("R-" + UUID.randomUUID().toString().substring(0, 6));

        // Numeric ID rejected with 400
        mockMvc.perform(get("/api/rooms/1").with(authentication(clientAuth)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'roomPublicId'"));

        // Unknown UUID returns uniform 404
        mockMvc.perform(get("/api/rooms/" + UUID.randomUUID()).with(authentication(clientAuth)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // GET room by UUIDv7 exposes publicId, zero id/version
        MvcResult getResult = mockMvc.perform(get("/api/rooms/" + room.getPublicId()).with(authentication(clientAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(room.getPublicId().toString()))
            .andReturn();
        JsonNode roomJson = objectMapper.readTree(getResult.getResponse().getContentAsString());
        assertThat(roomJson.has("id")).isFalse();
        assertThat(roomJson.has("version")).isFalse();

        // Availability endpoint uses roomPublicId
        MvcResult availResult = mockMvc.perform(get("/api/rooms/" + room.getPublicId() + "/availability")
                .with(authentication(clientAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.roomPublicId").value(room.getPublicId().toString()))
            .andReturn();
        assertThat(objectMapper.readTree(availResult.getResponse().getContentAsString()).has("roomId")).isFalse();

        // Client cannot mutate rooms (403)
        String updatePayload = """
            {
              "id": 99999,
              "publicId": "%s",
              "version": 77,
              "number": "%s",
              "roomType": "DELUXE",
              "capacity": 3,
              "price": 240.00,
              "currency": "EUR",
              "description": "Updated Deluxe Room",
              "status": "AVAILABLE"
            }
            """.formatted(UUID.randomUUID(), room.getNumber());

        mockMvc.perform(put("/api/rooms/" + room.getPublicId())
                .with(authentication(clientAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updatePayload))
            .andExpect(status().isForbidden());

        // Admin update ignores injected id/publicId/version
        UUID originalPublicId = room.getPublicId();
        MvcResult putResult = mockMvc.perform(put("/api/rooms/" + originalPublicId)
                .with(authentication(adminAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updatePayload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(originalPublicId.toString()))
            .andExpect(jsonPath("$.roomType").value("DELUXE"))
            .andReturn();

        JsonNode updatedJson = objectMapper.readTree(putResult.getResponse().getContentAsString());
        assertThat(updatedJson.has("id")).isFalse();
        assertThat(updatedJson.has("version")).isFalse();

        Room reloaded = roomRepository.findByPublicId(originalPublicId).orElseThrow();
        assertThat(reloaded.getPublicId()).isEqualTo(originalPublicId);
        assertThat(reloaded.getRoomType()).isEqualTo(RoomType.DELUXE);

        // Admin delete by UUIDv7
        mockMvc.perform(delete("/api/rooms/" + originalPublicId).with(authentication(adminAuth)))
            .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("IDP-T08: Employee room status endpoints enforce activeEmployee and single-property scope")
    void employeeRoomEndpoints_ShouldEnforceActiveEmployeeAndPropertyScope() throws Exception {
        User employee = saveUser("room-emp-" + UUID.randomUUID() + "@test.com", Role.EMPLOYEE);
        Room room = saveRoom("E-" + UUID.randomUUID().toString().substring(0, 6));

        Authentication inactiveEmpAuth = authFor(employee, Department.HOUSEKEEPING, false, Set.of(1L));
        Authentication wrongPropEmpAuth = authFor(employee, Department.HOUSEKEEPING, true, Set.of());
        Authentication activeEmpAuth = authFor(employee, Department.HOUSEKEEPING, true, Set.of(1L));

        String statusPayload = """
            { "newStatus": "OUT_OF_SERVICE" }
            """;

        // INACTIVE employee -> 403
        mockMvc.perform(put("/api/rooms/employee/" + room.getPublicId() + "/status")
                .with(authentication(inactiveEmpAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(statusPayload))
            .andExpect(status().isForbidden());

        // Employee without default property access -> 403
        mockMvc.perform(put("/api/rooms/employee/" + room.getPublicId() + "/status")
                .with(authentication(wrongPropEmpAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(statusPayload))
            .andExpect(status().isForbidden());

        // Active employee with property access -> 200 OK without internal id
        MvcResult okResult = mockMvc.perform(put("/api/rooms/employee/" + room.getPublicId() + "/status")
                .with(authentication(activeEmpAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(statusPayload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(room.getPublicId().toString()))
            .andExpect(jsonPath("$.status").value("OUT_OF_SERVICE"))
            .andReturn();

        assertThat(objectMapper.readTree(okResult.getResponse().getContentAsString()).has("id")).isFalse();
    }

    @Test
    @DisplayName("IDP-T08: Installation endpoints expose UUIDv7 publicId with zero internal id and reject numeric IDs")
    void installationEndpoints_ShouldExposeUuidV7AndRejectNumericIds() throws Exception {
        User client = saveUser("inst-client-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        Authentication clientAuth = authFor(client, null, false, Set.of());

        Installation inst = new Installation(
            "Overlook Spa " + UUID.randomUUID().toString().substring(0, 6),
            InstallationType.SPA_ROOM,
            12,
            new BigDecimal("85.00"),
            "EUR"
        );
        inst.setDescription("Thermal spa room");
        inst = installationRepository.saveAndFlush(inst);

        // Numeric ID rejected with 400
        mockMvc.perform(get("/api/installations/1").with(authentication(clientAuth)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'installationPublicId'"));

        // Unknown UUID returns uniform 404
        mockMvc.perform(get("/api/installations/" + UUID.randomUUID()).with(authentication(clientAuth)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // GET by UUIDv7 returns publicId, zero internal id
        MvcResult getResult = mockMvc.perform(get("/api/installations/" + inst.getPublicId())
                .with(authentication(clientAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(inst.getPublicId().toString()))
            .andExpect(jsonPath("$.name").value(inst.getName()))
            .andReturn();
        assertThat(objectMapper.readTree(getResult.getResponse().getContentAsString()).has("id")).isFalse();

        // GET all returns list with publicId, zero internal id
        MvcResult listResult = mockMvc.perform(get("/api/installations").with(authentication(clientAuth)))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode listJson = objectMapper.readTree(listResult.getResponse().getContentAsString());
        assertThat(listJson.isArray()).isTrue();
        assertThat(listJson.size()).isGreaterThanOrEqualTo(1);
        assertThat(listJson.get(0).has("id")).isFalse();
        assertThat(listJson.get(0).has("publicId")).isTrue();
    }

    private Room saveRoom(String number) {
        Room room = new Room();
        room.setNumber(number);
        room.setRoomType(RoomType.DOUBLE);
        room.setCapacity(2);
        room.setPrice(new BigDecimal("180.00"));
        room.setCurrency("EUR");
        room.setStatus(RoomStatus.AVAILABLE);
        room.setDescription("Classic mountain view room");
        return roomRepository.saveAndFlush(room);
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
