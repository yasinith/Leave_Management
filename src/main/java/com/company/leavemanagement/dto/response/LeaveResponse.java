package com.company.leavemanagement.dto.response;

import com.company.leavemanagement.entity.LeaveStatus;
import com.company.leavemanagement.entity.LeaveType;
import com.company.leavemanagement.entity.Role;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record LeaveResponse(
        Long id,
        Long employeeId,
        String employeeName,
        LeaveType leaveType,
        LocalDate startDate,
        LocalDate endDate,
        boolean halfDay,
        BigDecimal days,
        String reason,
        LeaveStatus status,
        Role approverRole,
        Long approverId,
        Long decidedById,
        String decidedByName,
        LocalDateTime decidedAt,
        String rejectionReason,
        LocalDateTime createdAt) {
}
