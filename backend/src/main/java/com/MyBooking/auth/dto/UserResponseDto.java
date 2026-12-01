package com.MyBooking.auth.dto;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.auth.domain.User;
import com.MyBooking.employee.domain.Department;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021 / OWASP API3:2023):
 * Sanitized user profile and {@code /api/auth/me} response DTO.
 * Exposes RFC 9562 UUIDv7 {@code publicId} only; internal {@code BIGINT id}
 * and credentials are intentionally excluded.
 */
public class UserResponseDto {

    private UUID publicId;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private String address;
    private LocalDate birthDate;
    private Role role;
    private Department department;
    private boolean enabled = true;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public UserResponseDto() {}

    public UserResponseDto(
            UUID publicId,
            String firstName,
            String lastName,
            String email,
            String phone,
            String address,
            LocalDate birthDate,
            Role role,
            Department department,
            boolean enabled,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.publicId = publicId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
        this.address = address;
        this.birthDate = birthDate;
        this.role = role;
        this.department = department;
        this.enabled = enabled;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static UserResponseDto from(User user, Department department) {
        return new UserResponseDto(
            user.getPublicId(),
            user.getFirstName(),
            user.getLastName(),
            user.getEmail(),
            user.getPhone(),
            user.getAddress(),
            user.getBirthDate(),
            user.getRole(),
            department,
            user.isEnabled(),
            user.getCreatedAt(),
            user.getUpdatedAt()
        );
    }

    public static UserResponseDto from(User user) {
        return from(user, null);
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public String getRoleDisplayName() {
        return role != null ? role.toString() : "Unknown";
    }

    public boolean isClient() {
        return role == Role.CLIENT;
    }

    public boolean isEmployee() {
        return role == Role.EMPLOYEE;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public int getAge() {
        if (birthDate == null) {
            return 0;
        }
        return LocalDate.now().getYear() - birthDate.getYear();
    }
}
