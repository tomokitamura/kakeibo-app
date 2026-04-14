package com.kakeibo.service;

import com.kakeibo.db.KakeiboDataSource;
import com.kakeibo.model.Category;
import com.kakeibo.model.LedgerAccount;
import com.kakeibo.model.LedgerEntry;
import com.kakeibo.model.LedgerType;
import com.kakeibo.repo.CategoryRepository;
import com.kakeibo.repo.LedgerRepository;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public class LedgerService {

    private final KakeiboDataSource dataSource;
    private final CategoryRepository categories = new CategoryRepository();
    private final LedgerRepository ledger = new LedgerRepository();

    public LedgerService(KakeiboDataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<Category> categories() {
        try (var c = dataSource.connection()) {
            return categories.listAll(c);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<LedgerEntry> entriesForMonth(YearMonth ym) {
        try (var c = dataSource.connection()) {
            return ledger.listByYearMonth(c, ym);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<LedgerEntry> entriesBetween(LocalDate from, LocalDate to) {
        try (var c = dataSource.connection()) {
            return ledger.listBetween(c, from, to);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<LedgerEntry> searchEntries(EntryFilter filter) {
        LocalDate from = filter.from() == null ? LocalDate.of(2000, 1, 1) : filter.from();
        LocalDate to = filter.to() == null ? LocalDate.of(2099, 12, 31) : filter.to();
        return entriesBetween(from, to).stream()
                .filter(e -> filter.categoryId() == null || e.categoryId() == filter.categoryId())
                .filter(e -> filter.account() == null || e.account() == filter.account())
                .filter(e -> filter.type() == null || e.type() == filter.type())
                .filter(e -> filter.minAmountYen() == null || e.amountYen() >= filter.minAmountYen())
                .filter(e -> filter.maxAmountYen() == null || e.amountYen() <= filter.maxAmountYen())
                .filter(e -> containsIgnoreCase(e.memo(), filter.memoContains()))
                .filter(e -> containsIgnoreCase(e.tags(), filter.tagContains()))
                .toList();
    }

    public void addEntry(
            LocalDate date,
            int categoryId,
            long amountYen,
            LedgerType type,
            LedgerAccount account,
            String memo,
            String tagsCsv
    ) {
        if (amountYen <= 0) {
            throw new IllegalArgumentException("金額は正の整数（円）で入力してください。");
        }
        try (var c = dataSource.connection()) {
            c.setAutoCommit(false);
            try {
                long id = ledger.insert(c, date, categoryId, amountYen, type, account, memo);
                updateTags(c, id, parseTags(tagsCsv));
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void deleteEntry(long id) {
        try (var c = dataSource.connection()) {
            ledger.deleteById(c, id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public MonthSummary summarize(YearMonth ym) {
        var entries = entriesForMonth(ym);
        long income = 0;
        long expense = 0;
        for (var e : entries) {
            if (e.type() == LedgerType.INCOME) {
                income += e.amountYen();
            } else {
                expense += e.amountYen();
            }
        }
        return new MonthSummary(income, expense, income - expense);
    }

    public List<AccountMonthRollup> summarizeByAccount(YearMonth ym) {
        var entries = entriesForMonth(ym);
        var income = new EnumMap<LedgerAccount, Long>(LedgerAccount.class);
        var expense = new EnumMap<LedgerAccount, Long>(LedgerAccount.class);
        for (var e : entries) {
            if (e.type() == LedgerType.INCOME) {
                income.merge(e.account(), e.amountYen(), Long::sum);
            } else {
                expense.merge(e.account(), e.amountYen(), Long::sum);
            }
        }
        var out = new ArrayList<AccountMonthRollup>();
        for (var a : LedgerAccount.values()) {
            long inc = income.getOrDefault(a, 0L);
            long exp = expense.getOrDefault(a, 0L);
            out.add(new AccountMonthRollup(a, inc, exp));
        }
        return out;
    }

    public List<CategoryExpenseRank> topExpenseCategories(YearMonth ym, int limit) {
        var totals = new HashMap<String, Long>();
        for (var e : entriesForMonth(ym)) {
            if (e.type() != LedgerType.EXPENSE) {
                continue;
            }
            totals.merge(e.categoryName(), e.amountYen(), Long::sum);
        }
        return totals.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
                .limit(Math.max(0, limit))
                .map(e -> new CategoryExpenseRank(e.getKey(), e.getValue()))
                .toList();
    }

    public Optional<Long> monthBudget(YearMonth ym) {
        try (var c = dataSource.connection();
             var ps = c.prepareStatement("SELECT amount_yen FROM budget_monthly WHERE ym = ?")) {
            ps.setString(1, ym.toString());
            var rs = ps.executeQuery();
            return rs.next() ? Optional.of(rs.getLong(1)) : Optional.empty();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void setMonthBudget(YearMonth ym, long amountYen) {
        try (var c = dataSource.connection();
             var ps = c.prepareStatement("""
                     INSERT INTO budget_monthly (ym, amount_yen) VALUES (?, ?)
                     ON CONFLICT(ym) DO UPDATE SET amount_yen = excluded.amount_yen
                     """)) {
            ps.setString(1, ym.toString());
            ps.setLong(2, amountYen);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Map<Integer, Long> categoryBudgets(YearMonth ym) {
        Map<Integer, Long> out = new HashMap<>();
        try (var c = dataSource.connection();
             var ps = c.prepareStatement("SELECT category_id, amount_yen FROM budget_category WHERE ym = ?")) {
            ps.setString(1, ym.toString());
            var rs = ps.executeQuery();
            while (rs.next()) {
                out.put(rs.getInt("category_id"), rs.getLong("amount_yen"));
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void setCategoryBudget(YearMonth ym, int categoryId, long amountYen) {
        try (var c = dataSource.connection();
             var ps = c.prepareStatement("""
                     INSERT INTO budget_category (ym, category_id, amount_yen) VALUES (?, ?, ?)
                     ON CONFLICT(ym, category_id) DO UPDATE SET amount_yen = excluded.amount_yen
                     """)) {
            ps.setString(1, ym.toString());
            ps.setInt(2, categoryId);
            ps.setLong(3, amountYen);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<BudgetAlert> budgetAlerts(YearMonth ym) {
        var categoryBudgetMap = categoryBudgets(ym);
        var categoryUsed = new HashMap<Integer, Long>();
        for (var e : entriesForMonth(ym)) {
            if (e.type() == LedgerType.EXPENSE) {
                categoryUsed.merge(e.categoryId(), e.amountYen(), Long::sum);
            }
        }
        var byId = categories().stream().collect(java.util.stream.Collectors.toMap(Category::id, c -> c));
        var out = new ArrayList<BudgetAlert>();

        long totalExpense = categoryUsed.values().stream().mapToLong(Long::longValue).sum();
        monthBudget(ym).ifPresent(totalBudget -> {
            if (totalExpense > totalBudget) {
                out.add(new BudgetAlert("月間予算", totalExpense, totalBudget));
            }
        });

        for (var e : categoryBudgetMap.entrySet()) {
            long used = categoryUsed.getOrDefault(e.getKey(), 0L);
            if (used > e.getValue()) {
                String name = byId.containsKey(e.getKey()) ? byId.get(e.getKey()).name() : "カテゴリ" + e.getKey();
                out.add(new BudgetAlert(name, used, e.getValue()));
            }
        }
        return out;
    }

    public long addRecurringRule(RecurringRule rule) {
        try (var c = dataSource.connection();
             var ps = c.prepareStatement("""
                     INSERT INTO recurring_rule (title, day_of_month, category_id, amount_yen, type, account, memo, enabled, last_applied_ym)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                     """, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, rule.title());
            ps.setInt(2, rule.dayOfMonth());
            ps.setInt(3, rule.categoryId());
            ps.setLong(4, rule.amountYen());
            ps.setString(5, rule.type().name());
            ps.setString(6, rule.account().name());
            ps.setString(7, rule.memo());
            ps.setInt(8, rule.enabled() ? 1 : 0);
            ps.setString(9, rule.lastAppliedYm());
            ps.executeUpdate();
            var keys = ps.getGeneratedKeys();
            keys.next();
            return keys.getLong(1);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<RecurringRule> recurringRules() {
        try (var c = dataSource.connection();
             var st = c.createStatement();
             var rs = st.executeQuery("""
                     SELECT id, title, day_of_month, category_id, amount_yen, type, account, memo, enabled, last_applied_ym
                     FROM recurring_rule ORDER BY enabled DESC, id DESC
                     """)) {
            var out = new ArrayList<RecurringRule>();
            while (rs.next()) {
                out.add(new RecurringRule(
                        rs.getLong("id"),
                        rs.getString("title"),
                        rs.getInt("day_of_month"),
                        rs.getInt("category_id"),
                        rs.getLong("amount_yen"),
                        LedgerType.fromDb(rs.getString("type")),
                        LedgerAccount.fromDb(rs.getString("account")),
                        rs.getString("memo") == null ? "" : rs.getString("memo"),
                        rs.getInt("enabled") == 1,
                        rs.getString("last_applied_ym")
                ));
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public int applyRecurringForMonth(YearMonth ym) {
        List<RecurringRule> rules = recurringRules().stream().filter(RecurringRule::enabled).toList();
        int inserted = 0;
        try (var c = dataSource.connection()) {
            c.setAutoCommit(false);
            try {
                for (var rule : rules) {
                    if (ym.toString().equals(rule.lastAppliedYm())) {
                        continue;
                    }
                    LocalDate d = ym.atDay(rule.dayOfMonth());
                    ledger.insert(c, d, rule.categoryId(), rule.amountYen(), rule.type(), rule.account(), rule.memo());
                    try (var ps = c.prepareStatement("UPDATE recurring_rule SET last_applied_ym = ? WHERE id = ?")) {
                        ps.setString(1, ym.toString());
                        ps.setLong(2, rule.id());
                        ps.executeUpdate();
                    }
                    inserted++;
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return inserted;
    }

    public Path exportCsvForMonth(YearMonth ym, Path targetFile) {
        var entries = entriesForMonth(ym);
        String header = "id,occurred_on,category_id,category_name,amount_yen,type,account,tags,memo\n";
        StringBuilder sb = new StringBuilder(header);
        for (var e : entries) {
            sb.append(e.id()).append(',')
                    .append(e.occurredOn()).append(',')
                    .append(e.categoryId()).append(',')
                    .append(csvEscape(e.categoryName())).append(',')
                    .append(e.amountYen()).append(',')
                    .append(e.type().name()).append(',')
                    .append(e.account().name()).append(',')
                    .append(csvEscape(e.tags())).append(',')
                    .append(csvEscape(e.memo()))
                    .append('\n');
        }
        try {
            Files.createDirectories(targetFile.getParent());
            Files.writeString(targetFile, sb.toString(), StandardCharsets.UTF_8);
            return targetFile;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public ImportResult importDelimited(Path file, boolean tabSeparated) {
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.size() <= 1) {
                return new ImportResult(0, 0, List.of("データ行がありません"));
            }
            String delimiter = tabSeparated ? "\t" : ",";
            Map<String, Integer> categoryMap = categories().stream()
                    .collect(java.util.stream.Collectors.toMap(Category::name, Category::id));
            int ok = 0;
            int ng = 0;
            List<String> errors = new ArrayList<>();
            for (int i = 1; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] cols = line.split(delimiter, -1);
                try {
                    String date = getCol(cols, 0);
                    String categoryName = getCol(cols, 1);
                    long amount = Long.parseLong(getCol(cols, 2));
                    LedgerType type = LedgerType.fromDb(getCol(cols, 3).toUpperCase(Locale.ROOT));
                    LedgerAccount account = LedgerAccount.fromDb(getCol(cols, 4).toUpperCase(Locale.ROOT));
                    String tags = cols.length > 5 ? cols[5] : "";
                    String memo = cols.length > 6 ? cols[6] : "";
                    Integer categoryId = categoryMap.get(categoryName);
                    if (categoryId == null) {
                        throw new IllegalArgumentException("カテゴリ未登録: " + categoryName);
                    }
                    addEntry(LocalDate.parse(date, DateTimeFormatter.ISO_DATE), categoryId, amount, type, account, memo, tags);
                    ok++;
                } catch (Exception ex) {
                    ng++;
                    errors.add((i + 1) + "行目: " + ex.getMessage());
                }
            }
            return new ImportResult(ok, ng, errors);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String getCol(String[] cols, int idx) {
        if (cols.length <= idx) {
            throw new IllegalArgumentException("列不足");
        }
        return cols[idx].trim();
    }

    private void updateTags(java.sql.Connection c, long entryId, List<String> tags) throws SQLException {
        try (var del = c.prepareStatement("DELETE FROM entry_tag WHERE entry_id = ?")) {
            del.setLong(1, entryId);
            del.executeUpdate();
        }
        for (String tag : tags) {
            long tagId;
            try (var ins = c.prepareStatement("INSERT OR IGNORE INTO tag(name) VALUES (?)")) {
                ins.setString(1, tag);
                ins.executeUpdate();
            }
            try (var sel = c.prepareStatement("SELECT id FROM tag WHERE name = ?")) {
                sel.setString(1, tag);
                var rs = sel.executeQuery();
                rs.next();
                tagId = rs.getLong(1);
            }
            try (var rel = c.prepareStatement("INSERT OR IGNORE INTO entry_tag(entry_id, tag_id) VALUES (?, ?)")) {
                rel.setLong(1, entryId);
                rel.setLong(2, tagId);
                rel.executeUpdate();
            }
        }
    }

    private static List<String> parseTags(String tagsCsv) {
        if (tagsCsv == null || tagsCsv.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(tagsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    private static boolean containsIgnoreCase(String src, String q) {
        if (q == null || q.isBlank()) {
            return true;
        }
        String v = src == null ? "" : src;
        return v.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT));
    }

    private static String csvEscape(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace("\"", "\"\"");
        if (t.contains(",") || t.contains("\"") || t.contains("\n") || t.contains("\r")) {
            return "\"" + t + "\"";
        }
        return t;
    }

    public record MonthSummary(long incomeYen, long expenseYen, long balanceYen) { }

    public record AccountMonthRollup(LedgerAccount account, long incomeYen, long expenseYen) {
        public long netYen() { return incomeYen - expenseYen; }
    }

    public record CategoryExpenseRank(String categoryName, long expenseYen) { }

    public record EntryFilter(
            LocalDate from,
            LocalDate to,
            Integer categoryId,
            LedgerAccount account,
            LedgerType type,
            Long minAmountYen,
            Long maxAmountYen,
            String memoContains,
            String tagContains
    ) { }

    public record BudgetAlert(String targetName, long usedYen, long budgetYen) {
        public long overYen() { return usedYen - budgetYen; }
    }

    public record RecurringRule(
            long id,
            String title,
            int dayOfMonth,
            int categoryId,
            long amountYen,
            LedgerType type,
            LedgerAccount account,
            String memo,
            boolean enabled,
            String lastAppliedYm
    ) { }

    public record ImportResult(int successCount, int failureCount, List<String> errors) { }
}
