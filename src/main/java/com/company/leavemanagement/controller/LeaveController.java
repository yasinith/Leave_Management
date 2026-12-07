package com.company.leavemanagement.controller;

import com.company.leavemanagement.dto.request.LeaveApplyRequest;
import com.company.leavemanagement.dto.request.RejectLeaveRequest;
import com.company.leavemanagement.dto.response.LeaveResponse;
import com.company.leavemanagement.dto.response.PageResponse;
import com.company.leavemanagement.security.AuthenticatedUser;
import com.company.leavemanagement.service.LeaveRequestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/leaves")
@RequiredArgsConstructor
public class LeaveController {

    private final LeaveRequestService leaveService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LeaveResponse apply(@Valid @RequestBody LeaveApplyRequest request,
                               @AuthenticationPrincipal AuthenticatedUser user) {
        return leaveService.apply(user.id(), request);
    }

    @GetMapping("/my")
    public PageResponse<LeaveResponse> myLeaves(@AuthenticationPrincipal AuthenticatedUser user,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return leaveService.myLeaves(user.id(), pageable(page, size));
    }

    /** Pending requests assigned to the caller personally, or to the caller's role (for example any HR person). */
    @GetMapping("/pending-approvals")
    public PageResponse<LeaveResponse> pendingApprovals(@AuthenticationPrincipal AuthenticatedUser user,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return leaveService.pendingApprovals(user.id(), user.role(), pageable(page, size));
    }

    @PutMapping("/{id}/approve")
    public LeaveResponse approve(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
        return leaveService.approve(id, user.id());
    }

    @PutMapping("/{id}/reject")
    public LeaveResponse reject(@PathVariable Long id,
                                @Valid @RequestBody RejectLeaveRequest request,
                                @AuthenticationPrincipal AuthenticatedUser user) {
        return leaveService.reject(id, user.id(), request.reason());
    }

    @PutMapping("/{id}/cancel")
    public LeaveResponse cancel(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
        return leaveService.cancel(id, user.id());
    }

    private static Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }
}
