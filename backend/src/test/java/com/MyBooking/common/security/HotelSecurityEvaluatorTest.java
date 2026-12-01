package com.MyBooking.common.security;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.common.exception.NotFoundException;
import com.MyBooking.employee.domain.Department;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HotelSecurityEvaluatorTest {

    private HotelSecurityEvaluator evaluator;

    @BeforeEach
    void setUp() {
        evaluator = new HotelSecurityEvaluator(new TenantContextResolver(1L));
    }

    @Test
    @DisplayName("isActiveEmployee permits enabled ADMIN and active EMPLOYEE; rejects INACTIVE, CLIENT, disabled, and null")
    void isActiveEmployee_EnforcesActiveStaffOnly() {
        Authentication admin = auth(Role.ADMIN, Department.MANAGEMENT, false, Set.of(1L), true);
        Authentication disabledAdmin = auth(Role.ADMIN, Department.MANAGEMENT, false, Set.of(1L), false);
        Authentication activeEmp = auth(Role.EMPLOYEE, Department.FRONT_DESK, true, Set.of(1L), true);
        Authentication inactiveEmp = auth(Role.EMPLOYEE, Department.FRONT_DESK, false, Set.of(1L), true);
        Authentication client = auth(Role.CLIENT, null, false, Set.of(), true);

        assertThat(evaluator.isActiveEmployee(admin)).isTrue();
        assertThat(evaluator.isActiveEmployee(activeEmp)).isTrue();
        assertThat(evaluator.isActiveEmployee(disabledAdmin)).isFalse();
        assertThat(evaluator.isActiveEmployee(inactiveEmp)).isFalse();
        assertThat(evaluator.isActiveEmployee(client)).isFalse();
        assertThat(evaluator.isActiveEmployee(null)).isFalse();
    }

    @Test
    @DisplayName("canAccessDepartment enforces Department ABAC for active employees and grants ADMIN full access")
    void canAccessDepartment_EnforcesDepartmentAbac() {
        Authentication admin = auth(Role.ADMIN, Department.MANAGEMENT, false, Set.of(1L), true);
        Authentication frontDeskEmp = auth(Role.EMPLOYEE, Department.FRONT_DESK, true, Set.of(1L), true);
        Authentication inactiveEmp = auth(Role.EMPLOYEE, Department.FRONT_DESK, false, Set.of(1L), true);
        Authentication client = auth(Role.CLIENT, null, false, Set.of(), true);

        assertThat(evaluator.canAccessDepartment(admin, Department.MAINTENANCE)).isTrue();
        assertThat(evaluator.canAccessDepartment(frontDeskEmp, Department.FRONT_DESK)).isTrue();
        assertThat(evaluator.canAccessDepartment(frontDeskEmp, Department.ALL)).isTrue();
        assertThat(evaluator.canAccessDepartment(frontDeskEmp, Department.MAINTENANCE)).isFalse();
        assertThat(evaluator.canAccessDepartment(inactiveEmp, Department.FRONT_DESK)).isFalse();
        assertThat(evaluator.canAccessDepartment(client, Department.ALL)).isFalse();
    }

    @Test
    @DisplayName("hasPropertyAccess and hasDefaultPropertyAccess enforce single-property tenancy scope")
    void hasPropertyAccess_EnforcesAssignedProperties() {
        Authentication staffProp1 = auth(Role.EMPLOYEE, Department.FRONT_DESK, true, Set.of(1L), true);
        Authentication inactiveStaff = auth(Role.EMPLOYEE, Department.FRONT_DESK, false, Set.of(1L), true);
        Authentication client = auth(Role.CLIENT, null, false, Set.of(), true);

        assertThat(evaluator.hasDefaultPropertyAccess(staffProp1)).isTrue();
        assertThat(evaluator.hasPropertyAccess(staffProp1, 1L)).isTrue();
        assertThat(evaluator.hasPropertyAccess(staffProp1, 99L)).isFalse();
        assertThat(evaluator.hasDefaultPropertyAccess(inactiveStaff)).isFalse();
        assertThat(evaluator.hasDefaultPropertyAccess(client)).isFalse();
    }

    @Test
    @DisplayName("isSelfOrAdmin permits self UUID or ADMIN and denies peer UUID")
    void isSelfOrAdmin_EnforcesSelfOwnership() {
        UUID ownId = UUID.randomUUID();
        UUID peerId = UUID.randomUUID();
        UserPrincipal clientPrincipal = new UserPrincipal(10L, ownId, "client@test.com", Role.CLIENT, null, false, Set.of(), true);
        Authentication clientAuth = new UsernamePasswordAuthenticationToken(clientPrincipal, null, clientPrincipal.getAuthorities());
        Authentication adminAuth = auth(Role.ADMIN, Department.MANAGEMENT, false, Set.of(1L), true);

        assertThat(evaluator.isSelfOrAdmin(clientAuth, ownId)).isTrue();
        assertThat(evaluator.isSelfOrAdmin(clientAuth, peerId)).isFalse();
        assertThat(evaluator.isSelfOrAdmin(clientAuth, null)).isFalse();
        assertThat(evaluator.isSelfOrAdmin(adminAuth, peerId)).isTrue();
    }

    @Test
    @DisplayName("resourceNotFound returns uniform anti-oracle NotFoundException")
    void resourceNotFound_ReturnsUniformMessage() {
        NotFoundException ex = HotelSecurityEvaluator.resourceNotFound();
        assertThat(ex.getMessage()).isEqualTo(HotelSecurityEvaluator.GENERIC_NOT_FOUND_MESSAGE);
    }

    private Authentication auth(Role role, Department dept, boolean activeEmployee, Set<Long> propertyIds, boolean enabled) {
        UserPrincipal principal = new UserPrincipal(
            1L,
            UUID.randomUUID(),
            role.name().toLowerCase() + "@test.com",
            role,
            dept,
            activeEmployee,
            propertyIds,
            enabled
        );
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }
}
