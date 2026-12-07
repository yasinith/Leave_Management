package com.company.leavemanagement.dto.response;

public record LoginResponse(String token, String tokenType, EmployeeResponse employee) {
}
