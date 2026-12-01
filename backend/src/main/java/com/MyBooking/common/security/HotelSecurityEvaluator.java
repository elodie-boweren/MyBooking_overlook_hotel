package com.MyBooking.common.security;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.common.exception.NotFoundException;
import com.MyBooking.employee.domain.Department;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * IDP-T08 / IDP-T09 (ADR-0017, ADR-0021, T-06/T-07/T-08):
 * Central Policy Enforcement Point (PEP) for domain-level authorization beyond coarse RBAC:
 * <ul>
 *   <li>Active employee verification ({@code EmployeeStatus.ACTIVE} for {@code ROLE_EMPLOYEE})</li>
 *   <li>Department-scoped ABAC ({@code targetDepartment == ALL || targetDepartment == principal.department})</li>
 *   <li>Single-property tenancy scope via {@link UserPrincipal#getAssignedPropertyIds()}
 *       (cleanly decoupled from Phase 4 {@code employee_property_assignment} multi-property cutover in {@code V13+})</li>
 *   <li>Uniform anti-oracle {@code 404 Not Found} factory so non-existent and unowned UUID lookups
 *       produce identical responses</li>
 * </ul>
 */
@Component("hotelSecurity")
public class HotelSecurityEvaluator {

    public static final String GENERIC_NOT_FOUND_MESSAGE = "Resource not found";

    private final TenantContextResolver tenantContextResolver;

    public HotelSecurityEvaluator(TenantContextResolver tenantContextResolver) {
        this.tenantContextResolver = tenantContextResolver;
    }

    /**
     * Returns {@code true} if the caller is an enabled {@code ADMIN} or an enabled {@code EMPLOYEE}
     * with an active HR employee record ({@code EmployeeStatus.ACTIVE}). Fails closed otherwise.
     */
    public boolean isActiveEmployee(Authentication authentication) {
        UserPrincipal principal = extractEnabledPrincipal(authentication);
        if (principal == null) {
            return false;
        }
        if (principal.getDomainRole() == Role.ADMIN) {
            return true;
        }
        return principal.getDomainRole() == Role.EMPLOYEE && principal.isActiveEmployee();
    }

    /**
     * Enforces department-scoped ABAC for staff resources (e.g. announcements, department tasks).
     * Admins always have access; active employees have access when {@code targetDepartment} is
     * {@code ALL} (or {@code null}) or matches their assigned {@link Department}.
     */
    public boolean canAccessDepartment(Authentication authentication, Department targetDepartment) {
        UserPrincipal principal = extractEnabledPrincipal(authentication);
        if (principal == null) {
            return false;
        }
        if (principal.getDomainRole() == Role.ADMIN) {
            return true;
        }
        if (principal.getDomainRole() != Role.EMPLOYEE || !principal.isActiveEmployee()) {
            return false;
        }
        if (targetDepartment == null || targetDepartment == Department.ALL) {
            return true;
        }
        Department callerDept = principal.getDepartment();
        return callerDept != null && (callerDept == Department.ALL || callerDept == targetDepartment);
    }

    /**
     * Enforces single-property (and future Phase 4 multi-property) tenancy scope for staff calls.
     */
    public boolean hasPropertyAccess(Authentication authentication, Long propertyId) {
        UserPrincipal principal = extractEnabledPrincipal(authentication);
        if (principal == null || !isActiveEmployee(authentication)) {
            return false;
        }
        if (propertyId == null) {
            return !principal.getAssignedPropertyIds().isEmpty();
        }
        return principal.getAssignedPropertyIds().contains(propertyId);
    }

    /**
     * Convenience guard for Milestone IdP single-property endpoints checking access to the
     * configured default property ({@code app.tenancy.default-property-id}).
     */
    public boolean hasDefaultPropertyAccess(Authentication authentication) {
        return hasPropertyAccess(authentication, tenantContextResolver.getDefaultPropertyId());
    }

    /**
     * Returns {@code true} if the authenticated caller is an enabled {@code ADMIN} or owns
     * {@code targetUserPublicId}.
     */
    public boolean isSelfOrAdmin(Authentication authentication, UUID targetUserPublicId) {
        UserPrincipal principal = extractEnabledPrincipal(authentication);
        if (principal == null || targetUserPublicId == null) {
            return false;
        }
        if (principal.getDomainRole() == Role.ADMIN) {
            return true;
        }
        return targetUserPublicId.equals(principal.getPublicId());
    }

    /**
     * Uniform anti-oracle {@code 404 Not Found} factory (T-06 / T-07):
     * ensures non-existent UUIDs and unowned peer UUIDs return identical status and body.
     */
    public static NotFoundException resourceNotFound() {
        return new NotFoundException(GENERIC_NOT_FOUND_MESSAGE);
    }

    private UserPrincipal extractEnabledPrincipal(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object rawPrincipal = authentication.getPrincipal();
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            return null;
        }
        return principal.isEnabled() ? principal : null;
    }
}
