package com.company.leavemanagement.dto.request;

/** reportingManagerId = null removes the reporting manager. */
public record UpdateReportingManagerRequest(Long reportingManagerId) {
}
