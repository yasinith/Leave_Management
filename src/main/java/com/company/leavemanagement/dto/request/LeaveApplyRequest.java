package com.company.leavemanagement.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * The leave type is never sent by the client: the system picks annual or casual first.
 * useMedical only asks for medical leave, which is allowed once annual and casual leave are used up.
 */
public record LeaveApplyRequest(
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        boolean halfDay,
        @NotBlank @Size(max = 500) String reason,
        boolean useMedical) {
}
