package com.company.leavemanagement.dto.response;

import com.company.leavemanagement.entity.Role;

import java.time.LocalDate;

public record EmployeeResponse(
        Long id,
        String name,
        String email,
        Role role,
        Long reportingManagerId,
        LocalDate joinDate,
        boolean active) {
}
