package com.MyBooking.employee.controller;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.employee.domain.*;
import com.MyBooking.employee.dto.EmployeeTrainingUpdateRequestDto;
import com.MyBooking.employee.dto.LeaveRequestCreateRequestDto;
import com.MyBooking.employee.dto.TaskUpdateRequestDto;
import com.MyBooking.employee.service.EmployeeService;
import com.MyBooking.hotel_management.HotelManagementApplication;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = HotelManagementApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmployeeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private EmployeeService employeeService;

    private User testUser;
    private Employee testEmployee;
    private EmployeeTask testTask;
    private LeaveRequest testLeaveRequest;
    private Training testTraining;
    private EmployeeTraining testEmployeeTraining;
    private Shift testShift;

    private static final Long EMPLOYEE_USER_ID = 10L;
    private static final Long SPOOFED_USER_ID = 9999L;
    private static final UUID USER_PUBLIC_ID = UUID.randomUUID();
    private static final UUID EMP_PUBLIC_ID = UUID.randomUUID();
    private static final UUID TASK_PUBLIC_ID = UUID.randomUUID();
    private static final UUID LEAVE_PUBLIC_ID = UUID.randomUUID();
    private static final UUID TRAINING_PUBLIC_ID = UUID.randomUUID();
    private static final UUID SHIFT_PUBLIC_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(EMPLOYEE_USER_ID);
        testUser.setPublicId(USER_PUBLIC_ID);
        testUser.setEmail("employee10@hotel.com");
        testUser.setFirstName("Alice");
        testUser.setLastName("Smith");
        testUser.setRole(Role.EMPLOYEE);

        testEmployee = new Employee(testUser, EmployeeStatus.ACTIVE, "Front Desk");
        testEmployee.setUserId(EMPLOYEE_USER_ID);
        testEmployee.setPublicId(EMP_PUBLIC_ID);

        testTask = new EmployeeTask(testUser, "Clean Lobby", "Thoroughly clean front lobby", TaskStatus.TODO);
        testTask.setId(101L);
        testTask.setPublicId(TASK_PUBLIC_ID);
        testTask.setNote("Standard note");

        testLeaveRequest = new LeaveRequest(testUser, LocalDate.now().plusDays(5), LocalDate.now().plusDays(10), LeaveRequestStatus.PENDING, "Vacation");
        testLeaveRequest.setId(201L);
        testLeaveRequest.setPublicId(LEAVE_PUBLIC_ID);

        testTraining = new Training("Fire Safety", LocalDate.now(), LocalDate.now().plusDays(2));
        testTraining.setId(301L);
        testTraining.setPublicId(TRAINING_PUBLIC_ID);

        testEmployeeTraining = new EmployeeTraining(testUser, testTraining, TrainingStatus.IN_PROGRESS);

        testShift = new Shift(testUser, LocalDateTime.now().plusHours(1), LocalDateTime.now().plusHours(9));
        testShift.setId(401L);
        testShift.setPublicId(SHIFT_PUBLIC_ID);

        when(employeeService.resolveEmployeePublicId(EMPLOYEE_USER_ID)).thenReturn(EMP_PUBLIC_ID);
    }

    private Authentication employeeAuth(Long userId, String email) {
        UserPrincipal principal = new UserPrincipal(
            userId, USER_PUBLIC_ID, email, Role.EMPLOYEE, Department.FRONT_DESK, true, Set.of(1L), true);
        return new UsernamePasswordAuthenticationToken(principal, "N/A", principal.getAuthorities());
    }

    private Authentication clientAuth(Long userId, String email) {
        UserPrincipal principal = new UserPrincipal(
            userId, UUID.randomUUID(), email, Role.CLIENT, null, false, Set.of(), true);
        return new UsernamePasswordAuthenticationToken(principal, "N/A", principal.getAuthorities());
    }

    @Nested
    @DisplayName("Authentication and Authorization Access Guards")
    class AccessControlTests {

        @Test
        @DisplayName("Unauthenticated request should return 401 Unauthorized")
        void unauthenticatedRequestShouldReturn401() throws Exception {
            mockMvc.perform(get("/api/employee/profile"))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Authenticated caller with non-employee role (ROLE_CLIENT) should return 403 Forbidden")
        void nonEmployeeRoleShouldReturn403() throws Exception {
            mockMvc.perform(get("/api/employee/profile")
                    .with(authentication(clientAuth(99L, "client@hotel.com"))))
                .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Zero Trust Identity: All 9 Endpoints derive userId from UserPrincipal and ignore X-User-Id")
    class ZeroTrustIdentityTests {

        @Test
        @DisplayName("1. GET /api/employee/profile should expose distinct employeePublicId & userPublicId and ignore X-User-Id")
        void getProfileResolvesFromPrincipal() throws Exception {
            when(employeeService.getEmployeeByUserId(EMPLOYEE_USER_ID)).thenReturn(testEmployee);

            mockMvc.perform(get("/api/employee/profile")
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeePublicId").value(EMP_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.userPublicId").value(USER_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.email").value("employee10@hotel.com"));

            verify(employeeService).getEmployeeByUserId(EMPLOYEE_USER_ID);
            verify(employeeService, never()).getEmployeeByUserId(SPOOFED_USER_ID);
        }

        @Test
        @DisplayName("2. GET /api/employee/tasks should resolve userId from principal and expose UUIDv7 publicId")
        void getTasksResolvesFromPrincipal() throws Exception {
            when(employeeService.getEmployeeTasks(eq(EMPLOYEE_USER_ID), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(testTask)));

            mockMvc.perform(get("/api/employee/tasks")
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].publicId").value(TASK_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.content[0].title").value("Clean Lobby"));

            verify(employeeService).getEmployeeTasks(eq(EMPLOYEE_USER_ID), isNull(), any(Pageable.class));
            verify(employeeService, never()).getEmployeeTasks(eq(SPOOFED_USER_ID), any(), any());
        }

        @Test
        @DisplayName("3. PUT /api/employee/tasks/{taskPublicId} should resolve userId from principal and ignore X-User-Id")
        void updateTaskResolvesFromPrincipal() throws Exception {
            when(employeeService.updateMyTaskByPublicId(eq(EMPLOYEE_USER_ID), eq(TASK_PUBLIC_ID), eq(TaskStatus.DONE), anyString()))
                .thenReturn(testTask);

            TaskUpdateRequestDto requestDto = new TaskUpdateRequestDto(TaskStatus.DONE, "Done well", null);

            mockMvc.perform(put("/api/employee/tasks/" + TASK_PUBLIC_ID)
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(requestDto))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicId").value(TASK_PUBLIC_ID.toString()));

            verify(employeeService).updateMyTaskByPublicId(EMPLOYEE_USER_ID, TASK_PUBLIC_ID, TaskStatus.DONE, "Done well");
            verify(employeeService, never()).updateMyTaskByPublicId(eq(SPOOFED_USER_ID), any(), any(), any());
        }

        @Test
        @DisplayName("4. POST /api/employee/leave-requests should resolve userId from principal and ignore X-User-Id")
        void createLeaveRequestResolvesFromPrincipal() throws Exception {
            LocalDate from = LocalDate.now().plusDays(2);
            LocalDate to = LocalDate.now().plusDays(5);
            LeaveRequestCreateRequestDto dto = new LeaveRequestCreateRequestDto(from, to, "Vacation");

            when(employeeService.createLeaveRequest(eq(EMPLOYEE_USER_ID), eq(from), eq(to), eq("Vacation")))
                .thenReturn(testLeaveRequest);

            mockMvc.perform(post("/api/employee/leave-requests")
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(dto))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.publicId").value(LEAVE_PUBLIC_ID.toString()));

            verify(employeeService).createLeaveRequest(EMPLOYEE_USER_ID, from, to, "Vacation");
            verify(employeeService, never()).createLeaveRequest(eq(SPOOFED_USER_ID), any(), any(), any());
        }

        @Test
        @DisplayName("5. GET /api/employee/leave-requests should resolve userId from principal and ignore X-User-Id")
        void getLeaveRequestsResolvesFromPrincipal() throws Exception {
            when(employeeService.getEmployeeLeaveRequests(eq(EMPLOYEE_USER_ID), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(testLeaveRequest)));

            mockMvc.perform(get("/api/employee/leave-requests")
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].publicId").value(LEAVE_PUBLIC_ID.toString()));

            verify(employeeService).getEmployeeLeaveRequests(eq(EMPLOYEE_USER_ID), isNull(), any(Pageable.class));
            verify(employeeService, never()).getEmployeeLeaveRequests(eq(SPOOFED_USER_ID), any(), any());
        }

        @Test
        @DisplayName("6. GET /api/employee/trainings should resolve userId from principal and expose composite UUIDv7")
        void getTrainingsResolvesFromPrincipal() throws Exception {
            when(employeeService.getEmployeeTrainings(eq(EMPLOYEE_USER_ID), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(testEmployeeTraining)));

            mockMvc.perform(get("/api/employee/trainings")
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].employeePublicId").value(EMP_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.content[0].trainingPublicId").value(TRAINING_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.content[0].trainingTitle").value("Fire Safety"));

            verify(employeeService).getEmployeeTrainings(eq(EMPLOYEE_USER_ID), isNull(), any(Pageable.class));
            verify(employeeService, never()).getEmployeeTrainings(eq(SPOOFED_USER_ID), any(), any());
        }

        @Test
        @DisplayName("7. PUT /api/employee/trainings/{trainingPublicId}/status should resolve userId from principal")
        void updateTrainingStatusResolvesFromPrincipal() throws Exception {
            EmployeeTrainingUpdateRequestDto requestDto = new EmployeeTrainingUpdateRequestDto(TrainingStatus.COMPLETED);

            when(employeeService.updateMyTrainingStatusByPublicId(eq(EMPLOYEE_USER_ID), eq(TRAINING_PUBLIC_ID), eq(TrainingStatus.COMPLETED)))
                .thenReturn(testEmployeeTraining);

            mockMvc.perform(put("/api/employee/trainings/" + TRAINING_PUBLIC_ID + "/status")
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(requestDto))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingPublicId").value(TRAINING_PUBLIC_ID.toString()));

            verify(employeeService).updateMyTrainingStatusByPublicId(EMPLOYEE_USER_ID, TRAINING_PUBLIC_ID, TrainingStatus.COMPLETED);
            verify(employeeService, never()).updateMyTrainingStatusByPublicId(eq(SPOOFED_USER_ID), any(), any());
        }

        @Test
        @DisplayName("8. GET /api/employee/shifts should resolve userId from principal and expose UUIDv7 publicId")
        void getShiftsResolvesFromPrincipal() throws Exception {
            when(employeeService.getEmployeeShifts(eq(EMPLOYEE_USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(testShift)));

            mockMvc.perform(get("/api/employee/shifts")
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].publicId").value(SHIFT_PUBLIC_ID.toString()));

            verify(employeeService).getEmployeeShifts(eq(EMPLOYEE_USER_ID), any(Pageable.class));
            verify(employeeService, never()).getEmployeeShifts(eq(SPOOFED_USER_ID), any());
        }

        @Test
        @DisplayName("9. GET /api/employee/availability should expose employeePublicId and ignore X-User-Id")
        void checkAvailabilityResolvesFromPrincipal() throws Exception {
            when(employeeService.isEmployeeAvailableForTask(EMPLOYEE_USER_ID)).thenReturn(true);
            when(employeeService.getEmployeeByUserId(EMPLOYEE_USER_ID)).thenReturn(testEmployee);

            mockMvc.perform(get("/api/employee/availability")
                    .with(authentication(employeeAuth(EMPLOYEE_USER_ID, "alice@hotel.com")))
                    .header("X-User-Id", SPOOFED_USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeePublicId").value(EMP_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.available").value(true));

            verify(employeeService).isEmployeeAvailableForTask(EMPLOYEE_USER_ID);
            verify(employeeService).getEmployeeByUserId(EMPLOYEE_USER_ID);
            verify(employeeService, never()).isEmployeeAvailableForTask(SPOOFED_USER_ID);
            verify(employeeService, never()).getEmployeeByUserId(SPOOFED_USER_ID);
        }
    }
}
