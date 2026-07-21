from __future__ import annotations

import json
from hashlib import sha256
from pathlib import Path

from app.evaluation.dataset import load_evaluation_dataset
from app.evaluation.runner import EvaluationRunner, write_evaluation_outputs
from app.evaluation.workbook_factory import build_evaluation_workbook
from app.tools.parse_excel import parse_excel


def test_workbook_factory_preserves_declared_missing_column() -> None:
    dataset = load_evaluation_dataset()
    case = next(case for case in dataset.cases if case.case_id == "MISSING-001")

    content = build_evaluation_workbook(dataset, case.input)
    result = parse_excel(content, case.input.file_name, sheet_name=case.input.sheet_name)

    assert result.success is True
    assert result.data is not None
    assert result.data.sheet_name == "费用明细"
    assert "invoice_number" not in result.data.columns
    assert result.data.rows[0].values["expense_id"] == "EV-M001"


def test_runner_executes_faults_human_actions_and_persists_raw_results(
    tmp_path: Path,
) -> None:
    dataset = load_evaluation_dataset()
    selected = {
        "NORMAL-001",
        "MISSING-001",
        "DUPLICATE-003",
        "TIMEOUT-001",
        "TIMEOUT-002",
        "DBFAIL-001",
        "HUMAN-003",
    }

    report = EvaluationRunner(dataset).run(selected)
    summary_path = write_evaluation_outputs(report, tmp_path / "results")

    assert report.metrics.total_cases == len(selected)
    assert report.metrics.end_to_end_task_success_rate == 1
    assert report.metrics.tool_selection_accuracy == 1
    assert report.metrics.tool_parameter_accuracy == 1
    assert report.metrics.anomaly_f1 == 1
    assert report.metrics.fault_cases == 3
    assert report.metrics.recoverable_fault_cases == 2
    assert report.metrics.failure_recovery_rate == 1
    assert report.metrics.billable_model_calls == 0
    assert report.metrics.model_cost_cny == 0
    assert all(case.case_passed for case in report.cases)

    timeout_recovered = next(
        case for case in report.cases if case.case_id == "TIMEOUT-001"
    )
    assert timeout_recovered.actual_tool_path[:3] == [
        "parse_excel",
        "parse_excel",
        "parse_excel",
    ]
    assert [call.status for call in timeout_recovered.tool_calls[:3]] == [
        "FAILED",
        "FAILED",
        "SUCCEEDED",
    ]
    replacement = next(case for case in report.cases if case.case_id == "HUMAN-003")
    assert replacement.initial_wait_reason == "DATA_CORRECTION_REQUIRED"
    assert replacement.actual_status == "COMPLETED"
    assert replacement.actual_tool_path.count("parse_excel") == 2

    manifest = json.loads((tmp_path / "results" / "manifest.json").read_text("utf-8"))
    assert summary_path.name == "summary.json"
    assert manifest["files"]["cases.jsonl"]["records"] == len(selected)
    assert manifest["files"]["tool-calls.jsonl"]["records"] == sum(
        len(case.tool_calls) for case in report.cases
    )
    assert manifest["files"]["parameter-checks.jsonl"]["records"] == sum(
        len(case.parameter_observations) for case in report.cases
    )
    for file_name, metadata in manifest["files"].items():
        content = (tmp_path / "results" / file_name).read_bytes()
        assert metadata["sha256"] == sha256(content).hexdigest()
        assert metadata["bytes"] == len(content)
