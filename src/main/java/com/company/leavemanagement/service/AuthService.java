package com.company.leavemanagement.service;

import com.company.leavemanagement.dto.request.LoginRequest;
import com.company.leavemanagement.dto.response.LoginResponse;
import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.exception.NotFoundException;
import com.company.leavemanagement.mapper.LeaveMapper;
import com.company.leavemanagement.repository.EmployeeRepository;
import com.company.leavemanagement.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final EmployeeRepository employeeRepository;
    private final JwtService jwtService;

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        // Throws BadCredentialsException / DisabledException, mapped to 401 by the exception handler.
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));

        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Employee not found"));
        return new LoginResponse(jwtService.generateToken(employee), "Bearer", LeaveMapper.toResponse(employee));
    }
}
