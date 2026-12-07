package com.company.leavemanagement.service.approval;

import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.entity.LeaveStatus;
import com.company.leavemanagement.entity.Role;
import com.company.leavemanagement.repository.LeaveRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Decides who must approve a leave request.
 *
 * <pre>
 * GM        -> nobody, the leave is only recorded
 * HR        -> General Manager
 * MANAGER   -> HR (any HR person)
 * EMPLOYEE  -> reporting manager, unless there is none or they are on approved leave, then HR
 * </pre>
 */
@Component
@RequiredArgsConstructor
public class ApproverResolver {

    /**
     * @param approverRole role that decides (null when auto-approved)
     * @param approverId   one specific approver, or null when anyone with approverRole may decide
     */
    public record Route(Role approverRole, Long approverId, boolean autoApproved) {
    }

    private final LeaveRequestRepository leaveRepository;

    public Route resolve(Employee applicant, LocalDate start, LocalDate end) {
        return switch (applicant.getRole()) {
            case GM -> new Route(null, null, true);
            case HR -> new Route(Role.GM, null, false);
            case MANAGER -> new Route(Role.HR, null, false);
            case EMPLOYEE -> resolveForEmployee(applicant, start, end);
        };
    }

    private Route resolveForEmployee(Employee applicant, LocalDate start, LocalDate end) {
        Employee manager = applicant.getReportingManager();
        if (manager != null && manager.isActive() && !isOnApprovedLeave(manager, start, end)) {
            return new Route(Role.MANAGER, manager.getId(), false);
        }
        return new Route(Role.HR, null, false);
    }

    private boolean isOnApprovedLeave(Employee approver, LocalDate start, LocalDate end) {
        return leaveRepository.existsOverlap(approver.getId(), List.of(LeaveStatus.APPROVED), start, end);
    }
}
