package com.MyBooking.common.security;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.employee.domain.Employee;
import com.MyBooking.employee.domain.EmployeeStatus;
import com.MyBooking.employee.repository.EmployeeRepository;
import com.MyBooking.hotel_management.HotelManagementApplication;
import com.MyBooking.reservation.domain.Reservation;
import com.MyBooking.reservation.domain.ReservationStatus;
import com.MyBooking.reservation.repository.ReservationRepository;
import com.MyBooking.room.domain.Room;
import com.MyBooking.room.domain.RoomStatus;
import com.MyBooking.room.domain.RoomType;
import com.MyBooking.room.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * IDP-T13: Consolidated Backend Threat-Model Verification Suite mapped 1:1 to
 * docs/security/milestone-idp-threat-model.md (T-01, T-06, T-07, T-08, T-11, T-12).
 *
 * <p>Complements unit/JWKS/controller suites ({@link JwksRotationAndAlgorithmSecurityTest},
 * {@link JwtAuthenticationConverterTest}, {@link FailFastSecretStartupTest},
 * {@link AllControllersUuidV7ContractAuditTest}, {@link HotelSecurityEvaluatorTest})
 * with end-to-end Spring MVC + JPA adversarial assertions.
 */
@SpringBootTest(classes = HotelManagementApplication.class)
@Import(TestSecurityConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IdpThreatModelVerificationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private User clientA;
    private User clientB;
    private User adminUser;
    private User inactiveEmployeeUser;
    private User unlinkedCollisionVictim;
    private Reservation clientBReservation;

    @BeforeEach
    void setUpFixtures() {
        transactionTemplate.executeWithoutResult(status -> {
            clientA = ensureMappedUser("t13-sub-client-a", "t13.client.a@mybooking.test", Role.CLIENT, true);
            clientB = ensureMappedUser("t13-sub-client-b", "t13.client.b@mybooking.test", Role.CLIENT, true);
            adminUser = ensureMappedUser("t13-sub-admin", "t13.admin@mybooking.test", Role.ADMIN, true);

            inactiveEmployeeUser = ensureMappedUser("t13-sub-inactive-emp", "t13.inactive.emp@mybooking.test", Role.EMPLOYEE, true);
            employeeRepository.findByUserId(inactiveEmployeeUser.getId())
                    .map(existing -> {
                        existing.setStatus(EmployeeStatus.INACTIVE);
                        return employeeRepository.saveAndFlush(existing);
                    })
                    .orElseGet(() -> employeeRepository.saveAndFlush(
                            new Employee(inactiveEmployeeUser, EmployeeStatus.INACTIVE, "Front Desk", Department.FRONT_DESK)));

            unlinkedCollisionVictim = userRepository.findByEmail("t13.unlinked.victim@mybooking.test")
                    .orElseGet(() -> {
                        User victim = new User("Victim", "Account", "t13.unlinked.victim@mybooking.test", null,
                                "+33600000099", "99 Legacy Ave", LocalDate.of(1988, 5, 10), Role.EMPLOYEE);
                        victim.setEnabled(true);
                        return userRepository.saveAndFlush(victim);
                    });

            Room room = roomRepository.findByNumber("T13-901")
                    .orElseGet(() -> roomRepository.saveAndFlush(
                            new Room("T13-901", RoomType.DELUXE, 2, new BigDecimal("199.00"), "USD", RoomStatus.AVAILABLE)));

            List<Reservation> existing = reservationRepository.findByClientId(clientB.getId());
            if (existing.isEmpty()) {
                Reservation r = new Reservation(
                        LocalDate.now().plusDays(10),
                        LocalDate.now().plusDays(12),
                        2,
                        new BigDecimal("398.00"),
                        "USD",
                        ReservationStatus.CONFIRMED,
                        clientB,
                        room
                );
                clientBReservation = reservationRepository.saveAndFlush(r);
            } else {
                clientBReservation = existing.get(0);
            }
        });
    }

    private User ensureMappedUser(String subject, String email, Role role, boolean enabled) {
        return userRepository.findByExternalIssuerAndExternalSubject(TestSecurityConfig.TEST_ISSUER, subject)
                .map(existing -> {
                    existing.setEnabled(enabled);
                    existing.setRole(role);
                    return userRepository.saveAndFlush(existing);
                })
                .orElseGet(() -> {
                    User u = new User("Threat", role.name(), email, null,
                            "+33611112222", "1 Security Way", LocalDate.of(1992, 3, 15), role);
                    u.setExternalIssuer(TestSecurityConfig.TEST_ISSUER);
                    u.setExternalSubject(subject);
                    u.setEmailVerified(true);
                    u.setEnabled(enabled);
                    return userRepository.saveAndFlush(u);
                });
    }

    private String signToken(String subject, String email, boolean emailVerified, List<String> roles) {
        Instant now = Instant.now();
        return TestSecurityConfig.signAccessToken(
                TestSecurityConfig.getTestRsaKey(),
                TestSecurityConfig.TEST_ISSUER,
                List.of(TestSecurityConfig.TEST_AUDIENCE),
                TestSecurityConfig.TEST_AZP,
                subject,
                null,
                email,
                emailVerified,
                roles,
                now.minusSeconds(5),
                now.plusSeconds(300)
        );
    }

    @Nested
    @DisplayName("T-01: Account Takeover & Case 3 Email-Collision Guard")
    class T01AccountTakeoverGuard {

        @Test
        @DisplayName("Unmapped (iss, sub) colliding with existing unlinked email fails closed (403) even when email_verified=true")
        void case3EmailCollisionMustFailClosedAndNeverAutoLink() throws Exception {
            String attackerToken = signToken(
                    "t13-attacker-sub-999",
                    unlinkedCollisionVictim.getEmail(),
                    true,
                    List.of("ROLE_CLIENT")
            );

            mockMvc.perform(get("/api/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + attackerToken))
                    .andExpect(status().isForbidden());

            User reloaded = userRepository.findByEmail(unlinkedCollisionVictim.getEmail()).orElseThrow();
            assertThat(reloaded.getExternalIssuer()).isNull();
            assertThat(reloaded.getExternalSubject()).isNull();
        }

        @Test
        @DisplayName("Unknown (iss, sub) asserting privileged ROLE_ADMIN cannot JIT-provision (403)")
        void privilegedRoleCannotJitProvision() throws Exception {
            String forgedAdminJitToken = signToken(
                    "t13-unknown-admin-sub",
                    "t13.new.admin.attempt@mybooking.test",
                    true,
                    List.of("ROLE_ADMIN")
            );

            mockMvc.perform(get("/api/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + forgedAdminJitToken))
                    .andExpect(status().isForbidden());

            assertThat(userRepository.findByEmail("t13.new.admin.attempt@mybooking.test")).isEmpty();
        }
    }

    @Nested
    @DisplayName("T-06 & T-08: BOLA/IDOR & Active-Employee Enforcement")
    class T06T08BolaAndEmployeeStatus {

        @Test
        @DisplayName("Client A requesting Client B's valid reservation UUIDv7 receives anti-oracle 404")
        void crossClientBolaReturnsAntiOracle404() throws Exception {
            String clientAToken = signToken("t13-sub-client-a", clientA.getEmail(), true, List.of("ROLE_CLIENT"));

            mockMvc.perform(get("/api/client/reservations/{publicId}", clientBReservation.getPublicId())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientAToken))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("INACTIVE employee with valid unexpired RS256 token is rejected (403)")
        void inactiveEmployeeRejectedFailClosed() throws Exception {
            String inactiveEmpToken = signToken(
                    "t13-sub-inactive-emp",
                    inactiveEmployeeUser.getEmail(),
                    true,
                    List.of("ROLE_EMPLOYEE")
            );

            mockMvc.perform(get("/api/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + inactiveEmpToken))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("T-07: Anti-Enumeration & Zero Sensitive-Field Serialization")
    class T07AntiEnumerationAndSanitization {

        @Test
        @DisplayName("Sequential integer probes on UUIDv7 routes return 400 Bad Request")
        void integerIdProbesReturn400() throws Exception {
            String adminToken = signToken("t13-sub-admin", adminUser.getEmail(), true, List.of("ROLE_ADMIN"));
            String clientAToken = signToken("t13-sub-client-a", clientA.getEmail(), true, List.of("ROLE_CLIENT"));

            mockMvc.perform(get("/api/rooms/1"))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(get("/api/client/reservations/1")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientAToken))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(get("/api/auth/users/1")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Nonexistent UUID and unowned peer UUID return identical 404 status/title (zero existence oracle)")
        void nonexistentAndUnownedUuidReturnIdentical404Shape() throws Exception {
            String clientAToken = signToken("t13-sub-client-a", clientA.getEmail(), true, List.of("ROLE_CLIENT"));
            UUID randomMissing = UUID.randomUUID();

            MvcResult unownedRes = mockMvc.perform(get("/api/client/reservations/{publicId}", clientBReservation.getPublicId())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientAToken))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.error").value("Not Found"))
                    .andExpect(jsonPath("$.message").value("Resource not found"))
                    .andReturn();

            MvcResult missingRes = mockMvc.perform(get("/api/client/reservations/{publicId}", randomMissing)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientAToken))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.error").value("Not Found"))
                    .andExpect(jsonPath("$.message").value("Resource not found"))
                    .andReturn();

            assertThat(unownedRes.getResponse().getStatus()).isEqualTo(missingRes.getResponse().getStatus());
            assertThat(unownedRes.getResponse().getContentAsString()).doesNotContain(clientB.getEmail());
        }

        @Test
        @DisplayName("GET /api/auth/me and /api/auth/users never leak password, externalSubject, externalIssuer, or internal BIGINT id")
        void authResponsesNeverLeakSensitiveInternalFields() throws Exception {
            String adminToken = signToken("t13-sub-admin", adminUser.getEmail(), true, List.of("ROLE_ADMIN"));

            MvcResult meResult = mockMvc.perform(get("/api/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.publicId").value(adminUser.getPublicId().toString()))
                    .andReturn();

            String meBody = meResult.getResponse().getContentAsString();
            assertThat(meBody).doesNotContain("\"password\"");
            assertThat(meBody).doesNotContain("\"externalSubject\"");
            assertThat(meBody).doesNotContain("\"externalIssuer\"");
            assertThat(meBody).doesNotContain("\"id\":");

            MvcResult usersResult = mockMvc.perform(get("/api/auth/users")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn();

            String usersBody = usersResult.getResponse().getContentAsString();
            assertThat(usersBody).doesNotContain("\"password\"");
            assertThat(usersBody).doesNotContain("\"externalSubject\"");
            assertThat(usersBody).doesNotContain("\"externalIssuer\"");
            assertThat(usersBody).doesNotContain("\"id\":");
        }
    }

    @Nested
    @DisplayName("T-11: Production Packaging & Legacy Endpoint Retirement")
    class T11ProductionPackagingAndLegacyRemoval {

        @Test
        @DisplayName("Retired legacy password auth endpoints /api/auth/login and /api/auth/register are unreachable")
        void legacyPasswordEndpointsAreRetired() throws Exception {
            MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"admin@example.com\",\"password\":\"admin123\"}"))
                    .andReturn();
            assertThat(loginRes.getResponse().getStatus()).isIn(401, 403, 404, 405, 410);

            MvcResult registerRes = mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"new@example.com\",\"password\":\"Pass123!\"}"))
                    .andReturn();
            assertThat(registerRes.getResponse().getStatus()).isIn(401, 403, 404, 405, 410);
        }

        @Test
        @DisplayName("TestSecurityConfig is strictly absent from compiled production classes (target/classes)")
        void testSecurityConfigAbsentFromProductionClasses() {
            Path prodTestSecurityClass = Path.of("target/classes/com/MyBooking/common/security/TestSecurityConfig.class");
            assertThat(Files.exists(prodTestSecurityClass))
                    .as("TestSecurityConfig must never be compiled into production target/classes")
                    .isFalse();
        }
    }

    @Nested
    @DisplayName("T-12: BFLA & OWASP API3:2023 Mass Assignment Invariance")
    class T12BflaAndMassAssignment {

        @Test
        @DisplayName("ROLE_CLIENT calling admin endpoints receives 403 Forbidden")
        void clientBlockedFromAdminEndpoints() throws Exception {
            String clientAToken = signToken("t13-sub-client-a", clientA.getEmail(), true, List.of("ROLE_CLIENT"));

            mockMvc.perform(get("/api/auth/users")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientAToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/admin/reservations")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientAToken))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("PUT /api/auth/profile ignores forged role, id, publicId, email, and enabled fields")
        void profileUpdateRejectsMassAssignmentOfProtectedFields() throws Exception {
            String clientAToken = signToken("t13-sub-client-a", clientA.getEmail(), true, List.of("ROLE_CLIENT"));
            UUID originalPublicId = clientA.getPublicId();
            Long originalId = clientA.getId();
            String originalEmail = clientA.getEmail();

            String maliciousPayload = """
                    {
                      "firstName": "UpdatedFirst",
                      "lastName": "UpdatedLast",
                      "phone": "+33699887766",
                      "address": "42 Verified St",
                      "birthDate": "1992-03-15",
                      "id": 999999,
                      "publicId": "00000000-0000-7000-8000-000000000099",
                      "role": "ADMIN",
                      "email": "hijacked@evil.example",
                      "enabled": false
                    }
                    """;

            mockMvc.perform(put("/api/auth/profile")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientAToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(maliciousPayload))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.firstName").value("UpdatedFirst"))
                    .andExpect(jsonPath("$.role").value("CLIENT"))
                    .andExpect(jsonPath("$.publicId").value(originalPublicId.toString()))
                    .andExpect(jsonPath("$.email").value(originalEmail))
                    .andExpect(jsonPath("$.enabled").value(true));

            User persisted = userRepository.findById(originalId).orElseThrow();
            assertThat(persisted.getRole()).isEqualTo(Role.CLIENT);
            assertThat(persisted.getPublicId()).isEqualTo(originalPublicId);
            assertThat(persisted.getEmail()).isEqualTo(originalEmail);
            assertThat(persisted.isEnabled()).isTrue();
            assertThat(persisted.getFirstName()).isEqualTo("UpdatedFirst");
        }
    }
}
