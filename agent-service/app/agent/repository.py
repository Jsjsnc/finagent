from __future__ import annotations

import sqlite3
from datetime import UTC, datetime
from pathlib import Path
from typing import Any


def utc_now() -> str:
    return datetime.now(UTC).isoformat()


class AgentRunRepository:
    """Query-oriented metadata beside LangGraph's checkpoint tables."""

    def __init__(self, database_path: str | Path) -> None:
        self.database_path = Path(database_path).resolve()
        self.database_path.parent.mkdir(parents=True, exist_ok=True)

    def setup(self) -> None:
        with self._connect() as connection:
            connection.executescript(
                """
                CREATE TABLE IF NOT EXISTS agent_runs (
                    run_id TEXT PRIMARY KEY,
                    thread_id TEXT NOT NULL UNIQUE,
                    status TEXT NOT NULL,
                    stage TEXT NOT NULL,
                    file_name TEXT NOT NULL,
                    file_sha256 TEXT NOT NULL,
                    file_ref TEXT NOT NULL,
                    sheet_name TEXT,
                    risk_level TEXT,
                    audit_passed INTEGER,
                    wait_reason TEXT,
                    error_code TEXT,
                    error_message TEXT,
                    error_retryable INTEGER,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    completed_at TEXT
                );

                CREATE TABLE IF NOT EXISTS agent_tool_calls (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    run_id TEXT NOT NULL,
                    sequence_no INTEGER NOT NULL,
                    tool_name TEXT NOT NULL,
                    attempt INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    duration_ms REAL NOT NULL,
                    input_ref TEXT NOT NULL,
                    output_ref TEXT,
                    error_code TEXT,
                    error_message TEXT,
                    error_retryable INTEGER,
                    started_at TEXT NOT NULL,
                    finished_at TEXT NOT NULL,
                    FOREIGN KEY (run_id) REFERENCES agent_runs(run_id),
                    UNIQUE (run_id, sequence_no)
                );

                CREATE INDEX IF NOT EXISTS idx_agent_tool_calls_run_id
                    ON agent_tool_calls(run_id, sequence_no);
                """
            )

    def create_run(self, values: dict[str, Any]) -> dict[str, Any]:
        now = utc_now()
        with self._connect() as connection:
            connection.execute(
                """
                INSERT INTO agent_runs (
                    run_id, thread_id, status, stage, file_name, file_sha256,
                    file_ref, sheet_name, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    values["run_id"],
                    values["thread_id"],
                    values["status"],
                    values["stage"],
                    values["file_name"],
                    values["file_sha256"],
                    values["file_ref"],
                    values.get("sheet_name"),
                    now,
                    now,
                ),
            )
        run = self.get_run(values["run_id"])
        if run is None:  # pragma: no cover - defensive database invariant
            raise RuntimeError("Created agent run could not be loaded")
        return run

    def sync_run(self, run_id: str, values: dict[str, Any]) -> None:
        error = values.get("last_error") or {}
        status = values.get("status", "RUNNING")
        completed_at = utc_now() if status in {"COMPLETED", "FAILED", "CANCELLED"} else None
        with self._connect() as connection:
            connection.execute(
                """
                UPDATE agent_runs
                SET status = ?, stage = ?, file_name = ?, file_sha256 = ?, file_ref = ?,
                    sheet_name = ?, risk_level = ?, audit_passed = ?, wait_reason = ?,
                    error_code = ?, error_message = ?, error_retryable = ?,
                    updated_at = ?, completed_at = COALESCE(completed_at, ?)
                WHERE run_id = ?
                """,
                (
                    status,
                    values.get("stage", "UPLOADED"),
                    values["file_name"],
                    values["file_sha256"],
                    values["file_ref"],
                    values.get("sheet_name"),
                    values.get("risk_level"),
                    self._optional_bool(values.get("audit_passed")),
                    values.get("wait_reason"),
                    error.get("code"),
                    error.get("message"),
                    self._optional_bool(error.get("retryable")),
                    utc_now(),
                    completed_at,
                    run_id,
                ),
            )

    def fail_run(self, run_id: str, code: str, message: str) -> None:
        now = utc_now()
        with self._connect() as connection:
            connection.execute(
                """
                UPDATE agent_runs
                SET status = 'FAILED', error_code = ?, error_message = ?,
                    error_retryable = 0, updated_at = ?, completed_at = COALESCE(completed_at, ?)
                WHERE run_id = ?
                """,
                (code, message, now, now, run_id),
            )

    def get_run(self, run_id: str) -> dict[str, Any] | None:
        with self._connect() as connection:
            row = connection.execute(
                "SELECT * FROM agent_runs WHERE run_id = ?",
                (run_id,),
            ).fetchone()
        return dict(row) if row is not None else None

    def add_tool_call(
        self,
        *,
        run_id: str,
        tool_name: str,
        attempt: int,
        status: str,
        duration_ms: float,
        input_ref: str,
        output_ref: str | None,
        error: dict[str, Any] | None,
        started_at: str,
        finished_at: str,
    ) -> None:
        with self._connect() as connection:
            sequence = connection.execute(
                "SELECT COALESCE(MAX(sequence_no), 0) + 1 FROM agent_tool_calls WHERE run_id = ?",
                (run_id,),
            ).fetchone()[0]
            connection.execute(
                """
                INSERT INTO agent_tool_calls (
                    run_id, sequence_no, tool_name, attempt, status, duration_ms,
                    input_ref, output_ref, error_code, error_message, error_retryable,
                    started_at, finished_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    run_id,
                    sequence,
                    tool_name,
                    attempt,
                    status,
                    duration_ms,
                    input_ref,
                    output_ref,
                    (error or {}).get("code"),
                    (error or {}).get("message"),
                    self._optional_bool((error or {}).get("retryable")),
                    started_at,
                    finished_at,
                ),
            )

    def list_tool_calls(self, run_id: str) -> list[dict[str, Any]]:
        with self._connect() as connection:
            rows = connection.execute(
                """
                SELECT * FROM agent_tool_calls
                WHERE run_id = ? ORDER BY sequence_no
                """,
                (run_id,),
            ).fetchall()
        return [dict(row) for row in rows]

    def close(self) -> None:
        """Connections are short lived; method keeps the service lifecycle explicit."""

    def _connect(self) -> sqlite3.Connection:
        connection = sqlite3.connect(self.database_path, timeout=30)
        connection.row_factory = sqlite3.Row
        connection.execute("PRAGMA foreign_keys = ON")
        connection.execute("PRAGMA journal_mode = WAL")
        return connection

    @staticmethod
    def _optional_bool(value: Any) -> int | None:
        if value is None:
            return None
        return int(bool(value))
