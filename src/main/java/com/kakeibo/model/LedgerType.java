package com.kakeibo.model;

public enum LedgerType {
    EXPENSE,
    INCOME;

    public String displayJa() {
        return switch (this) {
            case EXPENSE -> "支出";
            case INCOME -> "収入";
        };
    }

    public static LedgerType fromDb(String raw) {
        return LedgerType.valueOf(raw);
    }
}
