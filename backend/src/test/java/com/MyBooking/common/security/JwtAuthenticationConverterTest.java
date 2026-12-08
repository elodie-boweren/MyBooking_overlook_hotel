package com.MyBooking.common.security;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.auth.repository.UserRepository;
import com.MyBooking.auth.service.IdentityProvisioningService;
import com.MyBooking.common.util.UuidV7Generator;
import com.MyBooking.employee.domain.Department;
import com.MyBooking.employee.domain.Employee;
import com.MyBooking.employee.domain.EmployeeStatus;
import com.MyBooking.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * IDP-T07 (T-01, T-08): Unit tests covering the strict Three-Case identity resolution
 * rules in {@link JwtAuthenticationConverter}.
 */
@ExtendWith(MockitoExtension.class)
class JwtAuthenticationConverterTest {

    private static final String ISSUER = "http://127.0.0.1:8180/realms/mybooking";

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private IdentityProvisioningService identityProvisioningService;

    private TenantContextResolver tenantContextResolver;
    private JwtAuthenticationConverter converter;

    @BeforeEach
    void setUp() {
        tenantContextResolver = new TenantContextResolver(1L);
        converter = new JwtAuthenticationConverter(
                userRepository,
                employeeRepository,
                identityProvisioningService,
                tenantContextResolver
        );
    }

    private Jwt createJwt(String issuer, String subject, String email, Boolean emailVerified, List<String> realmRoles) {
        Jwt.Builder builder = Jwt.withTokenValue("rs256.jwt.value")
                .header("alg", "RS256")
                .header("kid", "kid-1")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("azp", "mybooking-bff");
        if (issuer != null) {
            builder.issuer(issuer);
        }
        if (subject != null) {
            builder.subject(subject);
        }
        if (email != null) {
            builder.claim("email", email);
        }
        if (emailVerified != null) {
            builder.claim("email_verified", emailVerified);
        }
        if (realmRoles != null) {
            builder.claim("realm_access", Map.of("roles", realmRoles));
        }
        return builder.build();
    }

    @Test
    @DisplayName("Case 1: Mapped ACTIVE EMPLOYEE resolves PostgreSQL role, Department, activeEmployee=true, and assignedPropertyIds")
    void case1_MappedActiveEmployee_ShouldResolveAuthoritativePrincipal() {
        String sub = "00000000-0000-4000-a000-000000000002";
        UUID publicId = UuidV7Generator.next();
        User user = new User();
        user.setId(20L);
        user.setPublicId(publicId);
        user.setEmail("employee@example.com");
        user.setRole(Role.EMPLOYEE);
        user.setEnabled(true);

        Employee employee = new Employee(user, EmployeeStatus.ACTIVE, "Housekeeping Lead", Department.HOUSEKEEPING);
        employee.setUserId(20L);

        when(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, sub)).thenReturn(Optional.of(user));
        when(employeeRepository.findByUserId(20L)).thenReturn(Optional.of(employee));

        Jwt jwt = createJwt(ISSUER, sub, "employee@example.com", true,
                List.of("ROLE_EMPLOYEE", "default-roles-mybooking", "offline_access"));

        AbstractAuthenticationToken auth = converter.convert(jwt);
        assertThat(auth.isAuthenticated()).isTrue();
        assertThat(auth.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_EMPLOYEE");

        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        assertThat(principal.getId()).isEqualTo(20L);
        assertThat(principal.getPublicId()).isEqualTo(publicId);
        assertThat(principal.getDomainRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(principal.getDepartment()).isEqualTo(Department.HOUSEKEEPING);
        assertThat(principal.isActiveEmployee()).isTrue();
        assertThat(principal.getAssignedPropertyIds()).isEqualTo(Set.of(1L));
    }

    @Test
    @DisplayName("Case 1 (T-08): Disabled user (enabled=false) is immediately rejected with AccessDeniedException even with valid JWT")
    void case1_DisabledUser_ShouldFailClosed() {
        String sub = "00000000-0000-4000-a000-000000000010";
        User disabledUser = new User();
        disabledUser.setId(10L);
        disabledUser.setPublicId(UuidV7Generator.next());
        disabledUser.setEmail("disabled@example.com");
        disabledUser.setRole(Role.CLIENT);
        disabledUser.setEnabled(false);

        when(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, sub)).thenReturn(Optional.of(disabledUser));
        Jwt jwt = createJwt(ISSUER, sub, "disabled@example.com", true, List.of("ROLE_CLIENT"));

        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCOUNT_DISABLED");
    }

    @Test
    @DisplayName("Case 1 (T-08): ROLE_EMPLOYEE with INACTIVE Employee record is rejected with AccessDeniedException")
    void case1_InactiveEmployee_ShouldFailClosed() {
        String sub = "00000000-0000-4000-a000-000000000011";
        User empUser = new User();
        empUser.setId(11L);
        empUser.setPublicId(UuidV7Generator.next());
        empUser.setEmail("inactive.emp@example.com");
        empUser.setRole(Role.EMPLOYEE);
        empUser.setEnabled(true);

        Employee inactiveEmp = new Employee(empUser, EmployeeStatus.INACTIVE, "Former Staff", Department.FRONT_DESK);
        inactiveEmp.setUserId(11L);

        when(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, sub)).thenReturn(Optional.of(empUser));
        when(employeeRepository.findByUserId(11L)).thenReturn(Optional.of(inactiveEmp));
        Jwt jwt = createJwt(ISSUER, sub, "inactive.emp@example.com", true, List.of("ROLE_EMPLOYEE"));

        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("EMPLOYEE_INACTIVE");
    }

    @Test
    @DisplayName("Case 3 (T-01): Existing unlinked email collision NEVER auto-links (even when email_verified=true)")
    void case3_EmailCollision_ShouldThrowAccountLinkConflictEvenWhenEmailVerified() {
        String sub = "attacker-sub-999";
        User existingVictim = new User();
        existingVictim.setId(1L);
        existingVictim.setEmail("admin@example.com");
        existingVictim.setRole(Role.ADMIN);

        when(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, sub)).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(existingVictim));

        Jwt jwt = createJwt(ISSUER, sub, "ADMIN@EXAMPLE.COM", true, List.of("ROLE_CLIENT"));

        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(AccountLinkConflictException.class)
                .hasMessageContaining("ACCOUNT_LINK_CONFLICT");

        verify(identityProvisioningService, never()).provisionClientJit(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Case 2: Eligible CLIENT with email_verified=true and Keycloak built-in default roles triggers JIT provisioning")
    void case2_EligibleClientWithKeycloakDefaultRoles_ShouldProvisionJit() {
        String sub = "new-client-sub-123";
        UUID publicId = UuidV7Generator.next();
        User provisioned = new User();
        provisioned.setId(99L);
        provisioned.setPublicId(publicId);
        provisioned.setEmail("new.guest@mybooking.local");
        provisioned.setRole(Role.CLIENT);
        provisioned.setEmailVerified(true);
        provisioned.setEnabled(true);

        when(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, sub)).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("new.guest@mybooking.local")).thenReturn(Optional.empty());
        when(identityProvisioningService.provisionClientJit(
                eq(ISSUER), eq(sub), eq("new.guest@mybooking.local"), any(), any()))
                .thenReturn(provisioned);

        // Realistic Keycloak 26.4.0 realm_access.roles including built-in default roles
        Jwt jwt = createJwt(ISSUER, sub, "new.guest@mybooking.local", true,
                List.of("ROLE_CLIENT", "default-roles-mybooking", "offline_access", "uma_authorization"));

        AbstractAuthenticationToken auth = converter.convert(jwt);
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();

        assertThat(principal.getId()).isEqualTo(99L);
        assertThat(principal.getPublicId()).isEqualTo(publicId);
        assertThat(principal.getDomainRole()).isEqualTo(Role.CLIENT);
        assertThat(principal.getAssignedPropertyIds()).isEmpty();
    }

    @Test
    @DisplayName("Case 2 (T-01): JIT provisioning rejects unverified email and privileged ROLE_ADMIN / ROLE_EMPLOYEE claims")
    void case2_UnverifiedEmailOrPrivilegedRole_ShouldFailClosed() {
        String sub = "unmapped-sub-777";
        when(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, sub)).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("escalate@mybooking.local")).thenReturn(Optional.empty());

        // 1. email_verified=false -> REJECT
        Jwt unverified = createJwt(ISSUER, sub, "escalate@mybooking.local", false, List.of("ROLE_CLIENT"));
        assertThatThrownBy(() -> converter.convert(unverified))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("JIT_PROVISIONING_DENIED");

        // 2. ROLE_ADMIN claimed on unmapped (iss, sub) -> REJECT
        Jwt adminJit = createJwt(ISSUER, sub, "escalate@mybooking.local", true, List.of("ROLE_CLIENT", "ROLE_ADMIN"));
        assertThatThrownBy(() -> converter.convert(adminJit))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("JIT_PROVISIONING_DENIED");

        // 3. ROLE_EMPLOYEE claimed on unmapped (iss, sub) -> REJECT
        Jwt employeeJit = createJwt(ISSUER, sub, "escalate@mybooking.local", true, List.of("ROLE_EMPLOYEE"));
        assertThatThrownBy(() -> converter.convert(employeeJit))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("JIT_PROVISIONING_DENIED");

        verify(identityProvisioningService, never()).provisionClientJit(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Missing iss or blank sub throws BadCredentialsException (401)")
    void missingIssuerOrSubject_ShouldThrowBadCredentials() {
        Jwt missingSub = createJwt(ISSUER, "   ", "u@test.com", true, List.of("ROLE_CLIENT"));
        assertThatThrownBy(() -> converter.convert(missingSub))
                .isInstanceOf(BadCredentialsException.class);
    }
}
