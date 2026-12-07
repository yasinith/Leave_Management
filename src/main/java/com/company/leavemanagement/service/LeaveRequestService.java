package com.company.leavemanagement.service;

import com.company.leavemanagement.dto.request.LeaveApplyRequest;
import com.company.leavemanagement.dto.response.LeaveResponse;
import com.company.leavemanagement.dto.response.PageResponse;
import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.entity.LeaveRequest;
import com.company.leavemanagement.entity.LeaveStatus;
import com.company.leavemanagement.entity.LeaveType;
import com.company.leavemanagement.entity.Role;
import com.company.leavemanagement.exception.BusinessRuleException;
import com.company.leavemanagement.exception.ConflictException;
import com.company.leavemanagement.exception.ForbiddenOperationException;
import com.company.leavemanagement.exception.NotFoundException;
import com.company.leavemanagement.mapper.LeaveMapper;
import com.company.leavemanagement.repository.EmployeeRepository;
import com.company.leavemanagement.repository.LeaveRequestRepository;
import com.company.leavemanagement.service.approval.ApproverResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LeaveRequestService {

    private static final List<LeaveStatus> RESERVING = List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED);

    private final EmployeeRepository employeeRepository;
    private final LeaveRequestRepository leaveRepository;
    private final LeavePolicy policy;
    private final LeaveBalanceService balanceService;
    private final ApproverResolver approverResolver;

    @Transactional
    public LeaveResponse apply(Long employeeId, LeaveApplyRequest request) {
        // Row lock: serialises concurrent applications by the same employee so the balance cannot be over-spent.
        Employee employee = employeeRepository.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new NotFoundException("Employee not found"));

        LocalDate start = request.startDate();
        LocalDate end = request.endDate();
        validateDates(employee, request, start, end);

        BigDecimal days = request.halfDay()
                ? (policy.isWorkingDay(start) ? LeavePolicy.HALF_DAY : BigDecimal.ZERO)
                : policy.countWorkingDays(start, end);
        if (days.signum() == 0) {
            throw new BusinessRuleException("The selected dates contain no working days (weekends are excluded).");
        }

        LeavePolicy.Period period = policy.periodFor(employee.getJoinDate(), start);
        if (end.isAfter(period.end())) {
            throw new BusinessRuleException("This request spans two leave periods. Submit it as two requests: "
                    + "one up to " + period.end() + " and one starting on " + period.end().plusDays(1) + ".");
        }

        if (leaveRepository.existsOverlap(employee.getId(), RESERVING, start, end)) {
            throw new BusinessRuleException("You already have a pending or approved leave overlapping these dates.");
        }

        LeaveBalanceService.Snapshot snapshot = balanceService.snapshot(employee, start);
        ApproverResolver.Route route = approverResolver.resolve(employee, start, end);
        // General Manager leave is only recorded, so it is never refused for lack of balance.
        LeaveType type = route.autoApproved()
                ? balanceService.chooseTypeForRecordOnly(snapshot, days, request.useMedical())
                : balanceService.chooseType(snapshot, days, request.useMedical());

        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(employee);
        leave.setLeaveType(type);
        leave.setStartDate(start);
        leave.setEndDate(end);
        leave.setHalfDay(request.halfDay());
        leave.setDays(days);
        leave.setReason(request.reason().trim());
        leave.setApproverRole(route.approverRole());
        leave.setApproverId(route.approverId());
        if (route.autoApproved()) {
            // General Manager: no approval needed, the leave is only recorded.
            leave.setStatus(LeaveStatus.APPROVED);
            leave.setDecidedAt(LocalDateTime.now());
        } else {
            leave.setStatus(LeaveStatus.PENDING);
        }
        return LeaveMapper.toResponse(leaveRepository.save(leave));
    }

    @Transactional(readOnly = true)
    public PageResponse<LeaveResponse> myLeaves(Long employeeId, Pageable pageable) {
        return PageResponse.of(leaveRepository.findByEmployeeIdOrderByCreatedAtDesc(employeeId, pageable),
                LeaveMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public PageResponse<LeaveResponse> pendingApprovals(Long callerId, Role callerRole, Pageable pageable) {
        Page<LeaveRequest> page = leaveRepository.findPendingFor(callerId, callerRole, LeaveStatus.PENDING, pageable);
        return PageResponse.of(page, LeaveMapper::toResponse);
    }

    @Transactional
    public LeaveResponse approve(Long leaveId, Long callerId) {
        LeaveRequest leave = loadPendingForDecision(leaveId, callerId);
        leave.setStatus(LeaveStatus.APPROVED);
        stampDecision(leave, callerId);
        return LeaveMapper.toResponse(leave);
    }

    @Transactional
    public LeaveResponse reject(Long leaveId, Long callerId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("A reason is required to reject a leave request.");
        }
        LeaveRequest leave = loadPendingForDecision(leaveId, callerId);
        leave.setStatus(LeaveStatus.REJECTED);
        leave.setRejectionReason(reason.trim());
        stampDecision(leave, callerId);
        return LeaveMapper.toResponse(leave);
    }

    @Transactional
    public LeaveResponse cancel(Long leaveId, Long callerId) {
        LeaveRequest leave = leaveRepository.findById(leaveId)
                .orElseThrow(() -> new NotFoundException("Leave request not found"));
        if (!leave.getEmployee().getId().equals(callerId)) {
            throw new ForbiddenOperationException("You can only cancel your own leave requests.");
        }
        requirePending(leave);
        leave.setStatus(LeaveStatus.CANCELLED);
        return LeaveMapper.toResponse(leave);
    }

    // ---- helpers ----

    private void validateDates(Employee employee, LeaveApplyRequest request, LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw new BusinessRuleException("End date must not be before the start date.");
        }
        if (request.halfDay() && !start.equals(end)) {
            throw new BusinessRuleException("A half-day leave must be a single day (start date = end date).");
        }
        if (start.isBefore(employee.getJoinDate())) {
            throw new BusinessRuleException("Leave cannot start before the join date (" + employee.getJoinDate() + ").");
        }
    }

    private LeaveRequest loadPendingForDecision(Long leaveId, Long callerId) {
        LeaveRequest leave = leaveRepository.findById(leaveId)
                .orElseThrow(() -> new NotFoundException("Leave request not found"));
        Employee caller = employeeRepository.findById(callerId)
                .orElseThrow(() -> new NotFoundException("Employee not found"));

        if (leave.getEmployee().getId().equals(caller.getId())) {
            throw new ForbiddenOperationException("You cannot decide your own leave request.");
        }
        boolean assignedToCaller = leave.getApproverId() != null
                ? leave.getApproverId().equals(caller.getId())
                : leave.getApproverRole() != null && leave.getApproverRole() == caller.getRole();
        if (!assignedToCaller) {
            throw new ForbiddenOperationException("This leave request is not assigned to you.");
        }
        requirePending(leave);
        return leave;
    }

    private void requirePending(LeaveRequest leave) {
        if (leave.getStatus() != LeaveStatus.PENDING) {
            throw new ConflictException("Only pending requests can be changed. This request is " + leave.getStatus() + ".");
        }
    }

    private void stampDecision(LeaveRequest leave, Long callerId) {
        leave.setDecidedBy(employeeRepository.getReferenceById(callerId));
        leave.setDecidedAt(LocalDateTime.now());
    }
}
