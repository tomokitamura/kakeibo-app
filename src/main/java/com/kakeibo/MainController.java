package com.kakeibo;

import com.kakeibo.db.KakeiboDataSource;
import com.kakeibo.model.Category;
import com.kakeibo.model.LedgerAccount;
import com.kakeibo.model.LedgerEntry;
import com.kakeibo.model.LedgerType;
import com.kakeibo.service.LedgerService;
import com.kakeibo.service.LedgerService.AccountMonthRollup;
import com.kakeibo.service.LedgerService.CategoryExpenseRank;
import com.kakeibo.service.LedgerService.EntryFilter;
import com.kakeibo.service.LedgerService.RecurringRule;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.IOException;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainController {

    private static final NumberFormat JPY = NumberFormat.getNumberInstance(Locale.JAPAN);

    @FXML private ComboBox<YearMonthItem> monthCombo;
    @FXML private Label summaryIncome;
    @FXML private Label summaryExpense;
    @FXML private Label summaryBalance;

    @FXML private DatePicker datePicker;
    @FXML private ComboBox<Category> categoryCombo;
    @FXML private ComboBox<LedgerAccount> accountCombo;
    @FXML private ToggleButton toggleExpense;
    @FXML private ToggleButton toggleIncome;
    @FXML private TextField amountField;
    @FXML private TextField tagsField;
    @FXML private TextArea memoArea;
    @FXML private Button addButton;

    @FXML private DatePicker filterFromDate;
    @FXML private DatePicker filterToDate;
    @FXML private ComboBox<Category> filterCategoryCombo;
    @FXML private ComboBox<LedgerAccount> filterAccountCombo;
    @FXML private ComboBox<String> filterTypeCombo;
    @FXML private TextField filterMinAmount;
    @FXML private TextField filterMaxAmount;
    @FXML private TextField filterMemo;
    @FXML private TextField filterTag;
    @FXML private Button applyFilterButton;
    @FXML private Button resetFilterButton;

    @FXML private TableView<LedgerEntry> entryTable;
    @FXML private TableColumn<LedgerEntry, String> colDate;
    @FXML private TableColumn<LedgerEntry, String> colAccount;
    @FXML private TableColumn<LedgerEntry, String> colCategory;
    @FXML private TableColumn<LedgerEntry, String> colType;
    @FXML private TableColumn<LedgerEntry, String> colAmount;
    @FXML private TableColumn<LedgerEntry, String> colTags;
    @FXML private TableColumn<LedgerEntry, String> colMemo;
    @FXML private Button deleteButton;

    @FXML private TableView<AccountMonthRollup> accountSummaryTable;
    @FXML private TableColumn<AccountMonthRollup, String> accColName;
    @FXML private TableColumn<AccountMonthRollup, String> accColIncome;
    @FXML private TableColumn<AccountMonthRollup, String> accColExpense;
    @FXML private TableColumn<AccountMonthRollup, String> accColNet;
    @FXML private ListView<String> topExpenseList;

    @FXML private TextField monthBudgetField;
    @FXML private Button saveMonthBudgetButton;
    @FXML private ComboBox<Category> budgetCategoryCombo;
    @FXML private TextField categoryBudgetField;
    @FXML private Button saveCategoryBudgetButton;
    @FXML private ListView<String> budgetStatusList;
    @FXML private ListView<String> budgetAlertList;

    @FXML private TextField recurringTitleField;
    @FXML private ComboBox<Category> recurringCategoryCombo;
    @FXML private ComboBox<LedgerAccount> recurringAccountCombo;
    @FXML private ComboBox<String> recurringTypeCombo;
    @FXML private Spinner<Integer> recurringDaySpinner;
    @FXML private TextField recurringAmountField;
    @FXML private TextField recurringMemoField;
    @FXML private Button addRecurringButton;
    @FXML private Button applyRecurringButton;
    @FXML private ListView<String> recurringList;

    @FXML private LineChart<String, Number> lineIncomeExpenseChart;
    @FXML private PieChart categoryPieChart;
    @FXML private BarChart<String, Number> accountBarChart;

    @FXML private MenuItem menuExportCsv;
    @FXML private MenuItem menuImportCsv;
    @FXML private MenuItem menuImportExcelLike;
    @FXML private MenuItem menuApplyRecurring;
    @FXML private MenuItem menuRefresh;

    private Path databasePath;
    private LedgerService service;

    public void setDatabasePath(Path databasePath) {
        this.databasePath = databasePath;
    }

    public void initializeAfterInject() {
        try {
            this.service = new LedgerService(new KakeiboDataSource(databasePath));
        } catch (Exception e) {
            showError("データベースを開けませんでした", e.getMessage());
            throw new RuntimeException(e);
        }

        setupControls();
        setupTables();
        setupActions();
        fillMonthCombo();
        refreshAll();
    }

    private void setupControls() {
        ToggleGroup group = new ToggleGroup();
        toggleExpense.setToggleGroup(group);
        toggleIncome.setToggleGroup(group);
        toggleExpense.setSelected(true);

        datePicker.setValue(LocalDate.now());
        amountField.setText("1000");

        var cats = FXCollections.observableArrayList(service.categories());
        categoryCombo.setItems(cats);
        budgetCategoryCombo.setItems(cats);
        recurringCategoryCombo.setItems(cats);
        filterCategoryCombo.setItems(FXCollections.observableArrayList(cats));
        filterCategoryCombo.getItems().add(0, new Category(-1, "(すべて)", -1));

        if (!cats.isEmpty()) {
            categoryCombo.getSelectionModel().selectFirst();
            budgetCategoryCombo.getSelectionModel().selectFirst();
            recurringCategoryCombo.getSelectionModel().selectFirst();
        }
        filterCategoryCombo.getSelectionModel().selectFirst();

        var accounts = FXCollections.observableArrayList(LedgerAccount.values());
        accountCombo.setItems(accounts);
        recurringAccountCombo.setItems(FXCollections.observableArrayList(accounts));
        filterAccountCombo.setItems(FXCollections.observableArrayList(accounts));
        filterAccountCombo.getItems().add(0, null);

        StringConverter<LedgerAccount> accountLabel = new StringConverter<>() {
            @Override public String toString(LedgerAccount object) { return object == null ? "(すべて)" : object.displayJa(); }
            @Override public LedgerAccount fromString(String string) { return null; }
        };
        accountCombo.setConverter(accountLabel);
        recurringAccountCombo.setConverter(accountLabel);
        filterAccountCombo.setConverter(accountLabel);

        accountCombo.getSelectionModel().select(LedgerAccount.defaultForNewEntry());
        recurringAccountCombo.getSelectionModel().select(LedgerAccount.defaultForNewEntry());
        filterAccountCombo.getSelectionModel().selectFirst();

        filterTypeCombo.setItems(FXCollections.observableArrayList("(すべて)", "EXPENSE", "INCOME"));
        filterTypeCombo.getSelectionModel().selectFirst();
        recurringTypeCombo.setItems(FXCollections.observableArrayList("EXPENSE", "INCOME"));
        recurringTypeCombo.getSelectionModel().selectFirst();

        recurringDaySpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 28, 25));
    }

    private void setupTables() {
        colDate.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().occurredOn().toString()));
        colAccount.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().account().displayJa()));
        colCategory.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().categoryName()));
        colType.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().type().displayJa()));
        colAmount.setCellValueFactory(c -> new SimpleStringProperty(JPY.format(c.getValue().amountYen()) + " 円"));
        colTags.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().tags()));
        colMemo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().memo()));
        entryTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        accColName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().account().displayJa()));
        accColIncome.setCellValueFactory(c -> new SimpleStringProperty(JPY.format(c.getValue().incomeYen()) + " 円"));
        accColExpense.setCellValueFactory(c -> new SimpleStringProperty(JPY.format(c.getValue().expenseYen()) + " 円"));
        accColNet.setCellValueFactory(c -> new SimpleStringProperty(JPY.format(c.getValue().netYen()) + " 円"));
        accountSummaryTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private void setupActions() {
        monthCombo.setOnAction(e -> refreshAll());
        addButton.setOnAction(e -> onAddEntry());
        deleteButton.setOnAction(e -> onDelete());
        applyFilterButton.setOnAction(e -> applyFilter());
        resetFilterButton.setOnAction(e -> resetFilter());

        saveMonthBudgetButton.setOnAction(e -> saveMonthBudget());
        saveCategoryBudgetButton.setOnAction(e -> saveCategoryBudget());

        addRecurringButton.setOnAction(e -> addRecurring());
        applyRecurringButton.setOnAction(e -> applyRecurringNow());

        menuExportCsv.setOnAction(e -> onExportCsv());
        menuImportCsv.setOnAction(e -> onImport(false));
        menuImportExcelLike.setOnAction(e -> onImport(true));
        menuApplyRecurring.setOnAction(e -> applyRecurringNow());
        menuRefresh.setOnAction(e -> refreshAll());

        entryTable.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> deleteButton.setDisable(b == null));
    }

    private void fillMonthCombo() {
        YearMonth now = YearMonth.now();
        var items = FXCollections.<YearMonthItem>observableArrayList();
        for (int i = 24; i >= 0; i--) items.add(new YearMonthItem(now.minusMonths(i)));
        for (int i = 1; i <= 12; i++) items.add(new YearMonthItem(now.plusMonths(i)));
        monthCombo.setItems(items);
        monthCombo.getSelectionModel().select(items.stream().filter(i -> i.ym().equals(now)).findFirst().orElse(items.getLast()));
    }

    private YearMonth selectedMonth() {
        var s = monthCombo.getSelectionModel().getSelectedItem();
        return s == null ? YearMonth.now() : s.ym();
    }

    private void refreshAll() {
        YearMonth ym = selectedMonth();
        var monthEntries = service.entriesForMonth(ym);
        entryTable.setItems(FXCollections.observableArrayList(monthEntries));
        accountSummaryTable.setItems(FXCollections.observableArrayList(service.summarizeByAccount(ym)));
        topExpenseList.setItems(FXCollections.observableArrayList(formatTopExpenseRows(ym)));

        var s = service.summarize(ym);
        summaryIncome.setText(JPY.format(s.incomeYen()) + " 円");
        summaryExpense.setText(JPY.format(s.expenseYen()) + " 円");
        summaryBalance.setText(JPY.format(s.balanceYen()) + " 円");

        refreshBudgetPanel(ym, monthEntries);
        refreshRecurringPanel();
        refreshCharts(ym);
    }

    private void refreshBudgetPanel(YearMonth ym, List<LedgerEntry> monthEntries) {
        monthBudgetField.setText(service.monthBudget(ym).map(String::valueOf).orElse(""));
        Map<Integer, Long> categoryBudget = service.categoryBudgets(ym);
        var rows = new ArrayList<String>();
        var byCat = new java.util.HashMap<Integer, Long>();
        for (var e : monthEntries) if (e.type() == LedgerType.EXPENSE) byCat.merge(e.categoryId(), e.amountYen(), Long::sum);
        for (Category c : service.categories()) {
            long used = byCat.getOrDefault(c.id(), 0L);
            Long b = categoryBudget.get(c.id());
            rows.add(c.name() + " : " + JPY.format(used) + " / " + (b == null ? "-" : JPY.format(b)) + " 円");
        }
        budgetStatusList.setItems(FXCollections.observableArrayList(rows));

        var alerts = service.budgetAlerts(ym).stream()
                .map(a -> "⚠ " + a.targetName() + " が " + JPY.format(a.overYen()) + " 円超過")
                .toList();
        budgetAlertList.setItems(FXCollections.observableArrayList(alerts.isEmpty() ? List.of("超過アラートはありません") : alerts));
    }

    private void refreshRecurringPanel() {
        var cats = service.categories().stream().collect(java.util.stream.Collectors.toMap(Category::id, Category::name));
        var rows = service.recurringRules().stream()
                .map(r -> (r.enabled() ? "[ON] " : "[OFF] ") + r.title() + " / 毎月" + r.dayOfMonth() + "日 / "
                        + cats.getOrDefault(r.categoryId(), "?") + " / " + r.type() + " / "
                        + r.account().displayJa() + " / " + JPY.format(r.amountYen()) + "円")
                .toList();
        recurringList.setItems(FXCollections.observableArrayList(rows));
    }

    private void refreshCharts(YearMonth ym) {
        lineIncomeExpenseChart.getData().clear();
        XYChart.Series<String, Number> income = new XYChart.Series<>();
        income.setName("収入");
        XYChart.Series<String, Number> expense = new XYChart.Series<>();
        expense.setName("支出");
        XYChart.Series<String, Number> balance = new XYChart.Series<>();
        balance.setName("収支");
        for (int i = 11; i >= 0; i--) {
            YearMonth m = ym.minusMonths(i);
            var s = service.summarize(m);
            String x = m.getMonthValue() + "月";
            income.getData().add(new XYChart.Data<>(x, s.incomeYen()));
            expense.getData().add(new XYChart.Data<>(x, s.expenseYen()));
            balance.getData().add(new XYChart.Data<>(x, s.balanceYen()));
        }
        lineIncomeExpenseChart.getData().add(income);
        lineIncomeExpenseChart.getData().add(expense);
        lineIncomeExpenseChart.getData().add(balance);

        categoryPieChart.getData().clear();
        for (var r : service.topExpenseCategories(ym, 8)) {
            categoryPieChart.getData().add(new PieChart.Data(r.categoryName(), r.expenseYen()));
        }

        accountBarChart.getData().clear();
        XYChart.Series<String, Number> acc = new XYChart.Series<>();
        acc.setName("口座別収支");
        for (var a : service.summarizeByAccount(ym)) {
            acc.getData().add(new XYChart.Data<>(a.account().displayJa(), a.netYen()));
        }
        accountBarChart.getData().add(acc);
    }

    private List<String> formatTopExpenseRows(YearMonth ym) {
        var ranks = service.topExpenseCategories(ym, 5);
        if (ranks.isEmpty()) return List.of("この月の支出データはまだありません");
        var out = new ArrayList<String>();
        for (int i = 0; i < ranks.size(); i++) {
            CategoryExpenseRank r = ranks.get(i);
            out.add((i + 1) + ". " + r.categoryName() + "  " + JPY.format(r.expenseYen()) + " 円");
        }
        return out;
    }

    private void onAddEntry() {
        try {
            LocalDate date = datePicker.getValue();
            Category cat = categoryCombo.getSelectionModel().getSelectedItem();
            LedgerAccount account = accountCombo.getSelectionModel().getSelectedItem();
            LedgerType type = toggleIncome.isSelected() ? LedgerType.INCOME : LedgerType.EXPENSE;
            long amount = Long.parseLong(amountField.getText().trim());
            service.addEntry(date, cat.id(), amount, type, account, memoArea.getText(), tagsField.getText());
            memoArea.clear();
            tagsField.clear();
            refreshAll();
        } catch (Exception ex) {
            showError("追加に失敗", ex.getMessage());
        }
    }

    private void onDelete() {
        LedgerEntry sel = entryTable.getSelectionModel().getSelectedItem();
        if (sel == null) return;
        service.deleteEntry(sel.id());
        refreshAll();
    }

    private void applyFilter() {
        try {
            Integer categoryId = null;
            Category c = filterCategoryCombo.getSelectionModel().getSelectedItem();
            if (c != null && c.id() != -1) categoryId = c.id();

            LedgerType type = null;
            if ("EXPENSE".equals(filterTypeCombo.getValue())) type = LedgerType.EXPENSE;
            if ("INCOME".equals(filterTypeCombo.getValue())) type = LedgerType.INCOME;

            EntryFilter filter = new EntryFilter(
                    filterFromDate.getValue(),
                    filterToDate.getValue(),
                    categoryId,
                    filterAccountCombo.getSelectionModel().getSelectedItem(),
                    type,
                    parseNullableLong(filterMinAmount.getText()),
                    parseNullableLong(filterMaxAmount.getText()),
                    filterMemo.getText(),
                    filterTag.getText()
            );
            entryTable.setItems(FXCollections.observableArrayList(service.searchEntries(filter)));
        } catch (Exception ex) {
            showError("検索エラー", ex.getMessage());
        }
    }

    private void resetFilter() {
        filterFromDate.setValue(null);
        filterToDate.setValue(null);
        filterCategoryCombo.getSelectionModel().selectFirst();
        filterAccountCombo.getSelectionModel().selectFirst();
        filterTypeCombo.getSelectionModel().selectFirst();
        filterMinAmount.clear();
        filterMaxAmount.clear();
        filterMemo.clear();
        filterTag.clear();
        refreshAll();
    }

    private void saveMonthBudget() {
        try {
            service.setMonthBudget(selectedMonth(), Long.parseLong(monthBudgetField.getText().trim()));
            refreshAll();
        } catch (Exception ex) {
            showError("予算保存エラー", ex.getMessage());
        }
    }

    private void saveCategoryBudget() {
        try {
            Category c = budgetCategoryCombo.getSelectionModel().getSelectedItem();
            service.setCategoryBudget(selectedMonth(), c.id(), Long.parseLong(categoryBudgetField.getText().trim()));
            refreshAll();
        } catch (Exception ex) {
            showError("カテゴリ予算保存エラー", ex.getMessage());
        }
    }

    private void addRecurring() {
        try {
            RecurringRule r = new RecurringRule(
                    0,
                    recurringTitleField.getText(),
                    recurringDaySpinner.getValue(),
                    recurringCategoryCombo.getSelectionModel().getSelectedItem().id(),
                    Long.parseLong(recurringAmountField.getText().trim()),
                    "INCOME".equals(recurringTypeCombo.getValue()) ? LedgerType.INCOME : LedgerType.EXPENSE,
                    recurringAccountCombo.getSelectionModel().getSelectedItem(),
                    recurringMemoField.getText(),
                    true,
                    null
            );
            service.addRecurringRule(r);
            recurringTitleField.clear();
            recurringAmountField.clear();
            recurringMemoField.clear();
            refreshRecurringPanel();
        } catch (Exception ex) {
            showError("定期取引追加エラー", ex.getMessage());
        }
    }

    private void applyRecurringNow() {
        try {
            int n = service.applyRecurringForMonth(selectedMonth());
            showInfo("定期取引", n + " 件を反映しました");
            refreshAll();
        } catch (Exception ex) {
            showError("定期取引反映エラー", ex.getMessage());
        }
    }

    private void onExportCsv() {
        Window w = entryTable.getScene().getWindow();
        var chooser = new FileChooser();
        chooser.setTitle("CSV を保存");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        chooser.setInitialFileName("kakeibo_" + selectedMonth() + ".csv");
        Path initial = DatabasePaths.dataDirectory().resolve("exports");
        try { java.nio.file.Files.createDirectories(initial); } catch (IOException ignored) {}
        chooser.setInitialDirectory(initial.toFile());
        var file = chooser.showSaveDialog(w);
        if (file == null) return;
        service.exportCsvForMonth(selectedMonth(), file.toPath());
        showInfo("書き出し完了", file.toPath().toString());
    }

    private void onImport(boolean excelLikeTsv) {
        Window w = entryTable.getScene().getWindow();
        var chooser = new FileChooser();
        chooser.setTitle(excelLikeTsv ? "Excel互換TSVを取り込み" : "CSVを取り込み");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(excelLikeTsv ? "TSV" : "CSV", excelLikeTsv ? "*.tsv" : "*.csv"));
        var file = chooser.showOpenDialog(w);
        if (file == null) return;
        var result = service.importDelimited(file.toPath(), excelLikeTsv);
        showInfo("取込結果", "成功: " + result.successCount() + " 件 / 失敗: " + result.failureCount() + " 件");
        refreshAll();
    }

    private static Long parseNullableLong(String s) {
        if (s == null || s.isBlank()) return null;
        return Long.parseLong(s.trim());
    }

    private void showError(String title, String msg) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle(title);
        a.setHeaderText(title);
        a.setContentText(msg);
        a.show();
    }

    private void showInfo(String title, String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle(title);
        a.setHeaderText(title);
        a.setContentText(msg);
        a.show();
    }

    public record YearMonthItem(YearMonth ym) {
        @Override public String toString() { return ym.getYear() + "年" + ym.getMonthValue() + "月"; }
    }
}
