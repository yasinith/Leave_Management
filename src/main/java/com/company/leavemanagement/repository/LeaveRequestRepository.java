package com.company.leavemanagement.repository;

import com.company.leavemanagement.entity.LeaveRequest;
import com.company.leavemanagement.entity.LeaveStatus;
import com.company.leavemanagement.entity.LeaveType;
import com.company.leavemanagement.entity.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    /** Days already used or reserved. Returns null when there are no matching rows. */
    @Query("""
            select sum(l.days) from LeaveRequest l
            where l.employee.id = :employeeId
              and l.leaveType = :type
              and l.status in :statuses
              and l.startDate between :from and :to
            """)
    BigDecimal sumDays(@Param("employeeId") Long employeeId,
                       @Param("type") LeaveType type,
                       @Param("statuses") Collection<LeaveStatus> statuses,
                       @Param("from") LocalDate from,
                       @Param("to") LocalDate to);

    @Query("""
            select count(l) > 0 from LeaveRequest l
            where l.employee.id = :employeeId
              and l.status in :statuses
              and l.startDate <= :end
              and l.endDate >= :start
            """)
    boolean existsOverlap(@Param("employeeId") Long employeeId,
                          @Param("statuses") Collection<LeaveStatus> statuses,
                          @Param("start") LocalDate start,
                          @Param("end") LocalDate end);

    Page<LeaveRequest> findByEmployeeIdOrderByCreatedAtDesc(Long employeeId, Pageable pageable);

    /** Pending requests the given person may decide: assigned to them personally, or to their role pool. */
    @Query("""
            select l from LeaveRequest l
            where l.status = :status
              and l.employee.id <> :me
              and (l.approverId = :me or (l.approverId is null and l.approverRole = :role))
            order by l.createdAt asc
            """)
    Page<LeaveRequest> findPendingFor(@Param("me") Long me,
                                      @Param("role") Role role,
                                      @Param("status") LeaveStatus status,
                                      Pageable pageable);
}
