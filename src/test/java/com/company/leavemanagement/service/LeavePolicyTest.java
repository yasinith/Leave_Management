package com.company.leavemanagement.service;

import com.company.leavemanagement.entity.LeaveType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class LeavePolicyTest {

    private final LeavePolicy policy = new LeavePolicy();

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    @Test
    void firstYear_noLeaveBeforeOneCompletedMonth() {
        var period = policy.periodFor(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 2, 10));
        assertThat(period.phase()).isEqualTo(LeavePolicy.Phase.FIRST_YEAR);
        assertThat(period.allocation().get(LeaveType.CASUAL)).isEqualByComparingTo(d("0"));
        assertThat(period.allocation().get(LeaveType.ANNUAL)).isEqualByComparingTo(d("0"));
        assertThat(period.allocation().get(LeaveType.MEDICAL)).isEqualByComparingTo(d("0"));
    }

    @Test
    void firstYear_halfDayAfterOneMonth() {
        var period = policy.periodFor(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 2, 15));
        assertThat(period.allocation().get(LeaveType.CASUAL)).isEqualByComparingTo(d("0.5"));
    }

    @Test
    void firstYear_oneDayPerTwoCompletedMonths() {
        LocalDate join = LocalDate.of(2026, 1, 15);
        assertThat(policy.periodFor(join, LocalDate.of(2026, 3, 15)).allocation().get(LeaveType.CASUAL))
                .isEqualByComparingTo(d("1"));
        assertThat(policy.periodFor(join, LocalDate.of(2026, 4, 20)).allocation().get(LeaveType.CASUAL))
                .isEqualByComparingTo(d("1"));
        assertThat(policy.periodFor(join, LocalDate.of(2026, 5, 15)).allocation().get(LeaveType.CASUAL))
                .isEqualByComparingTo(d("2"));
        assertThat(policy.periodFor(join, LocalDate.of(2026, 12, 20)).allocation().get(LeaveType.CASUAL))
                .isEqualByComparingTo(d("5"));
    }

    @Test
    void firstYear_periodIsPersonalYearFromJoinDate() {
        var period = policy.periodFor(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 6, 1));
        assertThat(period.start()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(period.end()).isEqualTo(LocalDate.of(2027, 1, 14));
    }

    @Test
    void transitionYear_isProRatedByRemainingMonths() {
        // first anniversary 1 Aug 2026 -> 5 months left (Aug..Dec)
        var period = policy.periodFor(LocalDate.of(2025, 8, 1), LocalDate.of(2026, 9, 1));
        assertThat(period.phase()).isEqualTo(LeavePolicy.Phase.TRANSITION_YEAR);
        assertThat(period.start()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(period.end()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(period.allocation().get(LeaveType.ANNUAL)).isEqualByComparingTo(d("6"));    // 14*5/12 = 5.83
        assertThat(period.allocation().get(LeaveType.CASUAL)).isEqualByComparingTo(d("3"));    // 7*5/12 = 2.92
        assertThat(period.allocation().get(LeaveType.MEDICAL)).isEqualByComparingTo(d("3"));
    }

    @Test
    void transitionYear_anniversaryOnFirstOfJanuaryGivesFullEntitlement() {
        var period = policy.periodFor(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 3, 1));
        assertThat(period.phase()).isEqualTo(LeavePolicy.Phase.TRANSITION_YEAR);
        assertThat(period.allocation().get(LeaveType.ANNUAL)).isEqualByComparingTo(d("14"));
    }

    @Test
    void laterYears_useCalendarYearWithFullEntitlement() {
        var period = policy.periodFor(LocalDate.of(2020, 3, 10), LocalDate.of(2026, 6, 1));
        assertThat(period.phase()).isEqualTo(LeavePolicy.Phase.CALENDAR_YEAR);
        assertThat(period.start()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(period.end()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(period.allocation().get(LeaveType.ANNUAL)).isEqualByComparingTo(d("14"));
        assertThat(period.allocation().get(LeaveType.CASUAL)).isEqualByComparingTo(d("7"));
        assertThat(period.allocation().get(LeaveType.MEDICAL)).isEqualByComparingTo(d("7"));
    }

    @Test
    void workingDays_skipWeekends() {
        // Friday 2026-12-04 to Monday 2026-12-07
        assertThat(policy.countWorkingDays(LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 7)))
                .isEqualByComparingTo(d("2"));
        // Saturday and Sunday only
        assertThat(policy.countWorkingDays(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 6)))
                .isEqualByComparingTo(d("0"));
    }
}
