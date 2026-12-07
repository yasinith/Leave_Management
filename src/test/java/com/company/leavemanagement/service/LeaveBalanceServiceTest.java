package com.company.leavemanagement.service;

import com.company.leavemanagement.entity.LeaveType;
import com.company.leavemanagement.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeaveBalanceServiceTest {

    private final LeaveBalanceService service = new LeaveBalanceService(null, new LeavePolicy());

    private static LeaveBalanceService.Snapshot snapshot(String annual, String casual, String medical) {
        Map<LeaveType, BigDecimal> allocation = new EnumMap<>(LeaveType.class);
        allocation.put(LeaveType.ANNUAL, new BigDecimal(annual));
        allocation.put(LeaveType.CASUAL, new BigDecimal(casual));
        allocation.put(LeaveType.MEDICAL, new BigDecimal(medical));
        Map<LeaveType, BigDecimal> used = new EnumMap<>(LeaveType.class);
        for (LeaveType t : LeaveType.values()) {
            used.put(t, BigDecimal.ZERO);
        }
        var period = new LeavePolicy.Period(LeavePolicy.Phase.CALENDAR_YEAR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), allocation);
        return new LeaveBalanceService.Snapshot(period, used);
    }

    private static BigDecimal days(String v) {
        return new BigDecimal(v);
    }

    @Test
    void annualIsPickedFirst_thenCasual() {
        assertThat(service.chooseType(snapshot("5", "5", "5"), days("2"), false)).isEqualTo(LeaveType.ANNUAL);
        assertThat(service.chooseType(snapshot("1", "5", "5"), days("2"), false)).isEqualTo(LeaveType.CASUAL);
    }

    @Test
    void medicalOnlyWhenAnnualAndCasualAreExhaustedAndRequested() {
        assertThat(service.chooseType(snapshot("0", "0", "7"), days("2"), true)).isEqualTo(LeaveType.MEDICAL);
        assertThatThrownBy(() -> service.chooseType(snapshot("0", "1", "7"), days("2"), true))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.chooseType(snapshot("0", "0", "7"), days("2"), false))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void notEnoughLeaveIsRefused() {
        assertThatThrownBy(() -> service.chooseType(snapshot("1", "0", "7"), days("2"), false))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void recordOnlyLeaveIsNeverRefusedForLackOfBalance() {
        assertThat(service.chooseTypeForRecordOnly(snapshot("0", "0", "0"), days("3"), false))
                .isEqualTo(LeaveType.ANNUAL);
        assertThat(service.chooseTypeForRecordOnly(snapshot("0", "5", "0"), days("3"), false))
                .isEqualTo(LeaveType.CASUAL);
        assertThat(service.chooseTypeForRecordOnly(snapshot("0", "0", "0"), days("3"), true))
                .isEqualTo(LeaveType.MEDICAL);
    }
}
