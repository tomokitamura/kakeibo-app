package com.kakeibo.model;

/**
 * 資金の置き場所・決済手段。入出金・カード利用を区別する。
 */
public enum LedgerAccount {
    YUCHO("ゆうちょ口座"),
    MIZUHO("みずほ口座"),
    PAYPAY("PayPay残高"),
    SUICA("Suica残高"),
    AU_PAY_CARD("au Payカード"),
    EPOS_CARD("エポスカード");

    private final String labelJa;

    LedgerAccount(String labelJa) {
        this.labelJa = labelJa;
    }

    public String displayJa() {
        return labelJa;
    }

    public static LedgerAccount fromDb(String raw) {
        return LedgerAccount.valueOf(raw);
    }

    /** UI の既定選択（みずほ口座） */
    public static LedgerAccount defaultForNewEntry() {
        return MIZUHO;
    }
}
