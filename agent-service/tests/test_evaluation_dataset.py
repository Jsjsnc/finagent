from __future__ import annotations

from collections import Counter
from copy import deepcopy

import pytest
from pydantic import ValidationError

from app.evaluation.dataset import (
    ALLOWED_TOOL_NAMES,
    REQUIRED_SCENARIOS,
    EvaluationDataset,
    load_evaluation_dataset,
)
from app.tools.clean_data import TOOL_NAME as CLEAN_DATA
from app.tools.detect_rule_anomalies import TOOL_NAME as DETECT_RULE_ANOMALIES
from app.tools.generate_explanation import TOOL_NAME as GENERATE_EXPLANATION
from app.tools.generate_report import TOOL_NAME as GENERATE_REPORT
from app.tools.parse_excel import TOOL_NAME as PARSE_EXCEL
from app.tools.query_history import TOOL_NAME as QUERY_HISTORY
from app.tools.retrieve_policy import TOOL_NAME as RETRIEVE_POLICY
from app.tools.validate_schema import TOOL_NAME as VALIDATE_SCHEMA


def test_dataset_v1_has_fixed_identity_and_complete_scenario_coverage() -> None:
    dataset = load_evaluation_dataset()

    assert dataset.dataset_id == "finagent-expense-audit-eval-v1"
    assert dataset.version == "1.1.0"
    assert dataset.seed == 20260721
    assert dataset.synthetic is True
    assert len(dataset.cases) == 24
    assert Counter(case.scenario for case in dataset.cases) == {
        "normal_file": 3,
        "missing_fields": 3,
        "format_errors": 2,
        "duplicate_data": 3,
        "abnormal_amount": 3,
        "policy_conflict": 3,
        "tool_timeout": 2,
        "database_query_failure": 2,
        "high_risk_human_review": 3,
    }
    assert dataset.required_scenarios == list(REQUIRED_SCENARIOS)


def test_tool_paths_only_reference_real_agent_tools() -> None:
    dataset = load_evaluation_dataset()
    actual_tool_names = {
        PARSE_EXCEL,
        VALIDATE_SCHEMA,
        CLEAN_DATA,
        DETECT_RULE_ANOMALIES,
        QUERY_HISTORY,
        RETRIEVE_POLICY,
        GENERATE_EXPLANATION,
        GENERATE_REPORT,
    }

    assert ALLOWED_TOOL_NAMES == actual_tool_names
    for case in dataset.cases:
        path = dataset.resolve_tool_path(case)
        assert path
        assert set(path) <= actual_tool_names


def test_fault_cases_encode_retry_recovery_and_exhaustion() -> None:
    dataset = load_evaluation_dataset()
    fault_cases = [case for case in dataset.cases if case.fault_injection]

    assert {case.case_id for case in fault_cases} == {
        "TIMEOUT-001",
        "TIMEOUT-002",
        "DBFAIL-001",
        "DBFAIL-002",
    }
    for case in fault_cases:
        fault = case.fault_injection
        assert fault is not None
        attempts = dataset.resolve_tool_path(case).count(fault.tool_name)
        assert attempts == min(
            fault.failures_before_success + 1,
            dataset.policy.max_retries + 1,
        )
        assert (case.expected.final_status == "FAILED") == (
            fault.failures_before_success > dataset.policy.max_retries
        )


def test_all_identifiers_and_merchants_are_explicitly_synthetic() -> None:
    dataset = load_evaluation_dataset()

    for case in dataset.cases:
        inputs = [case.input]
        if case.human_step and case.human_step.replacement_input:
            inputs.append(case.human_step.replacement_input)
        for source in inputs:
            for row in source.rows:
                for field in ("expense_id", "employee_id", "invoice_number"):
                    value = getattr(row, field)
                    assert (
                        value is None
                        or value.startswith("EV-")
                        or (
                            field == "invoice_number"
                            and value in {"无", "无发票", "N/A", "NA", "NONE"}
                        )
                    )
                assert row.merchant is None or row.merchant.startswith("合成")


def test_contract_rejects_duplicate_case_ids() -> None:
    raw = load_evaluation_dataset().model_dump(mode="json", exclude_unset=True)
    broken = deepcopy(raw)
    broken["cases"][1]["case_id"] = broken["cases"][0]["case_id"]

    with pytest.raises(ValidationError, match="case_id values must be unique"):
        EvaluationDataset.model_validate(broken)


def test_contract_rejects_inconsistent_waiting_standard_answer() -> None:
    raw = load_evaluation_dataset().model_dump(mode="json", exclude_unset=True)
    broken = deepcopy(raw)
    missing_case = next(case for case in broken["cases"] if case["case_id"] == "MISSING-001")
    missing_case["expected"]["wait_reason"] = None

    with pytest.raises(ValidationError, match="WAITING_FOR_HUMAN requires wait_reason"):
        EvaluationDataset.model_validate(broken)
