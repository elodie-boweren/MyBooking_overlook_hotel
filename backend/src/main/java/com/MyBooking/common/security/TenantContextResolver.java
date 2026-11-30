package com.MyBooking.common.security;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * IDP-T07 (T-08 / milestone-idp-architecture.md §4.3):
 * Authoritative single-property tenancy context resolver for Milestone IdP.
 *
 * <p>Resolves {@code assignedPropertyIds} from configured property metadata
 * ({@code app.tenancy.default-property-id}) for {@code EMPLOYEE}/{@code ADMIN}
 * users and returns {@link Set#of()} for {@code CLIENT} users. Cleanly prepared
 * for Phase 4 {@code employee_property_assignment} table cutover ({@code V13+})
 * without trusting stale JWT property claims or undocumented hardcoded bypasses.
 */
@Component
public class TenantContextResolver {

    private final Long defaultPropertyId;

    public TenantContextResolver(@Value("${app.tenancy.default-property-id:1}") Long defaultPropertyId) {
        if (defaultPropertyId == null || defaultPropertyId <= 0) {
            throw new IllegalStateException("app.tenancy.default-property-id must be a positive property ID");
        }
        this.defaultPropertyId = defaultPropertyId;
    }

    public Long getDefaultPropertyId() {
        return defaultPropertyId;
    }

    public Set<Long> resolveAssignedPropertyIds(User user) {
        if (user == null || user.getRole() == null || user.getRole() == Role.CLIENT) {
            return Set.of();
        }
        return Set.of(defaultPropertyId);
    }
}
