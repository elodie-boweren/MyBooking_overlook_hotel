package com.MyBooking.loyalty.controller;

import com.MyBooking.announcement.domain.Announcement;
import com.MyBooking.announcement.domain.AnnouncementPriority;
import com.MyBooking.announcement.domain.AnnouncementStatus;
import com.MyBooking.announcement.repository.AnnouncementRepository;
import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.employee.domain.Employee;
import com.MyBooking.employee.domain.EmployeeStatus;
import com.MyBooking.employee.repository.EmployeeRepository;
import com.MyBooking.hotel_management.HotelManagementApplication;
import com.MyBooking.loyalty.domain.LoyaltyAccount;
import com.MyBooking.loyalty.repository.LoyaltyAccountRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * IDP-T09 (T-06, T-07, T-08, T-12):
 * Real-DB MockMvc security tests for LoyaltyController, AdminLoyaltyController,
 * and AnnouncementController covering UUIDv7 contracts, BOLA anti-oracle 404s,
 * department ABAC, INACTIVE employee 403s, and mass-assignment defense.
 */
@SpringBootTest(classes = HotelManagementApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoyaltyAndAnnouncementSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private LoyaltyAccountRepository loyaltyAccountRepository;
    @Autowired private AnnouncementRepository announcementRepository;
    @Autowired private org.springframework.transaction.support.TransactionTemplate transactionTemplate;

    @Test
    @DisplayName("IDP-T09: Loyalty endpoints enforce UUIDv7, uniform anti-oracle 404 on peer accounts, and ignore spoofed userPublicId on redeem")
    void loyaltyEndpoints_ShouldEnforceUuidV7BolaAndRedeemSelfBinding() throws Exception {
        User clientA = saveUser("loy-sec-a-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User clientB = saveUser("loy-sec-b-" + UUID.randomUUID() + "@test.com", Role.CLIENT);

        LoyaltyAccount accA = new LoyaltyAccount();
        accA.setUser(clientA);
        accA.setBalance(500);
        accA = loyaltyAccountRepository.saveAndFlush(accA);

        LoyaltyAccount accB = new LoyaltyAccount();
        accB.setUser(clientB);
        accB.setBalance(900);
        accB = loyaltyAccountRepository.saveAndFlush(accB);

        Authentication authA = authFor(clientA, null, false, Set.of());

        // Numeric ID rejected with 400
        mockMvc.perform(get("/api/loyalty/account/1").with(authentication(authA)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'accountPublicId'"));

        // Peer lookup returns uniform anti-oracle 404
        mockMvc.perform(get("/api/loyalty/account/" + accB.getPublicId()).with(authentication(authA)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));
        mockMvc.perform(get("/api/loyalty/account/user/" + clientB.getPublicId()).with(authentication(authA)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // Own account returns UUIDv7 only, zero internal id/userId
        MvcResult ownAcc = mockMvc.perform(get("/api/loyalty/account/" + accA.getPublicId()).with(authentication(authA)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(accA.getPublicId().toString()))
            .andExpect(jsonPath("$.userPublicId").value(clientA.getPublicId().toString()))
            .andReturn();
        JsonNode accJson = objectMapper.readTree(ownAcc.getResponse().getContentAsString());
        assertThat(accJson.has("id")).isFalse();
        assertThat(accJson.has("userId")).isFalse();

        // Client A redeems points while injecting Client B's userPublicId -> ignored; deducts only from Client A
        String spoofedRedeem = """
            {
              "userPublicId": "%s",
              "points": 100,
              "reason": "Spa voucher"
            }
            """.formatted(clientB.getPublicId());

        MvcResult redeemRes = mockMvc.perform(post("/api/loyalty/redeem")
                .with(authentication(authA))
                .contentType(MediaType.APPLICATION_JSON)
                .content(spoofedRedeem))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.userPublicId").value(clientA.getPublicId().toString()))
            .andReturn();
        JsonNode txJson = objectMapper.readTree(redeemRes.getResponse().getContentAsString());
        assertThat(txJson.has("id")).isFalse();
        assertThat(txJson.has("accountId")).isFalse();
        assertThat(txJson.has("userId")).isFalse();

        assertThat(loyaltyAccountRepository.findById(accA.getId()).orElseThrow().getBalance()).isEqualTo(400);
        assertThat(loyaltyAccountRepository.findById(accB.getId()).orElseThrow().getBalance()).isEqualTo(900);
    }

    @Test
    @DisplayName("IDP-T09: AnnouncementController enforces Department ABAC (404 cross-department), INACTIVE employee 403, and UUIDv7")
    void announcementEndpoints_ShouldEnforceDepartmentAbacAndActiveEmployee() throws Exception {
        User[] users = new User[3];
        Announcement[] announcements = new Announcement[1];
        transactionTemplate.executeWithoutResult(status -> {
            User admin = saveUser("ann-admin-" + UUID.randomUUID() + "@test.com", Role.ADMIN);
            User cleaningUser = saveUser("ann-clean-" + UUID.randomUUID() + "@test.com", Role.EMPLOYEE);
            User maintUser = saveUser("ann-maint-" + UUID.randomUUID() + "@test.com", Role.EMPLOYEE);

            employeeRepository.saveAndFlush(new Employee(cleaningUser, EmployeeStatus.ACTIVE, "Housekeeper", Department.HOUSEKEEPING));
            employeeRepository.saveAndFlush(new Employee(maintUser, EmployeeStatus.ACTIVE, "Technician", Department.MAINTENANCE));

            Announcement maintAnnouncement = new Announcement();
            maintAnnouncement.setTitle("Boiler Inspection");
            maintAnnouncement.setContent("Check boiler pressure at 06:00");
            maintAnnouncement.setCreatedBy(admin);
            maintAnnouncement.setPriority(AnnouncementPriority.HIGH);
            maintAnnouncement.setStatus(AnnouncementStatus.PUBLISHED);
            maintAnnouncement.setTargetDepartment(Department.MAINTENANCE);
            maintAnnouncement.setTargetRole(Role.EMPLOYEE);
            announcements[0] = announcementRepository.saveAndFlush(maintAnnouncement);
            users[0] = admin;
            users[1] = cleaningUser;
            users[2] = maintUser;
        });
        User cleaningUser = users[1];
        User maintUser = users[2];
        Announcement maintAnnouncement = announcements[0];

        Authentication cleaningAuth = authFor(cleaningUser, Department.HOUSEKEEPING, true, Set.of(1L));
        Authentication maintAuth = authFor(maintUser, Department.MAINTENANCE, true, Set.of(1L));
        Authentication inactiveMaintAuth = authFor(maintUser, Department.MAINTENANCE, false, Set.of(1L));

        // Numeric ID rejected with 400
        mockMvc.perform(get("/api/announcements/1").with(authentication(maintAuth)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'announcementPublicId'"));

        // INACTIVE employee -> 403 Forbidden
        mockMvc.perform(get("/api/announcements/" + maintAnnouncement.getPublicId()).with(authentication(inactiveMaintAuth)))
            .andExpect(status().isForbidden());

        // HOUSEKEEPING employee accessing MAINTENANCE announcement -> uniform anti-oracle 404
        mockMvc.perform(get("/api/announcements/" + maintAnnouncement.getPublicId()).with(authentication(cleaningAuth)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));
        mockMvc.perform(post("/api/announcements/" + maintAnnouncement.getPublicId() + "/replies")
                .with(authentication(cleaningAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Unauthorized reply\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // MAINTENANCE employee reads & replies -> 200 / 201 with UUIDv7 only
        MvcResult readRes = mockMvc.perform(get("/api/announcements/" + maintAnnouncement.getPublicId()).with(authentication(maintAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(maintAnnouncement.getPublicId().toString()))
            .andReturn();
        assertThat(objectMapper.readTree(readRes.getResponse().getContentAsString()).has("id")).isFalse();

        MvcResult replyRes = mockMvc.perform(post("/api/announcements/" + maintAnnouncement.getPublicId() + "/replies")
                .with(authentication(maintAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Boiler checked\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.announcementPublicId").value(maintAnnouncement.getPublicId().toString()))
            .andReturn();
        assertThat(objectMapper.readTree(replyRes.getResponse().getContentAsString()).has("id")).isFalse();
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
