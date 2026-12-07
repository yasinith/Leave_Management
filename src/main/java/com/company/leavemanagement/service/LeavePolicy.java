package com.company.leavemanagement.service;

import com.company.leavemanagement.entity.LeaveType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.Map;

/**
 * Pure business rules about leave periods and entitlements. No database access, so it is easy to unit test.
 *
 * <ul>
 *   <li>First year (join date up to the day before the first anniversary): only a casual pool that accrues
 *       1 day per 2 completed months, plus a half day after the first completed month.</li>
 *   <li>Transition year (first anniversary until 31 Dec of that year): annual 14, casual 7 and medical 7,
 *       pro-rated by the completed months left in the calendar year, rounded to the nearest half day.</li>
 *   <li>Every later year: calendar year (1 Jan to 31 Dec) with the full entitlement.</li>
 * </ul>
 */
@Component
public class LeavePolicy {

    public enum Phase { FIRST_YEAR, TRANSITION_YEAR, CALENDAR_YEAR }

    public record Period(Phase phase, LocalDate start, LocalDate end, Map<LeaveType, BigDecimal> allocation) {
    }

    public static final BigDecimal HALF_DAY = new BigDecimal("0.5");
    private static final BigDecimal ZERO = new BigDecimal("0.0");
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal MONTHS_IN_YEAR = BigDecimal.valueOf(12);

    private static final Map<LeaveType, BigDecimal> FULL_ENTITLEMENT = Map.of(
            LeaveType.ANNUAL, new BigDecimal("14.0"),
            LeaveType.CASUAL, new BigDecimal("7.0"),
            LeaveType.MEDICAL, new BigDecimal("7.0"));

    public Period periodFor(LocalDate joinDate, LocalDate date) {
        LocalDate anniversary = joinDate.plusYears(1);

        if (date.isBefore(anniversary)) {
            return new Period(Phase.FIRST_YEAR, joinDate, anniversary.minusDays(1), firstYearAllocation(joinDate, date));
        }

        int year = date.getYear();
        if (year == anniversary.getYear()) {
            long monthsLeft = ChronoUnit.MONTHS.between(anniversary, LocalDate.of(year + 1, 1, 1));
            return new Period(Phase.TRANSITION_YEAR, anniversary, LocalDate.of(year, 12, 31),
                    proRated((int) monthsLeft));
        }

        return new Period(Phase.CALENDAR_YEAR, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31),
                proRated(12));
    }

    /** Working days between two dates, both included. Saturdays and Sundays are not counted. */
    public BigDecimal countWorkingDays(LocalDate start, LocalDate end) {
        long count = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (isWorkingDay(d)) {
                count++;
            }
        }
        return BigDecimal.valueOf(count).setScale(1, RoundingMode.UNNECESSARY);
    }

    public boolean isWorkingDay(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
    }

    private Map<LeaveType, BigDecimal> firstYearAllocation(LocalDate joinDate, LocalDate date) {
        long completedMonths = Math.max(0, ChronoUnit.MONTHS.between(joinDate, date));
        BigDecimal casual;
        if (completedMonths >= 2) {
            casual = BigDecimal.valueOf(completedMonths / 2).setScale(1, RoundingMode.UNNECESSARY);
        } else if (completedMonths == 1) {
            casual = HALF_DAY;
        } else {
            casual = ZERO;
        }
        Map<LeaveType, BigDecimal> allocation = new EnumMap<>(LeaveType.class);
        allocation.put(LeaveType.ANNUAL, ZERO);
        allocation.put(LeaveType.CASUAL, casual);
        allocation.put(LeaveType.MEDICAL, ZERO);
        return allocation;
    }

    private Map<LeaveType, BigDecimal> proRated(int months) {
        Map<LeaveType, BigDecimal> allocation = new EnumMap<>(LeaveType.class);
        FULL_ENTITLEMENT.forEach((type, full) -> allocation.put(type, roundToHalf(
                full.multiply(BigDecimal.valueOf(months)).divide(MONTHS_IN_YEAR, 10, RoundingMode.HALF_UP))));
        return allocation;
    }

    private static BigDecimal roundToHalf(BigDecimal value) {
        return value.multiply(TWO).setScale(0, RoundingMode.HALF_UP).divide(TWO, 1, RoundingMode.UNNECESSARY);
    }
}
