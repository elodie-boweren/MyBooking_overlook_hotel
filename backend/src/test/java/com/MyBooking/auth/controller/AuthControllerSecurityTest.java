package com.MyBooking.auth.controller;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.hotel_management.HotelManagementApplication;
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
 * IDP-T08: AuthController UUIDv7 contract, raw-entity elimination,
 * OWASP API3:2023 mass-assignment defense, and anti-oracle verification.
 */
@SpringBootTest(classes = HotelManagementApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @Test
    @DisplayName("IDP-T08: GET /api/auth/me and /profile return UUIDv7 publicId with zero internal id or password")
    void getMeAndProfile_ShouldExposeOnlyPublicIdWithoutInternalId() throws Exception {
        User client = saveUser("auth-me-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        Authentication auth = authFor(client, null, false);

        MvcResult meResult = mockMvc.perform(get("/api/auth/me").with(authentication(auth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(client.getPublicId().toString()))
            .andExpect(jsonPath("$.email").value(client.getEmail()))
            .andReturn();

        JsonNode meJson = objectMapper.readTree(meResult.getResponse().getContentAsString());
        assertThat(meJson.has("id")).isFalse();
        assertThat(meJson.has("password")).isFalse();

        MvcResult profileResult = mockMvc.perform(get("/api/auth/profile").with(authentication(auth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(client.getPublicId().toString()))
            .andReturn();

        JsonNode profileJson = objectMapper.readTree(profileResult.getResponse().getContentAsString());
        assertThat(profileJson.has("id")).isFalse();
        assertThat(profileJson.has("password")).isFalse();
    }

    @Test
    @DisplayName("IDP-T08 (API3:2023): PUT /api/auth/profile blocks mass assignment of role, enabled, id, publicId, and email")
    void updateProfile_ShouldIgnoreProtectedMassAssignmentFields() throws Exception {
        User client = saveUser("auth-mass-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        UUID originalPublicId = client.getPublicId();
        String originalEmail = client.getEmail();
        Authentication auth = authFor(client, null, false);

        String maliciousPayload = """
            {
              "id": 999999,
              "publicId": "%s",
              "email": "escalated@evil.com",
              "role": "ADMIN",
              "enabled": false,
              "password": "InjectedPassword123!",
              "firstName": "Updated",
              "lastName": "Client",
              "phone": "+33699998888",
              "address": "42 Overlook Ave",
              "birthDate": "1992-05-15"
            }
            """.formatted(UUID.randomUUID());

        MvcResult result = mockMvc.perform(put("/api/auth/profile")
                .with(authentication(auth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(maliciousPayload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(originalPublicId.toString()))
            .andExpect(jsonPath("$.firstName").value("Updated"))
            .andExpect(jsonPath("$.role").value("CLIENT"))
            .andExpect(jsonPath("$.enabled").value(true))
            .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.has("id")).isFalse();
        assertThat(body.has("password")).isFalse();

        User reloaded = userRepository.findById(client.getId()).orElseThrow();
        assertThat(reloaded.getRole()).isEqualTo(Role.CLIENT);
        assertThat(reloaded.isEnabled()).isTrue();
        assertThat(reloaded.getEmail()).isEqualTo(originalEmail);
        assertThat(reloaded.getPublicId()).isEqualTo(originalPublicId);
        assertThat(reloaded.getFirstName()).isEqualTo("Updated");
    }

    @Test
    @DisplayName("IDP-T08: Notification preferences return narrow DTO scoped by userPublicId with no internal id or nested user")
    void notificationPreferences_ShouldReturnNarrowDtoWithoutInternalId() throws Exception {
        User client = saveUser("auth-notif-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        Authentication auth = authFor(client, null, false);

        String updatePayload = """
            {
              "notificationType": "RESERVATION",
              "emailEnabled": true,
              "smsEnabled": false,
              "pushEnabled": true
            }
            """;

        MvcResult putResult = mockMvc.perform(put("/api/auth/notification-preferences")
                .with(authentication(auth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updatePayload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userPublicId").value(client.getPublicId().toString()))
            .andExpect(jsonPath("$.notificationType").value("RESERVATION"))
            .andExpect(jsonPath("$.emailEnabled").value(true))
            .andReturn();

        JsonNode putJson = objectMapper.readTree(putResult.getResponse().getContentAsString());
        assertThat(putJson.has("id")).isFalse();
        assertThat(putJson.has("user")).isFalse();

        MvcResult getResult = mockMvc.perform(get("/api/auth/notification-preferences").with(authentication(auth)))
            .andExpect(status().isOk())
            .andReturn();

        JsonNode listJson = objectMapper.readTree(getResult.getResponse().getContentAsString());
        assertThat(listJson.isArray()).isTrue();
        assertThat(listJson.size()).isGreaterThanOrEqualTo(1);
        assertThat(listJson.get(0).has("id")).isFalse();
        assertThat(listJson.get(0).has("user")).isFalse();
        assertThat(listJson.get(0).get("userPublicId").asText()).isEqualTo(client.getPublicId().toString());
    }

    @Test
    @DisplayName("IDP-T08: Admin /api/auth/users/{publicId} rejects numeric IDs (400), denies CLIENT (403), and handles UUIDv7 CRUD")
    void adminUsersEndpoints_ShouldEnforceUuidV7AndRbac() throws Exception {
        User client = saveUser("auth-rbac-client-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User admin = saveUser("auth-rbac-admin-" + UUID.randomUUID() + "@test.com", Role.ADMIN);
        Authentication clientAuth = authFor(client, null, false);
        Authentication adminAuth = authFor(admin, Department.MANAGEMENT, false);

        // Numeric ID rejected cleanly with 400 Bad Request
        mockMvc.perform(get("/api/auth/users/1").with(authentication(adminAuth)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'publicId'"));

        // Non-admin receives 403 Forbidden
        mockMvc.perform(get("/api/auth/users").with(authentication(clientAuth)))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/auth/users/" + client.getPublicId()).with(authentication(clientAuth)))
            .andExpect(status().isForbidden());

        // Admin reads existing user by UUIDv7 without internal id
        MvcResult getExisting = mockMvc.perform(get("/api/auth/users/" + client.getPublicId()).with(authentication(adminAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(client.getPublicId().toString()))
            .andReturn();
        assertThat(objectMapper.readTree(getExisting.getResponse().getContentAsString()).has("id")).isFalse();

        // Unknown UUID returns uniform anti-oracle 404
        mockMvc.perform(get("/api/auth/users/" + UUID.randomUUID()).with(authentication(adminAuth)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // Admin provisions federated user without password
        String newEmail = "federated-" + UUID.randomUUID() + "@test.com";
        String createPayload = """
            {
              "email": "%s",
              "firstName": "Federated",
              "lastName": "Staff",
              "phone": "+33611223344",
              "address": "1 Hotel Way",
              "birthDate": "1988-03-10",
              "role": "EMPLOYEE",
              "externalIssuer": "https://idp.overlook.local/realms/mybooking",
              "externalSubject": "kc-sub-%s"
            }
            """.formatted(newEmail, UUID.randomUUID());

        MvcResult createResult = mockMvc.perform(post("/api/auth/users")
                .with(authentication(adminAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value(newEmail))
            .andExpect(jsonPath("$.role").value("EMPLOYEE"))
            .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        assertThat(createdJson.has("id")).isFalse();
        assertThat(createdJson.has("password")).isFalse();
        UUID createdPublicId = UUID.fromString(createdJson.get("publicId").asText());

        User persisted = userRepository.findByPublicId(createdPublicId).orElseThrow();
        assertThat(persisted.getPassword()).isNull();

        // Admin updates user by UUIDv7
        String updatePayload = """
            {
              "email": "%s",
              "firstName": "UpdatedFed",
              "lastName": "Staff",
              "phone": "+33611223344",
              "address": "2 Hotel Way",
              "birthDate": "1988-03-10",
              "role": "EMPLOYEE",
              "enabled": false
            }
            """.formatted(newEmail);

        mockMvc.perform(put("/api/auth/users/" + createdPublicId)
                .with(authentication(adminAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updatePayload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(createdPublicId.toString()))
            .andExpect(jsonPath("$.firstName").value("UpdatedFed"))
            .andExpect(jsonPath("$.enabled").value(false));

        // Admin deletes user by UUIDv7
        mockMvc.perform(delete("/api/auth/users/" + createdPublicId).with(authentication(adminAuth)))
            .andExpect(status().isNoContent());

        assertThat(userRepository.findByPublicId(createdPublicId)).isEmpty();
    }

    private User saveUser(String email, Role role) {
        User user = new User("Test", role.name(), email, null,
            "+33612345678", "10 Main St", LocalDate.of(1990, 1, 1), role);
        user.setEnabled(true);
        return userRepository.saveAndFlush(user);
    }

    private Authentication authFor(User user, Department dept, boolean activeEmployee) {
        UserPrincipal principal = new UserPrincipal(
            user.getId(),
            user.getPublicId(),
            user.getEmail(),
            user.getRole(),
            dept,
            activeEmployee,
            user.getRole() == Role.CLIENT ? Set.of() : Set.of(1L),
            user.isEnabled()
        );
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }
}
