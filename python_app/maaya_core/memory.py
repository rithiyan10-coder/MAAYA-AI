"""Small, durable SQLite conversation memory for MAAYA."""
from __future__ import annotations
import os
import sqlite3
from threading import RLock


class ConversationMemory:
    def __init__(self, database_path: str):
        os.makedirs(os.path.dirname(database_path), exist_ok=True)
        self.database_path = database_path
        self._lock = RLock()
        with self._connect() as db:
            db.execute("""
                CREATE TABLE IF NOT EXISTS messages (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    role TEXT NOT NULL CHECK(role IN ('user', 'model')),
                    text TEXT NOT NULL,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
            """)
            db.execute("CREATE INDEX IF NOT EXISTS idx_messages_created ON messages(id DESC)")

    def _connect(self):
        db = sqlite3.connect(self.database_path, timeout=10)
        db.row_factory = sqlite3.Row
        return db

    def add(self, role: str, text: str) -> None:
        if role not in ("user", "model") or not text.strip():
            return
        with self._lock, self._connect() as db:
            db.execute("INSERT INTO messages(role, text) VALUES (?, ?)", (role, text.strip()))
            db.execute("""
                DELETE FROM messages
                WHERE id NOT IN (SELECT id FROM messages ORDER BY id DESC LIMIT 200)
            """)

    def recent(self, limit: int = 12) -> list[dict[str, str]]:
        limit = max(1, min(int(limit), 30))
        with self._lock, self._connect() as db:
            rows = db.execute(
                "SELECT role, text FROM messages ORDER BY id DESC LIMIT ?", (limit,)
            ).fetchall()
        rows = list(reversed(rows))
        return [{"role": row["role"], "text": row["text"]} for row in rows]

    def clear(self) -> None:
        with self._lock, self._connect() as db:
            db.execute("DELETE FROM messages")
