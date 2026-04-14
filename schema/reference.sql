-- Python / pandas から参照しやすいよう、論理名をコメントで残す。
-- 実際の DB はアプリ起動時に ~/Documents/家計簿/kakeibo-app/data/kakeibo.db に作成される。

-- category: カテゴリマスタ
--   id, name, sort_order

-- ledger_entry: 取引明細
--   occurred_on  TEXT  YYYY-MM-DD（pandas: parse_dates=['occurred_on']）
--   amount_yen    INTEGER  円（符号は type で意味づけ：支出は正の値で格納）
--   type          TEXT  'EXPENSE' | 'INCOME'

-- 例: pandas で直接 SQLite を読む
-- import pandas as pd
-- df = pd.read_sql_query(
--     "SELECT e.id, e.occurred_on, c.name AS category, e.amount_yen, e.type, e.memo "
--     "FROM ledger_entry e JOIN category c ON c.id = e.category_id",
--     sqlite3.connect(path),
--     parse_dates=["occurred_on"],
-- )
