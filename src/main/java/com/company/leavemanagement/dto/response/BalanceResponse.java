package com.company.leavemanagement.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record BalanceResponse(
        String phase,
        LocalDate periodStart,
        LocalDate periodEnd,
        List<Item> balances) {

    /** used includes pending requests, because pending requests reserve balance. */
    public record Item(String leaveType, BigDecimal allocated, BigDecimal used, BigDecimal remaining) {
    }
}
