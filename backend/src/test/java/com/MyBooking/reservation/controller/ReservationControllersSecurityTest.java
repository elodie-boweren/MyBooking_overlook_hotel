package com.MyBooking.reservation.controller;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.hotel_management.HotelManagementApplication;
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
 * IDP-T08 (T-06, T-07, T-08, T-12):
 * MockMvc security & UUIDv7 contract tests across ClientReservationController,
 * EmployeeReservationController, and AdminReservationController.
 */
@SpringBootTest(classes = HotelManagementApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReservationControllersSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoomRepository roomRepository;

    @Test
    @DisplayName("IDP-T08 (T-06/T-07/API3): Client reservation CRUD uses UUIDv7, blocks mass assignment, and returns identical 404 anti-oracle for peer vs nonexistent UUID")
    void clientReservation_ShouldEnforceUuidV7BolaAntiOracleAndMassAssignment() throws Exception {
        User clientA = saveUser("res-a-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User clientB = saveUser("res-b-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        Room room = saveRoom("RES-" + UUID.randomUUID().toString().substring(0, 6));

        Authentication authA = authFor(clientA, null, false, Set.of());
        Authentication authB = authFor(clientB, null, false, Set.of());

        // Numeric ID rejected with 400 Bad Request
        mockMvc.perform(get("/api/client/reservations/1").with(authentication(authA)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'reservationPublicId'"));

        // Client A creates reservation with injected mass-assignment fields (clientPublicId, totalPrice, status, id)
        String createPayload = """
            {
              "id": 99999,
              "clientPublicId": "%s",
              "totalPrice": 0.01,
              "status": "CANCELLED",
              "roomPublicId": "%s",
              "checkIn": "%s",
              "checkOut": "%s",
              "numberOfGuests": 2,
              "currency": "EUR"
            }
            """.formatted(
                clientB.getPublicId(),
                room.getPublicId(),
                LocalDate.now().plusDays(10),
                LocalDate.now().plusDays(12)
            );

        MvcResult createResult = mockMvc.perform(post("/api/client/reservations")
                .with(authentication(authA))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.clientPublicId").value(clientA.getPublicId().toString()))
            .andExpect(jsonPath("$.roomPublicId").value(room.getPublicId().toString()))
            .andExpect(jsonPath("$.status").value("CONFIRMED"))
            .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        assertThat(createdJson.has("id")).isFalse();
        assertThat(createdJson.has("clientId")).isFalse();
        assertThat(createdJson.has("roomId")).isFalse();
        assertThat(createdJson.get("totalPrice").decimalValue()).isGreaterThan(BigDecimal.ONE);
        UUID resPublicId = UUID.fromString(createdJson.get("publicId").asText());

        // Anti-oracle parity: Client B requesting Client A's UUID vs nonexistent UUID return IDENTICAL 404 status & message
        MvcResult peerGet = mockMvc.perform(get("/api/client/reservations/" + resPublicId).with(authentication(authB)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"))
            .andReturn();
        MvcResult missingGet = mockMvc.perform(get("/api/client/reservations/" + UUID.randomUUID()).with(authentication(authB)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"))
            .andReturn();
        assertThat(objectMapper.readTree(peerGet.getResponse().getContentAsString()).get("message"))
            .isEqualTo(objectMapper.readTree(missingGet.getResponse().getContentAsString()).get("message"));

        // Client B cannot update or cancel Client A's reservation (uniform 404)
        String updatePayload = """
            {
              "checkIn": "%s",
              "checkOut": "%s",
              "numberOfGuests": 1
            }
            """.formatted(LocalDate.now().plusDays(15), LocalDate.now().plusDays(17));

        mockMvc.perform(put("/api/client/reservations/" + resPublicId)
                .with(authentication(authB))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updatePayload))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        mockMvc.perform(delete("/api/client/reservations/" + resPublicId).with(authentication(authB)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // Client A can read and cancel their own reservation
        mockMvc.perform(get("/api/client/reservations/" + resPublicId).with(authentication(authA)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(resPublicId.toString()));

        mockMvc.perform(delete("/api/client/reservations/" + resPublicId).with(authentication(authA)))
            .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("IDP-T08 (T-08): Employee reservation endpoints enforce activeEmployee/property scope and Admin reassign uses UUIDv7")
    void employeeAndAdminReservations_ShouldEnforceGuardsAndUuidV7() throws Exception {
        User client = saveUser("res-emp-client-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User employee = saveUser("res-emp-" + UUID.randomUUID() + "@test.com", Role.EMPLOYEE);
        User admin = saveUser("res-admin-" + UUID.randomUUID() + "@test.com", Role.ADMIN);
        Room room1 = saveRoom("R1-" + UUID.randomUUID().toString().substring(0, 6));
        Room room2 = saveRoom("R2-" + UUID.randomUUID().toString().substring(0, 6));

        Authentication clientAuth = authFor(client, null, false, Set.of());
        Authentication inactiveEmpAuth = authFor(employee, Department.FRONT_DESK, false, Set.of(1L));
        Authentication activeEmpAuth = authFor(employee, Department.FRONT_DESK, true, Set.of(1L));
        Authentication adminAuth = authFor(admin, Department.MANAGEMENT, false, Set.of(1L));

        String createPayload = """
            {
              "roomPublicId": "%s",
              "checkIn": "%s",
              "checkOut": "%s",
              "numberOfGuests": 2,
              "currency": "EUR"
            }
            """.formatted(room1.getPublicId(), LocalDate.now().plusDays(20), LocalDate.now().plusDays(22));

        MvcResult created = mockMvc.perform(post("/api/client/reservations")
                .with(authentication(clientAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createPayload))
            .andExpect(status().isCreated())
            .andReturn();
        UUID resPublicId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString()).get("publicId").asText());

        // INACTIVE employee -> 403 Forbidden
        mockMvc.perform(get("/api/employee/reservations/" + resPublicId).with(authentication(inactiveEmpAuth)))
            .andExpect(status().isForbidden());

        // Active employee -> 200 OK with UUIDv7 only
        MvcResult empGet = mockMvc.perform(get("/api/employee/reservations/" + resPublicId).with(authentication(activeEmpAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(resPublicId.toString()))
            .andReturn();
        assertThat(objectMapper.readTree(empGet.getResponse().getContentAsString()).has("id")).isFalse();

        // CLIENT cannot access admin endpoints -> 403
        mockMvc.perform(get("/api/admin/reservations/" + resPublicId).with(authentication(clientAuth)))
            .andExpect(status().isForbidden());

        // Admin reassigns reservation using UUIDv7 newRoomPublicId
        mockMvc.perform(post("/api/admin/reservations/" + resPublicId + "/reassign")
                .param("newRoomPublicId", room2.getPublicId().toString())
                .with(authentication(adminAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.roomPublicId").value(room2.getPublicId().toString()));
    }

    private Room saveRoom(String number) {
        Room room = new Room();
        room.setNumber(number);
        room.setRoomType(RoomType.DOUBLE);
        room.setCapacity(2);
        room.setPrice(new BigDecimal("150.00"));
        room.setCurrency("EUR");
        room.setStatus(RoomStatus.AVAILABLE);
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
