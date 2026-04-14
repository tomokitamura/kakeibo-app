package com.kakeibo.model;

import java.time.LocalDate;

/**
 * occurredOn は DB では TEXT の ISO 日付（YYYY-MM-DD）として保存（pandas の parse_dates と相性が良い）。
 */
public record LedgerEntry(
        long id,
        LocalDate occurredOn,
        int categoryId,
        String categoryName,
        long amountYen,
        LedgerType type,
        LedgerAccount account,
        String memo,
        String tags
) {
}
