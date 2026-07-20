from __future__ import annotations

import sqlite3
from datetime import UTC, datetime
from pathlib import Path

from app.integration.models import AgentExecutionResultEvent


class IntegrationMessageRepository:
    def __init__(self, database_path: str | Path) -> None:
        self.database_path = Path(database_path).resolve()
        self.database_path.parent.mkdir(parents=True, exist_ok=True)

    def setup(self) -> None:
        with self._connect() as connection:
            connection.execute(
                """
                CREATE TABLE IF NOT EXISTS integration_results (
                    request_message_id TEXT PRIMARY KEY,
                    result_message_id TEXT NOT NULL UNIQUE,
                    result_json TEXT NOT NULL,
                    created_at TEXT NOT NULL
                )
                """
            )

    def find_result(
        self,
        request_message_id: str,
    ) -> AgentExecutionResultEvent | None:
        with self._connect() as connection:
            row = connection.execute(
                """
                SELECT result_json FROM integration_results
                WHERE request_message_id = ?
                """,
                (request_message_id,),
            ).fetchone()
        if row is None:
            return None
        return AgentExecutionResultEvent.model_validate_json(row["result_json"])

    def save_result(
        self,
        request_message_id: str,
        result: AgentExecutionResultEvent,
    ) -> AgentExecutionResultEvent:
        with self._connect() as connection:
            connection.execute(
                """
                INSERT OR IGNORE INTO integration_results (
                    request_message_id, result_message_id, result_json, created_at
                ) VALUES (?, ?, ?, ?)
                """,
                (
                    request_message_id,
                    result.message_id,
                    result.model_dump_json(by_alias=True),
                    datetime.now(UTC).isoformat(),
                ),
            )
        saved = self.find_result(request_message_id)
        if saved is None:  # pragma: no cover - defensive database invariant
            raise RuntimeError("Integration result was not persisted")
        return saved

    def _connect(self) -> sqlite3.Connection:
        connection = sqlite3.connect(self.database_path, timeout=30)
        connection.row_factory = sqlite3.Row
        connection.execute("PRAGMA journal_mode = WAL")
        return connection
