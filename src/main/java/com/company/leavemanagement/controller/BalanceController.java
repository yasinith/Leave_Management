package com.company.leavemanagement.controller;

import com.company.leavemanagement.dto.response.BalanceResponse;
import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.exception.NotFoundException;
import com.company.leavemanagement.repository.EmployeeRepository;
import com.company.leavemanagement.security.AuthenticatedUser;
import com.company.leavemanagement.service.LeaveBalanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/balances")
@RequiredArgsConstructor
public class BalanceController {

    private final LeaveBalanceService balanceService;
    private final EmployeeRepository employeeRepository;

    /** Balance for the leave period that contains the given date (default: today). */
    @GetMapping("/my")
    public BalanceResponse myBalance(@AuthenticationPrincipal AuthenticatedUser user,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        Employee employee = employeeRepository.findById(user.id())
                .orElseThrow(() -> new NotFoundException("Employee not found"));
        return balanceService.getBalance(employee, date == null ? LocalDate.now() : date);
    }
}
