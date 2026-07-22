from __future__ import annotations

from collections import Counter
from math import ceil
from statistics import median

from app.evaluation.models import CaseEvaluationResult, EvaluationMetrics


def calculate_metrics(
    cases: list[CaseEvaluationResult],
    *,
    fault_case_ids: set[str],
    recoverable_fault_case_ids: set[str],
) -> EvaluationMetrics:
    if not cases:
        raise ValueError("cannot calculate evaluation metrics without cases")

    total = len(cases)
    outcome_matches = sum(case.outcome_match for case in cases)
    full_passes = sum(case.case_passed for case in cases)
    tool_path_matches = sum(case.tool_path_match for case in cases)
    parameter_checks = sum(len(case.parameter_observations) for case in cases)
    correct_parameter_checks = sum(
        observation.correct
        for case in cases
        for observation in case.parameter_observations
    )

    true_positive = false_positive = false_negative = 0
    for case in cases:
        expected = Counter(case.expected_issues)
        actual = Counter(case.actual_issues)
        all_codes = set(expected) | set(actual)
        for code in all_codes:
            true_positive += min(expected[code], actual[code])
            false_positive += max(actual[code] - expected[code], 0)
            false_negative += max(expected[code] - actual[code], 0)
    precision = _ratio(true_positive, true_positive + false_positive)
    recall = _ratio(true_positive, true_positive + false_negative)
    f1 = _ratio(2 * precision * recall, precision + recall)
    issue_exact = sum(case.issues_match for case in cases)

    fault_cases = [case for case in cases if case.case_id in fault_case_ids]
    fault_outcome_matches = sum(case.outcome_match for case in fault_cases)
    recoverable = [
        case for case in cases if case.case_id in recoverable_fault_case_ids
    ]
    recovered = sum(
        case.actual_status != "FAILED" and case.outcome_match for case in recoverable
    )

    high_risk_true_positive = high_risk_false_positive = 0
    high_risk_false_negative = high_risk_true_negative = 0
    for case in cases:
        expected_high_risk = case.expected_human_reason in {
            "HIGH_RISK_REVIEW",
            "COMPLIANCE_REVIEW_REQUIRED",
        }
        actual_high_risk = case.initial_wait_reason in {
            "HIGH_RISK_REVIEW",
            "COMPLIANCE_REVIEW_REQUIRED",
        }
        if expected_high_risk and actual_high_risk:
            high_risk_true_positive += 1
        elif not expected_high_risk and actual_high_risk:
            high_risk_false_positive += 1
        elif expected_high_risk and not actual_high_risk:
            high_risk_false_negative += 1
        else:
            high_risk_true_negative += 1

    durations = sorted(case.duration_ms for case in cases)
    total_duration = sum(durations)
    billable_calls = sum(case.billable_model_calls for case in cases)
    narrative_calls = sum(case.non_billable_narrative_calls for case in cases)
    model_cost = sum(case.model_cost_cny for case in cases)
    providers = {case.provider for case in cases}
    models = {case.model for case in cases}
    provider = next(iter(providers)) if len(providers) == 1 else "mixed"
    model = next(iter(models)) if len(models) == 1 else "mixed"

    return EvaluationMetrics(
        total_cases=total,
        outcome_matches=outcome_matches,
        full_case_passes=full_passes,
        end_to_end_task_success_rate=_ratio(outcome_matches, total),
        full_case_pass_rate=_ratio(full_passes, total),
        tool_path_matches=tool_path_matches,
        tool_selection_accuracy=_ratio(tool_path_matches, total),
        parameter_checks=parameter_checks,
        correct_parameter_checks=correct_parameter_checks,
        tool_parameter_accuracy=_ratio(correct_parameter_checks, parameter_checks),
        anomaly_true_positive=true_positive,
        anomaly_false_positive=false_positive,
        anomaly_false_negative=false_negative,
        anomaly_precision=precision,
        anomaly_recall=recall,
        anomaly_f1=f1,
        anomaly_exact_match_cases=issue_exact,
        anomaly_exact_match_rate=_ratio(issue_exact, total),
        fault_cases=len(fault_cases),
        fault_outcome_matches=fault_outcome_matches,
        fault_outcome_accuracy=_ratio(fault_outcome_matches, len(fault_cases)),
        recoverable_fault_cases=len(recoverable),
        recovered_fault_cases=recovered,
        failure_recovery_rate=_ratio(recovered, len(recoverable)),
        high_risk_true_positive=high_risk_true_positive,
        high_risk_false_positive=high_risk_false_positive,
        high_risk_false_negative=high_risk_false_negative,
        high_risk_true_negative=high_risk_true_negative,
        high_risk_intervention_precision=_ratio(
            high_risk_true_positive,
            high_risk_true_positive + high_risk_false_positive,
        ),
        high_risk_intervention_recall=_ratio(
            high_risk_true_positive,
            high_risk_true_positive + high_risk_false_negative,
        ),
        high_risk_intervention_accuracy=_ratio(
            high_risk_true_positive + high_risk_true_negative,
            total,
        ),
        average_audit_time_ms=round(total_duration / total, 3),
        median_audit_time_ms=round(median(durations), 3),
        p95_audit_time_ms=round(durations[max(ceil(0.95 * total) - 1, 0)], 3),
        total_audit_time_ms=round(total_duration, 3),
        provider=provider,
        model=model,
        billable_model_calls=billable_calls,
        non_billable_narrative_calls=narrative_calls,
        model_cost_cny=round(model_cost, 6),
        cost_basis=(
            "mock provider; no external billable model API was called"
            if provider == "mock"
            else "provider-reported usage required"
        ),
    )


def _ratio(numerator: float, denominator: float) -> float:
    if denominator == 0:
        return 1.0
    return round(numerator / denominator, 6)
