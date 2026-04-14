package com.kakeibo.repo;

import com.kakeibo.model.LedgerAccount;
import com.kakeibo.model.LedgerEntry;
import com.kakeibo.model.LedgerType;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class LedgerRepository {

    public long insert(
            Connection c,
            LocalDate occurredOn,
            int categoryId,
            long amountYen,
            LedgerType type,
            LedgerAccount account,
            String memo
    ) throws SQLException {
        String sql = """
                INSERT INTO ledger_entry (occurred_on, category_id, amount_yen, type, account, memo)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (var ps = c.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, occurredOn.toString());
            ps.setInt(2, categoryId);
            ps.setLong(3, amountYen);
            ps.setString(4, type.name());
            ps.setString(5, account.name());
            ps.setString(6, memo == null || memo.isBlank() ? null : memo.trim());
            ps.executeUpdate();
            var keys = ps.getGeneratedKeys();
            keys.next();
            return keys.getLong(1);
        }
    }

    public void deleteById(Connection c, long id) throws SQLException {
        try (var ps = c.prepareStatement("DELETE FROM ledger_entry WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    public Optional<LedgerEntry> findById(Connection c, long id) throws SQLException {
        String sql = """
                SELECT e.id, e.occurred_on, e.category_id, cat.name AS category_name,
                       e.amount_yen, e.type, e.account, e.memo,
                       COALESCE(GROUP_CONCAT(t.name, ','), '') AS tags
                FROM ledger_entry e
                JOIN category cat ON cat.id = e.category_id
                LEFT JOIN entry_tag et ON et.entry_id = e.id
                LEFT JOIN tag t ON t.id = et.tag_id
                WHERE e.id = ?
                GROUP BY e.id, e.occurred_on, e.category_id, cat.name, e.amount_yen, e.type, e.account, e.memo
                """;
        try (var ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            var rs = ps.executeQuery();
            if (!rs.next()) {
                return Optional.empty();
            }
            return Optional.of(mapRow(rs));
        }
    }

    public List<LedgerEntry> listByYearMonth(Connection c, YearMonth ym) throws SQLException {
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();
        return listBetween(c, start, end);
    }

    public List<LedgerEntry> listBetween(Connection c, LocalDate from, LocalDate to) throws SQLException {
        String sql = """
                SELECT e.id, e.occurred_on, e.category_id, cat.name AS category_name,
                       e.amount_yen, e.type, e.account, e.memo,
                       COALESCE(GROUP_CONCAT(t.name, ','), '') AS tags
                FROM ledger_entry e
                JOIN category cat ON cat.id = e.category_id
                LEFT JOIN entry_tag et ON et.entry_id = e.id
                LEFT JOIN tag t ON t.id = et.tag_id
                WHERE e.occurred_on BETWEEN ? AND ?
                GROUP BY e.id, e.occurred_on, e.category_id, cat.name, e.amount_yen, e.type, e.account, e.memo
                ORDER BY e.occurred_on DESC, e.id DESC
                """;
        var out = new ArrayList<LedgerEntry>();
        try (var ps = c.prepareStatement(sql)) {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
            var rs = ps.executeQuery();
            while (rs.next()) {
                out.add(mapRow(rs));
            }
        }
        return out;
    }

    private LedgerEntry mapRow(java.sql.ResultSet rs) throws SQLException {
        return new LedgerEntry(
                rs.getLong("id"),
                LocalDate.parse(rs.getString("occurred_on")),
                rs.getInt("category_id"),
                rs.getString("category_name"),
                rs.getLong("amount_yen"),
                LedgerType.fromDb(rs.getString("type")),
                LedgerAccount.fromDb(rs.getString("account")),
                rs.getString("memo") == null ? "" : rs.getString("memo"),
                rs.getString("tags")
        );
    }
}
