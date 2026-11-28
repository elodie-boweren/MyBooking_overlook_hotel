package com.MyBooking.common.security;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.employee.domain.Department;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * IDP-T07 (ADR-0017 / milestone-idp-architecture.md §4.3):
 * Decoupled application-level principal resolved strictly from PostgreSQL via
 * {@code (external_issuer, external_subject)} carrying authoritative domain role,
 * UUIDv7 {@code publicId}, employee {@link Department}, active employee status,
 * and property tenancy assignments.
 */
public class UserPrincipal implements UserDetails, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long id;
    private final UUID publicId;
    private final String email;
    private final String role;
    private final Role domainRole;
    private final Department department;
    private final boolean activeEmployee;
    private final Set<Long> assignedPropertyIds;
    private final boolean enabled;
    private final Collection<? extends GrantedAuthority> authorities;

    public UserPrincipal(Long id, String email, String role) {
        this(id, null, email, role, parseRole(role), null, false, Set.of(), true,
                role != null ? List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase())) : Collections.emptyList());
    }

    public UserPrincipal(Long id, String email, String role, Collection<? extends GrantedAuthority> authorities) {
        this(id, null, email, role, parseRole(role), null, false, Set.of(), true, authorities);
    }

    public UserPrincipal(
            Long id,
            UUID publicId,
            String email,
            Role domainRole,
            Department department,
            boolean activeEmployee,
            Set<Long> assignedPropertyIds,
            boolean enabled
    ) {
        this(
                id,
                publicId,
                email,
                domainRole != null ? domainRole.name() : null,
                domainRole,
                department,
                activeEmployee,
                assignedPropertyIds,
                enabled,
                domainRole != null ? List.of(new SimpleGrantedAuthority("ROLE_" + domainRole.name())) : Collections.emptyList()
        );
    }

    private UserPrincipal(
            Long id,
            UUID publicId,
            String email,
            String role,
            Role domainRole,
            Department department,
            boolean activeEmployee,
            Set<Long> assignedPropertyIds,
            boolean enabled,
            Collection<? extends GrantedAuthority> authorities
    ) {
        this.id = id;
        this.publicId = publicId;
        this.email = email;
        this.role = role;
        this.domainRole = domainRole;
        this.department = department;
        this.activeEmployee = activeEmployee;
        this.assignedPropertyIds = assignedPropertyIds != null ? Set.copyOf(assignedPropertyIds) : Set.of();
        this.enabled = enabled;
        this.authorities = authorities != null ? Collections.unmodifiableCollection(authorities) : Collections.emptyList();
    }

    private static Role parseRole(String rawRole) {
        if (rawRole == null || rawRole.isBlank()) {
            return null;
        }
        String normalized = rawRole.toUpperCase().replaceFirst("^ROLE_", "");
        try {
            return Role.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public Long getId() {
        return id;
    }

    public UUID getPublicId() {
        return publicId;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public Role getDomainRole() {
        return domainRole;
    }

    public Department getDepartment() {
        return department;
    }

    public boolean isActiveEmployee() {
        return activeEmployee;
    }

    public boolean activeEmployee() {
        return activeEmployee;
    }

    public Set<Long> getAssignedPropertyIds() {
        return assignedPropertyIds;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        UserPrincipal that = (UserPrincipal) o;
        return Objects.equals(id, that.id) && Objects.equals(email, that.email);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, email);
    }

    @Override
    public String toString() {
        return "UserPrincipal{" +
                "id=" + id +
                ", publicId=" + publicId +
                ", email='" + email + '\'' +
                ", role='" + role + '\'' +
                ", department=" + department +
                ", activeEmployee=" + activeEmployee +
                ", assignedPropertyIds=" + assignedPropertyIds +
                ", enabled=" + enabled +
                ", authorities=" + authorities +
                '}';
    }
}
