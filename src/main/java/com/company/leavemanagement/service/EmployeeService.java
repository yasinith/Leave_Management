package com.company.leavemanagement.service;

import com.company.leavemanagement.dto.request.CreateEmployeeRequest;
import com.company.leavemanagement.dto.request.UpdateReportingManagerRequest;
import com.company.leavemanagement.dto.response.EmployeeResponse;
import com.company.leavemanagement.dto.response.PageResponse;
import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.entity.Role;
import com.company.leavemanagement.exception.BusinessRuleException;
import com.company.leavemanagement.exception.ConflictException;
import com.company.leavemanagement.exception.ForbiddenOperationException;
import com.company.leavemanagement.exception.NotFoundException;
import com.company.leavemanagement.mapper.LeaveMapper;
import com.company.leavemanagement.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public EmployeeResponse create(CreateEmployeeRequest request, Role creatorRole) {
        // HR may add employees and managers. Only the General Manager may add HR or another General Manager.
        if ((request.role() == Role.HR || request.role() == Role.GM) && creatorRole != Role.GM) {
            throw new ForbiddenOperationException("Only the General Manager can create HR or General Manager accounts.");
        }

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (employeeRepository.existsByEmail(email)) {
            throw new ConflictException("An employee with this email already exists.");
        }

        Employee employee = new Employee();
        employee.setName(request.name().trim());
        employee.setEmail(email);
        employee.setPasswordHash(passwordEncoder.encode(request.password()));
        employee.setRole(request.role());
        employee.setJoinDate(request.joinDate());
        employee.setActive(true);
        employee.setReportingManager(resolveManager(request.role(), request.reportingManagerId()));
        return LeaveMapper.toResponse(employeeRepository.save(employee));
    }

    @Transactional
    public EmployeeResponse updateReportingManager(Long employeeId, UpdateReportingManagerRequest request) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new NotFoundException("Employee not found"));
        employee.setReportingManager(resolveManager(employee.getRole(), request.reportingManagerId()));
        return LeaveMapper.toResponse(employee);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse get(Long id) {
        return employeeRepository.findById(id)
                .map(LeaveMapper::toResponse)
                .orElseThrow(() -> new NotFoundException("Employee not found"));
    }

    @Transactional(readOnly = true)
    public PageResponse<EmployeeResponse> list(Pageable pageable) {
        return PageResponse.of(employeeRepository.findAll(pageable), LeaveMapper::toResponse);
    }

    /** Only employees (role EMPLOYEE) can have a reporting manager, and that person must be an active MANAGER. */
    private Employee resolveManager(Role employeeRole, Long managerId) {
        if (managerId == null) {
            return null;
        }
        if (employeeRole != Role.EMPLOYEE) {
            throw new BusinessRuleException("Only employees can have a reporting manager.");
        }
        Employee manager = employeeRepository.findById(managerId)
                .orElseThrow(() -> new NotFoundException("Reporting manager not found"));
        if (manager.getRole() != Role.MANAGER || !manager.isActive()) {
            throw new BusinessRuleException("The reporting manager must be an active employee with the MANAGER role.");
        }
        return manager;
    }
}
