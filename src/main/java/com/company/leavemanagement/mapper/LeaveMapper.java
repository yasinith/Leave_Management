package com.company.leavemanagement.mapper;

import com.company.leavemanagement.dto.response.EmployeeResponse;
import com.company.leavemanagement.dto.response.LeaveResponse;
import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.entity.LeaveRequest;

public final class LeaveMapper {

    private LeaveMapper() {
    }

    public static EmployeeResponse toResponse(Employee e) {
        return new EmployeeResponse(
                e.getId(),
                e.getName(),
                e.getEmail(),
                e.getRole(),
                e.getReportingManager() == null ? null : e.getReportingManager().getId(),
                e.getJoinDate(),
                e.isActive());
    }

    /** Call inside a transaction: employee and decidedBy are lazy. */
    public static LeaveResponse toResponse(LeaveRequest l) {
        Employee decidedBy = l.getDecidedBy();
        return new LeaveResponse(
                l.getId(),
                l.getEmployee().getId(),
                l.getEmployee().getName(),
                l.getLeaveType(),
                l.getStartDate(),
                l.getEndDate(),
                l.isHalfDay(),
                l.getDays(),
                l.getReason(),
                l.getStatus(),
                l.getApproverRole(),
                l.getApproverId(),
                decidedBy == null ? null : decidedBy.getId(),
                decidedBy == null ? null : decidedBy.getName(),
                l.getDecidedAt(),
                l.getRejectionReason(),
                l.getCreatedAt());
    }
}
