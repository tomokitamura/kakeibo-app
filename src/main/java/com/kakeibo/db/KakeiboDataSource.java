package com.kakeibo.db;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public final class KakeiboDataSource implements AutoCloseable {

    private final String jdbcUrl;

    public KakeiboDataSource(Path databaseFile) throws IOException, SQLException {
        Files.createDirectories(databaseFile.getParent());
        this.jdbcUrl = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        try (Connection c = connection(); Statement st = c.createStatement()) {
            st.executeUpdate(Schema.INIT);
        }
        migrateLedgerAccountIfNeeded();
        ensureLedgerAccountIndex();
        seedCategoriesIfEmpty();
    }

    /**
     * v1.0.0 以前の DB（account 列なし）向け。既存行はみずほ口座として補完する。
     */
    private void migrateLedgerAccountIfNeeded() throws SQLException {
        try (Connection c = connection()) {
            if (columnExists(c, "ledger_entry", "account")) {
                return;
            }
        }
        try (Connection c = connection(); Statement st = c.createStatement()) {
            st.executeUpdate("""
                    ALTER TABLE ledger_entry ADD COLUMN account TEXT NOT NULL DEFAULT 'MIZUHO'
                    """);
        }
    }

    /** account 列が存在するときだけ付与（INIT では未作成。旧 DB は migrate 後に必要） */
    private void ensureLedgerAccountIndex() throws SQLException {
        try (Connection c = connection()) {
            if (!columnExists(c, "ledger_entry", "account")) {
                return;
            }
        }
        try (Connection c = connection(); Statement st = c.createStatement()) {
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_ledger_account ON ledger_entry(account)");
        }
    }

    private static boolean columnExists(Connection c, String tableName, String columnName) throws SQLException {
        DatabaseMetaData md = c.getMetaData();
        try (ResultSet rs = md.getColumns(null, null, tableName, columnName)) {
            return rs.next();
        }
    }

    public Connection connection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    private void seedCategoriesIfEmpty() throws SQLException {
        try (Connection c = connection(); Statement st = c.createStatement()) {
            var rs = st.executeQuery("SELECT COUNT(*) FROM category");
            rs.next();
            if (rs.getInt(1) > 0) {
                return;
            }
        }
        String[] names = {
                "食費", "日用品", "交通", "光熱費", "通信", "住居", "医療・保険",
                "教育", "娯楽", "衣服", "その他", "未分類"
        };
        try (Connection c = connection(); var ps = c.prepareStatement(
                "INSERT INTO category (name, sort_order) VALUES (?, ?)")) {
            for (int i = 0; i < names.length; i++) {
                ps.setString(1, names[i]);
                ps.setInt(2, i);
                ps.executeUpdate();
            }
        }
    }

    @Override
    public void close() {
        // DriverManager connections are closed per use; nothing to close
    }
}
