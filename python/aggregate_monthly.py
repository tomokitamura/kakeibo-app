#!/usr/bin/env python3
"""
家計簿 DB（SQLite）を pandas で読み、月次の収支サマリを表示する例。
依存: pip install pandas

DB パスは Java アプリと同じ既定:
  ~/Documents/家計簿/kakeibo-app/data/kakeibo.db
"""

from __future__ import annotations

import argparse
import sqlite3
from pathlib import Path

import pandas as pd


def default_db_path() -> Path:
    home = Path.home()
    return home / "Documents" / "家計簿" / "kakeibo-app" / "data" / "kakeibo.db"


def load_ledger(conn: sqlite3.Connection) -> pd.DataFrame:
    sql = """
    SELECT
        e.id,
        e.occurred_on,
        c.name AS category_name,
        e.amount_yen,
        e.type,
        e.memo
    FROM ledger_entry e
    JOIN category c ON c.id = e.category_id
    """
    return pd.read_sql_query(sql, conn, parse_dates=["occurred_on"])


def main() -> None:
    p = argparse.ArgumentParser(description="家計簿 SQLite を月次集計する例")
    p.add_argument(
        "--db",
        type=Path,
        default=default_db_path(),
        help="kakeibo.db のパス",
    )
    args = p.parse_args()
    if not args.db.is_file():
        raise SystemExit(f"DB が見つかりません: {args.db}\n先に Java アプリを一度起動してください。")

    conn = sqlite3.connect(args.db)
    try:
        df = load_ledger(conn)
    finally:
        conn.close()

    if df.empty:
        print("取引データがありません。")
        return

    df["year_month"] = df["occurred_on"].dt.to_period("M")
    pivot = df.pivot_table(
        index="year_month",
        columns="type",
        values="amount_yen",
        aggfunc="sum",
        fill_value=0,
    )
    for col in ("EXPENSE", "INCOME"):
        if col not in pivot.columns:
            pivot[col] = 0
    pivot["balance"] = pivot["INCOME"] - pivot["EXPENSE"]
    print(pivot.sort_index().to_string())
    print()
    print("カテゴリ別（直近月）:")
    last = df["year_month"].max()
    sub = df[df["year_month"] == last]
    by_cat = (
        sub[sub["type"] == "EXPENSE"]
        .groupby("category_name", as_index=False)["amount_yen"]
        .sum()
        .sort_values("amount_yen", ascending=False)
    )
    print(by_cat.to_string(index=False))


if __name__ == "__main__":
    main()
