package com.company.leavemanagement.service;

import com.company.leavemanagement.dto.response.BalanceResponse;
import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.entity.LeaveStatus;
import com.company.leavemanagement.entity.LeaveType;
import com.company.leavemanagement.exception.BusinessRuleException;
import com.company.leavemanagement.repository.LeaveRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Balances are never stored. They are computed on demand: allocation for the period minus the days of
 * pending and approved requests (pending requests reserve balance).
 */
@Service
@RequiredArgsConstructor
public class LeaveBalanceService {

    private static final List<LeaveStatus> RESERVING = List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED);

    private final LeaveRequestRepository leaveRepository;
    private final LeavePolicy policy;

    public record Snapshot(LeavePolicy.Period period, Map<LeaveType, BigDecimal> used) {
        public BigDecimal allocated(LeaveType type) {
            return period.allocation().get(type);
        }

        public BigDecimal remaining(LeaveType type) {
            return allocated(type).subtract(used.get(type));
        }
    }

    @Transactional(readOnly = true)
    public Snapshot snapshot(Employee employee, LocalDate date) {
        LeavePolicy.Period period = policy.periodFor(employee.getJoinDate(), date);
        Map<LeaveType, BigDecimal> used = new EnumMap<>(LeaveType.class);
        for (LeaveType type : LeaveType.values()) {
            BigDecimal sum = leaveRepository.sumDays(employee.getId(), type, RESERVING, period.start(), period.end());
            used.put(type, sum == null ? BigDecimal.ZERO : sum);
        }
        return new Snapshot(period, used);
    }

    @Transactional(readOnly = true)
    public BalanceResponse getBalance(Employee employee, LocalDate date) {
        Snapshot snapshot = snapshot(employee, date);
        List<BalanceResponse.Item> items = Arrays.stream(LeaveType.values())
                .map(type -> new BalanceResponse.Item(type.name(), snapshot.allocated(type),
                        snapshot.used().get(type), snapshot.remaining(type)))
                .toList();
        LeavePolicy.Period period = snapshot.period();
        return new BalanceResponse(period.phase().name(), period.start(), period.end(), items);
    }

    /**
     * For leave that is only recorded (General Manager): never refused for lack of balance.
     * Picks annual if it covers the days, else casual if it does, else medical when asked for, else annual.
     */
    public LeaveType chooseTypeForRecordOnly(Snapshot snapshot, BigDecimal days, boolean useMedical) {
        if (useMedical) {
            return LeaveType.MEDICAL;
        }
        if (snapshot.remaining(LeaveType.ANNUAL).compareTo(days) >= 0) {
            return LeaveType.ANNUAL;
        }
        if (snapshot.remaining(LeaveType.CASUAL).compareTo(days) >= 0) {
            return LeaveType.CASUAL;
        }
        return LeaveType.ANNUAL;
    }

    /**
     * The system picks the leave type: annual first, then casual. Medical leave is only possible when the
     * employee asks for it and both annual and casual leave are used up.
     */
    public LeaveType chooseType(Snapshot snapshot, BigDecimal days, boolean useMedical) {
        BigDecimal annual = snapshot.remaining(LeaveType.ANNUAL);
        BigDecimal casual = snapshot.remaining(LeaveType.CASUAL);
        BigDecimal medical = snapshot.remaining(LeaveType.MEDICAL);
        boolean annualCovers = annual.compareTo(days) >= 0;
        boolean casualCovers = casual.compareTo(days) >= 0;
        boolean annualAndCasualExhausted = annual.signum() <= 0 && casual.signum() <= 0;

        if (useMedical) {
            if (!annualAndCasualExhausted) {
                throw new BusinessRuleException("Medical leave can only be used after annual and casual leave are used up. "
                        + "Remaining: annual " + annual + ", casual " + casual + ".");
            }
            if (medical.compareTo(days) < 0) {
                throw new BusinessRuleException("Not enough medical leave: requested " + days
                        + " day(s), remaining " + medical + ".");
            }
            return LeaveType.MEDICAL;
        }

        if (annualCovers) {
            return LeaveType.ANNUAL;
        }
        if (casualCovers) {
            return LeaveType.CASUAL;
        }
        if (annualAndCasualExhausted && medical.signum() > 0) {
            throw new BusinessRuleException("Annual and casual leave are used up. "
                    + "Apply again with useMedical = true to use medical leave (remaining " + medical + ").");
        }
        throw new BusinessRuleException("Not enough leave: requested " + days + " day(s), remaining annual "
                + annual + ", casual " + casual + ". Reduce the number of days or split the request.");
    }
}
