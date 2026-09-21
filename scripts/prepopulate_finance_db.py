#!/usr/bin/env python3
"""
Converts bot SQLAlchemy SQLite (TEXT created_at) to a Room-compatible finance.db
for bundling under app/src/main/assets/database/finance.db.
"""
from __future__ import annotations

import os
import sqlite3
import sys
from datetime import datetime, timezone

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
DEFAULT_SRC = os.path.expanduser("~/demo/finance.db")
DST_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "database")
DST = os.path.join(DST_DIR, "finance.db")


def parse_dt_ms(value) -> int:
    if value is None:
        return 0
    if isinstance(value, (int, float)):
        return int(value)
    s = str(value).strip()
    if not s:
        return 0
    for fmt in ("%Y-%m-%d %H:%M:%S.%f", "%Y-%m-%d %H:%M:%S"):
        try:
            dt = datetime.strptime(s, fmt).replace(tzinfo=timezone.utc)
            return int(dt.timestamp() * 1000)
        except ValueError:
            continue
    raise ValueError(f"Unrecognized datetime: {value!r}")


def main() -> int:
    src_path = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_SRC
    if not os.path.isfile(src_path):
        print(f"Source DB not found: {src_path}", file=sys.stderr)
        return 1

    os.makedirs(DST_DIR, exist_ok=True)
    if os.path.exists(DST):
        os.remove(DST)

    src = sqlite3.connect(src_path)
    src.row_factory = sqlite3.Row
    dst = sqlite3.connect(DST)

    d = dst.cursor()
    d.executescript(
        """
        PRAGMA foreign_keys=OFF;

        CREATE TABLE users (
            id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
            tg_id INTEGER,
            created_at INTEGER NOT NULL,
            monthly_report_enabled INTEGER NOT NULL DEFAULT 0
        );
        CREATE UNIQUE INDEX index_users_tg_id ON users(tg_id);

        CREATE TABLE tags (
            id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL,
            user_id INTEGER NOT NULL,
            created_at INTEGER NOT NULL,
            FOREIGN KEY(user_id) REFERENCES users(id) ON UPDATE NO ACTION ON DELETE CASCADE
        );
        CREATE INDEX index_tags_user_id ON tags(user_id);
        CREATE UNIQUE INDEX index_tags_user_id_name ON tags(user_id, name);

        CREATE TABLE categories (
            id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
            user_id INTEGER NOT NULL,
            kind TEXT NOT NULL,
            name TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            FOREIGN KEY(user_id) REFERENCES users(id) ON UPDATE NO ACTION ON DELETE CASCADE
        );
        CREATE INDEX index_categories_user_id ON categories(user_id);
        CREATE UNIQUE INDEX index_categories_user_id_kind_name ON categories(user_id, kind, name);

        CREATE TABLE transactions (
            id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
            user_id INTEGER NOT NULL,
            tag_id INTEGER,
            amount REAL NOT NULL,
            type TEXT NOT NULL,
            category TEXT,
            description TEXT,
            created_at INTEGER NOT NULL,
            FOREIGN KEY(user_id) REFERENCES users(id) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(tag_id) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE SET NULL
        );
        CREATE INDEX index_transactions_user_id ON transactions(user_id);
        CREATE INDEX index_transactions_tag_id ON transactions(tag_id);
        CREATE INDEX index_transactions_user_id_created_at ON transactions(user_id, created_at);

        PRAGMA foreign_keys=ON;
        """
    )

    for row in src.execute("SELECT id, tg_id, created_at, monthly_report_enabled FROM users"):
        d.execute(
            "INSERT INTO users(id, tg_id, created_at, monthly_report_enabled) VALUES (?,?,?,?)",
            (
                row["id"],
                row["tg_id"],
                parse_dt_ms(row["created_at"]),
                int(row["monthly_report_enabled"] or 0),
            ),
        )

    for row in src.execute("SELECT id, name, user_id, created_at FROM tags"):
        d.execute(
            "INSERT INTO tags(id, name, user_id, created_at) VALUES (?,?,?,?)",
            (row["id"], row["name"], row["user_id"], parse_dt_ms(row["created_at"])),
        )

    for row in src.execute("SELECT id, user_id, kind, name, created_at FROM categories"):
        d.execute(
            "INSERT INTO categories(id, user_id, kind, name, created_at) VALUES (?,?,?,?,?)",
            (
                row["id"],
                row["user_id"],
                row["kind"],
                row["name"],
                parse_dt_ms(row["created_at"]),
            ),
        )

    for row in src.execute(
        "SELECT id, user_id, tag_id, amount, type, category, description, created_at FROM transactions"
    ):
        uid = row["user_id"]
        if uid is None:
            continue
        d.execute(
            "INSERT INTO transactions(id, user_id, tag_id, amount, type, category, description, created_at) "
            "VALUES (?,?,?,?,?,?,?,?)",
            (
                row["id"],
                uid,
                row["tag_id"],
                float(row["amount"] or 0),
                row["type"],
                row["category"],
                row["description"],
                parse_dt_ms(row["created_at"]),
            ),
        )

    dst.commit()
    src.close()
    dst.close()
    print(f"Wrote {DST}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
