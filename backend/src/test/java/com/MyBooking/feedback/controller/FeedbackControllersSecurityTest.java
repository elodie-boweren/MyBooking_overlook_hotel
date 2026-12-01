package com.MyBooking.feedback.controller;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.hotel_management.HotelManagementApplication;
import com.MyBooking.reservation.domain.Reservation;
import com.MyBooking.reservation.domain.ReservationStatus;
import com.MyBooking.reservation.repository.ReservationRepository;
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
 * IDP-T08 (T-06, T-07, T-08, milestone-idp-architecture.md §8.2):
 * MockMvc security & UUIDv7 contract tests across FeedbackController,
 * FeedbackReplyController, and AdminFeedbackController.
 */
@SpringBootTest(classes = HotelManagementApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FeedbackControllersSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private ReservationRepository reservationRepository;

    @Test
    @DisplayName("IDP-T08: Feedback CRUD uses UUIDv7, omits userPublicId on client views, enforces anti-oracle 404 on peer mutations, and guards staff replies")
    void feedbackAndReplies_ShouldEnforceUuidV7BolaAndStaffGuards() throws Exception {
        User clientA = saveUser("fb-a-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User clientB = saveUser("fb-b-" + UUID.randomUUID() + "@test.com", Role.CLIENT);
        User employee = saveUser("fb-emp-" + UUID.randomUUID() + "@test.com", Role.EMPLOYEE);
        User admin = saveUser("fb-admin-" + UUID.randomUUID() + "@test.com", Role.ADMIN);

        Room room = saveRoom("FB-" + UUID.randomUUID().toString().substring(0, 6));
        Reservation resA = saveReservation(clientA, room);

        Authentication authA = authFor(clientA, null, false, Set.of());
        Authentication authB = authFor(clientB, null, false, Set.of());
        Authentication inactiveEmpAuth = authFor(employee, Department.FRONT_DESK, false, Set.of(1L));
        Authentication activeEmpAuth = authFor(employee, Department.FRONT_DESK, true, Set.of(1L));
        Authentication adminAuth = authFor(admin, Department.MANAGEMENT, false, Set.of(1L));

        // Numeric ID rejected with 400
        mockMvc.perform(get("/api/feedback/1").with(authentication(authA)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'feedbackPublicId'"));

        String createPayload = """
            {
              "reservationPublicId": "%s",
              "rating": 5,
              "comment": "Wonderful stay at the Overlook!"
            }
            """.formatted(resA.getPublicId());

        // Client B cannot submit feedback for Client A's reservation (uniform 404)
        mockMvc.perform(post("/api/feedback")
                .with(authentication(authB))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createPayload))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // Client A submits feedback -> 201 Created, zero internal id, userPublicId omitted on client view (§8.2)
        MvcResult createResult = mockMvc.perform(post("/api/feedback")
                .with(authentication(authA))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.reservationPublicId").value(resA.getPublicId().toString()))
            .andExpect(jsonPath("$.rating").value(5))
            .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        assertThat(createdJson.has("id")).isFalse();
        assertThat(createdJson.has("reservationId")).isFalse();
        assertThat(createdJson.has("userId")).isFalse();
        assertThat(createdJson.has("userPublicId")).isFalse();
        assertThat(createdJson.has("userEmail")).isFalse();
        UUID feedbackPublicId = UUID.fromString(createdJson.get("publicId").asText());

        // Client B cannot update or delete Client A's feedback (uniform 404 anti-oracle)
        String updatePayload = """
            {
              "rating": 1,
              "comment": "Hijacked review"
            }
            """;
        mockMvc.perform(put("/api/feedback/" + feedbackPublicId)
                .with(authentication(authB))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updatePayload))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        mockMvc.perform(delete("/api/feedback/" + feedbackPublicId).with(authentication(authB)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // Reply security: CLIENT -> 403, INACTIVE employee -> 403, ACTIVE employee -> 201 Created
        String replyPayload = """
            { "message": "Thank you for staying with us!" }
            """;
        mockMvc.perform(post("/api/feedback-replies/feedback/" + feedbackPublicId)
                .with(authentication(authA))
                .contentType(MediaType.APPLICATION_JSON)
                .content(replyPayload))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/feedback-replies/feedback/" + feedbackPublicId)
                .with(authentication(inactiveEmpAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(replyPayload))
            .andExpect(status().isForbidden());

        MvcResult replyResult = mockMvc.perform(post("/api/feedback-replies/feedback/" + feedbackPublicId)
                .with(authentication(adminAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content(replyPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.feedbackPublicId").value(feedbackPublicId.toString()))
            .andExpect(jsonPath("$.adminUserPublicId").value(admin.getPublicId().toString()))
            .andReturn();

        JsonNode replyJson = objectMapper.readTree(replyResult.getResponse().getContentAsString());
        assertThat(replyJson.has("id")).isFalse();
        assertThat(replyJson.has("feedbackId")).isFalse();
        assertThat(replyJson.has("adminUserId")).isFalse();

        // Admin view includes userPublicId and zero internal id
        MvcResult adminGet = mockMvc.perform(get("/api/admin/feedback/" + feedbackPublicId)
                .with(authentication(adminAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(feedbackPublicId.toString()))
            .andExpect(jsonPath("$.userPublicId").value(clientA.getPublicId().toString()))
            .andReturn();
        assertThat(objectMapper.readTree(adminGet.getResponse().getContentAsString()).has("id")).isFalse();

        // Non-admin denied on /api/admin/feedback/**
        mockMvc.perform(get("/api/admin/feedback/" + feedbackPublicId).with(authentication(authA)))
            .andExpect(status().isForbidden());
    }

    private Reservation saveReservation(User client, Room room) {
        Reservation reservation = new Reservation();
        reservation.setClient(client);
        reservation.setRoom(room);
        reservation.setCheckIn(LocalDate.now().minusDays(4));
        reservation.setCheckOut(LocalDate.now().minusDays(1));
        reservation.setNumberOfGuests(2);
        reservation.setTotalPrice(new BigDecimal("450.00"));
        reservation.setCurrency("EUR");
        reservation.setStatus(ReservationStatus.CONFIRMED);
        return reservationRepository.saveAndFlush(reservation);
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
