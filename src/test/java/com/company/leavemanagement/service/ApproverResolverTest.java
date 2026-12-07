package com.company.leavemanagement.service;

import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.entity.LeaveStatus;
import com.company.leavemanagement.entity.Role;
import com.company.leavemanagement.repository.LeaveRequestRepository;
import com.company.leavemanagement.service.approval.ApproverResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApproverResolverTest {

    private static final LocalDate START = LocalDate.of(2026, 12, 14);
    private static final LocalDate END = LocalDate.of(2026, 12, 15);

    @Mock
    private LeaveRequestRepository leaveRepository;

    @InjectMocks
    private ApproverResolver resolver;

    private static Employee person(long id, Role role) {
        Employee e = new Employee();
        e.setId(id);
        e.setRole(role);
        e.setActive(true);
        return e;
    }

    @Test
    void generalManagerNeedsNoApproval() {
        var route = resolver.resolve(person(1, Role.GM), START, END);
        assertThat(route.autoApproved()).isTrue();
        assertThat(route.approverRole()).isNull();
    }

    @Test
    void hrManagerGoesToGeneralManager() {
        var route = resolver.resolve(person(2, Role.HR), START, END);
        assertThat(route.autoApproved()).isFalse();
        assertThat(route.approverRole()).isEqualTo(Role.GM);
        assertThat(route.approverId()).isNull();
    }

    @Test
    void reportingManagerGoesToHr() {
        var route = resolver.resolve(person(3, Role.MANAGER), START, END);
        assertThat(route.approverRole()).isEqualTo(Role.HR);
        assertThat(route.approverId()).isNull();
    }

    @Test
    void employeeWithoutManagerGoesToHr() {
        var route = resolver.resolve(person(4, Role.EMPLOYEE), START, END);
        assertThat(route.approverRole()).isEqualTo(Role.HR);
    }

    @Test
    void employeeGoesToAvailableReportingManager() {
        Employee employee = person(4, Role.EMPLOYEE);
        employee.setReportingManager(person(3, Role.MANAGER));
        when(leaveRepository.existsOverlap(eq(3L), eq(List.of(LeaveStatus.APPROVED)), any(), any())).thenReturn(false);

        var route = resolver.resolve(employee, START, END);

        assertThat(route.approverRole()).isEqualTo(Role.MANAGER);
        assertThat(route.approverId()).isEqualTo(3L);
    }

    @Test
    void employeeEscalatesToHrWhenManagerIsOnApprovedLeave() {
        Employee employee = person(4, Role.EMPLOYEE);
        employee.setReportingManager(person(3, Role.MANAGER));
        when(leaveRepository.existsOverlap(eq(3L), eq(List.of(LeaveStatus.APPROVED)), any(), any())).thenReturn(true);

        var route = resolver.resolve(employee, START, END);

        assertThat(route.approverRole()).isEqualTo(Role.HR);
        assertThat(route.approverId()).isNull();
    }
}
