package com.kakeibo.db;

final class Schema {

    static final String INIT = """
            PRAGMA foreign_keys = ON;
            CREATE TABLE IF NOT EXISTS category (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE,
                sort_order INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE IF NOT EXISTS ledger_entry (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                occurred_on TEXT NOT NULL,
                category_id INTEGER NOT NULL REFERENCES category(id),
                amount_yen INTEGER NOT NULL,
                type TEXT NOT NULL CHECK (type IN ('EXPENSE','INCOME')),
                account TEXT NOT NULL CHECK (account IN (
                    'YUCHO','MIZUHO','PAYPAY','SUICA','AU_PAY_CARD','EPOS_CARD'
                )),
                memo TEXT,
                created_at TEXT NOT NULL DEFAULT (datetime('now','localtime'))
            );
            CREATE INDEX IF NOT EXISTS idx_ledger_occurred ON ledger_entry(occurred_on);
            CREATE INDEX IF NOT EXISTS idx_ledger_category ON ledger_entry(category_id);
            CREATE INDEX IF NOT EXISTS idx_ledger_type ON ledger_entry(type);
            CREATE TABLE IF NOT EXISTS budget_monthly (
                ym TEXT PRIMARY KEY,
                amount_yen INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS budget_category (
                ym TEXT NOT NULL,
                category_id INTEGER NOT NULL REFERENCES category(id),
                amount_yen INTEGER NOT NULL,
                PRIMARY KEY (ym, category_id)
            );
            CREATE TABLE IF NOT EXISTS recurring_rule (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                day_of_month INTEGER NOT NULL CHECK (day_of_month BETWEEN 1 AND 28),
                category_id INTEGER NOT NULL REFERENCES category(id),
                amount_yen INTEGER NOT NULL,
                type TEXT NOT NULL CHECK (type IN ('EXPENSE','INCOME')),
                account TEXT NOT NULL CHECK (account IN (
                    'YUCHO','MIZUHO','PAYPAY','SUICA','AU_PAY_CARD','EPOS_CARD'
                )),
                memo TEXT,
                enabled INTEGER NOT NULL DEFAULT 1,
                last_applied_ym TEXT
            );
            CREATE TABLE IF NOT EXISTS tag (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE
            );
            CREATE TABLE IF NOT EXISTS entry_tag (
                entry_id INTEGER NOT NULL REFERENCES ledger_entry(id) ON DELETE CASCADE,
                tag_id INTEGER NOT NULL REFERENCES tag(id) ON DELETE CASCADE,
                PRIMARY KEY (entry_id, tag_id)
            );
            CREATE INDEX IF NOT EXISTS idx_entry_tag_entry ON entry_tag(entry_id);
            CREATE INDEX IF NOT EXISTS idx_entry_tag_tag ON entry_tag(tag_id);
            """;

    private Schema() {
    }
}
