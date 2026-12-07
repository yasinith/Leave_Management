package com.company.leavemanagement.controller;

import com.company.leavemanagement.dto.request.CreateEmployeeRequest;
import com.company.leavemanagement.dto.request.UpdateReportingManagerRequest;
import com.company.leavemanagement.dto.response.EmployeeResponse;
import com.company.leavemanagement.dto.response.PageResponse;
import com.company.leavemanagement.security.AuthenticatedUser;
import com.company.leavemanagement.service.EmployeeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;

    @GetMapping("/me")
    public EmployeeResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return employeeService.get(user.id());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('HR','GM')")
    public PageResponse<EmployeeResponse> list(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return employeeService.list(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('HR','GM')")
    public EmployeeResponse create(@Valid @RequestBody CreateEmployeeRequest request,
                                   @AuthenticationPrincipal AuthenticatedUser user) {
        return employeeService.create(request, user.role());
    }

    @PutMapping("/{id}/reporting-manager")
    @PreAuthorize("hasAnyRole('HR','GM')")
    public EmployeeResponse updateReportingManager(@PathVariable Long id,
                                                   @RequestBody UpdateReportingManagerRequest request) {
        return employeeService.updateReportingManager(id, request);
    }
}
