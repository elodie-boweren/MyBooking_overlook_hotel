package com.MyBooking.employee.controller;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.employee.domain.Employee;
import com.MyBooking.employee.domain.EmployeeStatus;
import com.MyBooking.employee.domain.EmployeeTask;
import com.MyBooking.employee.domain.TaskStatus;
import com.MyBooking.employee.repository.EmployeeRepository;
import com.MyBooking.employee.repository.EmployeeTaskRepository;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * IDP-T09 (19th Tier A Entity / T-06 / T-07 / T-08):
 * Real-DB MockMvc security tests for EmployeeController and AdminEmployeeController
 * verifying dedicated Employee.publicId vs User.publicId separation, INACTIVE employee 403,
 * cross-employee task anti-oracle 404, and numeric-ID 400 rejection.
 */
@SpringBootTest(classes = HotelManagementApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmployeeControllersSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private EmployeeTaskRepository employeeTaskRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    @Test
    @DisplayName("IDP-T09: AdminEmployeeController resolves dedicated Employee.publicId (not User.publicId), enforces INACTIVE 403 and cross-employee task 404")
    void employeeControllers_ShouldEnforceDedicatedEmployeePublicIdInactive403AndTaskBola() throws Exception {
        User[] users = new User[3];
        Employee[] employees = new Employee[2];
        EmployeeTask[] tasks = new EmployeeTask[1];

        transactionTemplate.executeWithoutResult(status -> {
            User admin = saveUser("emp-sec-admin-" + UUID.randomUUID() + "@test.com", Role.ADMIN);
            User empAUser = saveUser("emp-sec-a-" + UUID.randomUUID() + "@test.com", Role.EMPLOYEE);
            User empBUser = saveUser("emp-sec-b-" + UUID.randomUUID() + "@test.com", Role.EMPLOYEE);

            Employee empA = employeeRepository.saveAndFlush(new Employee(empAUser, EmployeeStatus.ACTIVE, "Receptionist", Department.FRONT_DESK));
            Employee empB = employeeRepository.saveAndFlush(new Employee(empBUser, EmployeeStatus.ACTIVE, "Technician", Department.MAINTENANCE));
            EmployeeTask taskA = employeeTaskRepository.saveAndFlush(
                new EmployeeTask(empAUser, "Inspect Suite 237", "Check heating", TaskStatus.TODO));

            users[0] = admin;
            users[1] = empAUser;
            users[2] = empBUser;
            employees[0] = empA;
            employees[1] = empB;
            tasks[0] = taskA;
        });

        User admin = users[0];
        User empAUser = users[1];
        User empBUser = users[2];
        Employee empA = employees[0];
        EmployeeTask taskA = tasks[0];

        assertThat(empA.getPublicId()).isNotEqualTo(empAUser.getPublicId());

        Authentication adminAuth = authFor(admin, Department.MANAGEMENT, false, Set.of(1L));
        Authentication empAAuth = authFor(empAUser, Department.FRONT_DESK, true, Set.of(1L));
        Authentication empBAuth = authFor(empBUser, Department.MAINTENANCE, true, Set.of(1L));
        Authentication inactiveEmpAuth = authFor(empAUser, Department.FRONT_DESK, false, Set.of(1L));

        // Numeric ID rejected with 400
        mockMvc.perform(get("/api/admin/employees/1").with(authentication(adminAuth)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Invalid UUID format for parameter 'employeePublicId'"));

        // Admin lookup using dedicated Employee.publicId succeeds and exposes distinct employeePublicId & userPublicId
        MvcResult getByEmpId = mockMvc.perform(get("/api/admin/employees/" + empA.getPublicId()).with(authentication(adminAuth)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.employeePublicId").value(empA.getPublicId().toString()))
            .andExpect(jsonPath("$.userPublicId").value(empAUser.getPublicId().toString()))
            .andReturn();
        JsonNode empJson = objectMapper.readTree(getByEmpId.getResponse().getContentAsString());
        assertThat(empJson.has("userId")).isFalse();
        assertThat(empJson.has("id")).isFalse();

        // Admin lookup using User.publicId instead of Employee.publicId returns 404 (distinct Tier A entity!)
        mockMvc.perform(get("/api/admin/employees/" + empAUser.getPublicId()).with(authentication(adminAuth)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // INACTIVE employee rejected with 403 Forbidden on /api/employee/**
        mockMvc.perform(get("/api/employee/profile").with(authentication(inactiveEmpAuth)))
            .andExpect(status().isForbidden());

        // Employee B attempting to update Employee A's task by valid UUIDv7 -> uniform anti-oracle 404
        mockMvc.perform(put("/api/employee/tasks/" + taskA.getPublicId())
                .with(authentication(empBAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DONE\",\"note\":\"Hijacked\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Resource not found"));

        // Employee A updates their own task -> 200 OK without internal id
        MvcResult ownUpdate = mockMvc.perform(put("/api/employee/tasks/" + taskA.getPublicId())
                .with(authentication(empAAuth))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DONE\",\"note\":\"Completed\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.publicId").value(taskA.getPublicId().toString()))
            .andExpect(jsonPath("$.employeePublicId").value(empA.getPublicId().toString()))
            .andExpect(jsonPath("$.status").value("DONE"))
            .andReturn();
        JsonNode taskJson = objectMapper.readTree(ownUpdate.getResponse().getContentAsString());
        assertThat(taskJson.has("id")).isFalse();
        assertThat(taskJson.has("employeeId")).isFalse();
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
