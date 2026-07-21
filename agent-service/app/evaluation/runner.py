from __future__ import annotations

import gc
import json
from collections import Counter
from datetime import UTC, datetime
from decimal import Decimal
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
from time import perf_counter
from uuid import NAMESPACE_URL, uuid5

from app.evaluation.dataset import EvaluationCase, EvaluationDataset
from app.evaluation.executor import EvaluationToolExecutor, PreparedEvaluationInput
from app.evaluation.metrics import calculate_metrics
from app.evaluation.models import (
    CaseEvaluationResult,
    EvaluationReport,
    RawToolCall,
)
from app.evaluation.workbook_factory import build_evaluation_workbook
from app.llm.provider import MockNarrativeProvider
from app.services.agent_runs import AgentRunService
from app.tools.expense_schema import ExpenseAuditPolicy, ParseLimits

EVALUATION_ORGANIZATION_ID = 99001


class EvaluationRunner:
    def __init__(self, dataset: EvaluationDataset) -> None:
        self.dataset = dataset

    def run(self, case_ids: set[str] | None = None) -> EvaluationReport:
        selected = [
            case for case in self.dataset.cases if case_ids is None or case.case_id in case_ids
        ]
        if not selected:
            raise ValueError("evaluation selection contains no cases")
        unknown = (case_ids or set()) - {case.case_id for case in self.dataset.cases}
        if unknown:
            raise ValueError(f"unknown evaluation case ids: {sorted(unknown)}")

        started_at = datetime.now(UTC)
        evaluation_id = (
            f"{self.dataset.dataset_id}-mock-"
            f"{started_at.strftime('%Y%m%dT%H%M%SZ')}"
        )
        results = [
            self._run_case(case, index)
            for index, case in enumerate(selected, start=1)
        ]
        fault_case_ids = {
            case.case_id for case in selected if case.fault_injection is not None
        }
        recoverable_fault_case_ids = {
            case.case_id
            for case in selected
            if case.fault_injection is not None
            and case.fault_injection.failures_before_success
            <= self.dataset.policy.max_retries
        }
        metrics = calculate_metrics(
            results,
            fault_case_ids=fault_case_ids,
            recoverable_fault_case_ids=recoverable_fault_case_ids,
        )
        return EvaluationReport(
            evaluation_id=evaluation_id,
            dataset_id=self.dataset.dataset_id,
            dataset_version=self.dataset.version,
            dataset_seed=self.dataset.seed,
            started_at=started_at,
            finished_at=datetime.now(UTC),
            provider=metrics.provider,
            model=metrics.model,
            metrics=metrics,
            cases=results,
        )

    def _run_case(self, case: EvaluationCase, index: int) -> CaseEvaluationResult:
        prepared_inputs = self._prepare_inputs(case)
        audit_task_id = 100_000 + index
        executor = EvaluationToolExecutor(
            case=case,
            prepared_inputs=prepared_inputs,
            expected_organization_id=EVALUATION_ORGANIZATION_ID,
            expected_audit_task_id=audit_task_id,
            limits=ParseLimits(),
            policy=ExpenseAuditPolicy(
                high_amount_threshold=Decimal(str(self.dataset.policy.high_amount_threshold)),
                default_currency=self.dataset.policy.default_currency,
            ),
            history_query=lambda _organization, _task, _limit: [],
            narrative_provider=MockNarrativeProvider(),
        )
        run_id = str(
            uuid5(
                NAMESPACE_URL,
                f"finagent-evaluation:{self.dataset.dataset_id}:{self.dataset.version}:"
                f"{case.case_id}",
            )
        )
        started_at = datetime.now(UTC)
        timer = perf_counter()
        runner_error: str | None = None

        with TemporaryDirectory(
            prefix=f"finagent-eval-{case.case_id.lower()}-",
            ignore_cleanup_errors=True,
        ) as temp:
            service = AgentRunService(
                storage_root=Path(temp) / "storage",
                checkpoint_db=Path(temp) / "checkpoints.sqlite3",
                max_retries=self.dataset.policy.max_retries,
                tools=executor,
            )
            try:
                initial_source = prepared_inputs[case.input.file_name]
                initial = service.create_run(
                    initial_source.content,
                    initial_source.source.file_name,
                    sheet_name=initial_source.source.sheet_name,
                    external_run_id=run_id,
                    audit_task_id=audit_task_id,
                    organization_id=EVALUATION_ORGANIZATION_ID,
                )
                final = initial
                if case.human_step and case.human_step.action:
                    replacement = (
                        prepared_inputs.get(case.human_step.replacement_input.file_name)
                        if case.human_step.replacement_input
                        else None
                    )
                    final = service.resume_run(
                        run_id,
                        action=case.human_step.action,
                        reviewer="finagent-evaluation-runner",
                        comment=case.human_step.comment,
                        replacement_content=replacement.content if replacement else None,
                        replacement_file_name=(
                            replacement.source.file_name if replacement else None
                        ),
                        sheet_name=replacement.source.sheet_name if replacement else None,
                    )
            except Exception as exception:  # noqa: BLE001 - preserve evaluator failure
                runner_error = f"{exception.__class__.__name__}: {exception}"
                final = service.get_run(run_id)
                initial = final

            calls = service.list_tool_calls(run_id).items
            raw_calls = [
                RawToolCall(
                    sequence=call.sequence,
                    tool_name=call.tool_name,
                    attempt=call.attempt,
                    status=call.status,
                    duration_ms=call.duration_ms,
                    input_ref=call.input_ref,
                    output_ref=call.output_ref,
                    error_code=call.error.code if call.error else None,
                    output=(
                        service.artifacts.read_json(call.output_ref)
                        if call.output_ref
                        else None
                    ),
                )
                for call in calls
            ]
            actual_issues = self._collect_business_issues(raw_calls)
            actual_report = "generate_report" in final.artifacts
            service.close()
            del service
            gc.collect()

        finished_at = datetime.now(UTC)
        expected_path = list(self.dataset.resolve_tool_path(case))
        actual_path = [call.tool_name for call in raw_calls]
        observations = executor.parameter_observations
        parameters_match = (
            len(observations) == len(raw_calls)
            and all(observation.correct for observation in observations)
            and all(
                observation.tool_name == call.tool_name
                and observation.attempt == call.attempt
                for observation, call in zip(observations, raw_calls, strict=True)
            )
        )
        expected_issues = {
            issue.code: issue.count for issue in case.expected.issues
        }
        issues_match = expected_issues == actual_issues
        outcome_match = all(
            (
                final.status == case.expected.final_status,
                final.stage == case.expected.stage,
                final.risk_level == case.expected.risk_level,
                final.audit_passed == case.expected.audit_passed,
                final.wait_reason == case.expected.wait_reason,
                (final.error.code if final.error else None) == case.expected.error_code,
                actual_report == case.expected.report_expected,
                runner_error is None,
            )
        )
        tool_path_match = actual_path == expected_path
        case_passed = outcome_match and tool_path_match and issues_match and parameters_match
        narrative_calls = sum(
            tool in {"generate_explanation", "generate_report"} for tool in actual_path
        )

        return CaseEvaluationResult(
            case_id=case.case_id,
            scenario=case.scenario,
            run_id=run_id,
            started_at=started_at,
            finished_at=finished_at,
            duration_ms=round((perf_counter() - timer) * 1000, 3),
            tool_duration_ms=round(sum(call.duration_ms for call in raw_calls), 3),
            expected_status=case.expected.final_status,
            actual_status=final.status,
            expected_stage=case.expected.stage,
            actual_stage=final.stage,
            expected_risk_level=case.expected.risk_level,
            actual_risk_level=final.risk_level,
            expected_audit_passed=case.expected.audit_passed,
            actual_audit_passed=final.audit_passed,
            expected_wait_reason=case.expected.wait_reason,
            actual_wait_reason=final.wait_reason,
            expected_error_code=case.expected.error_code,
            actual_error_code=final.error.code if final.error else None,
            expected_report=case.expected.report_expected,
            actual_report=actual_report,
            expected_tool_path=expected_path,
            actual_tool_path=actual_path,
            expected_issues=expected_issues,
            actual_issues=actual_issues,
            expected_human_reason=case.human_step.reason if case.human_step else None,
            expected_human_action=case.human_step.action if case.human_step else None,
            initial_status=initial.status,
            initial_wait_reason=initial.wait_reason,
            outcome_match=outcome_match,
            tool_path_match=tool_path_match,
            issues_match=issues_match,
            parameters_match=parameters_match,
            case_passed=case_passed,
            runner_error=runner_error,
            provider=executor.narrative_provider.name,
            model=executor.narrative_provider.model,
            billable_model_calls=0,
            non_billable_narrative_calls=narrative_calls,
            model_cost_cny=0,
            parameter_observations=observations,
            tool_calls=raw_calls,
        )

    def _prepare_inputs(
        self,
        case: EvaluationCase,
    ) -> dict[str, PreparedEvaluationInput]:
        sources = [case.input]
        if case.human_step and case.human_step.replacement_input:
            sources.append(case.human_step.replacement_input)
        return {
            source.file_name: PreparedEvaluationInput(
                source=source,
                content=build_evaluation_workbook(self.dataset, source),
            )
            for source in sources
        }

    @staticmethod
    def _collect_business_issues(calls: list[RawToolCall]) -> dict[str, int]:
        counts: Counter[str] = Counter()
        for call in calls:
            for issue in (call.output or {}).get("issues", []):
                counts[str(issue["code"])] += 1
        return dict(sorted(counts.items()))


def write_evaluation_outputs(report: EvaluationReport, output_dir: Path | str) -> Path:
    target = Path(output_dir)
    target.mkdir(parents=True, exist_ok=True)
    summary_path = target / "summary.json"
    cases_path = target / "cases.jsonl"
    tool_calls_path = target / "tool-calls.jsonl"
    parameter_path = target / "parameter-checks.jsonl"

    summary_payload = report.model_dump(
        mode="json",
        exclude={"cases"},
    )
    summary_payload["case_count"] = len(report.cases)
    summary_path.write_text(
        json.dumps(summary_payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    cases_path.write_text(
        "".join(
            json.dumps(
                case.model_dump(
                    mode="json",
                    exclude={"tool_calls", "parameter_observations"},
                ),
                ensure_ascii=False,
            )
            + "\n"
            for case in report.cases
        ),
        encoding="utf-8",
    )
    tool_calls_path.write_text(
        "".join(
            json.dumps(
                {"case_id": case.case_id, **call.model_dump(mode="json")},
                ensure_ascii=False,
            )
            + "\n"
            for case in report.cases
            for call in case.tool_calls
        ),
        encoding="utf-8",
    )
    parameter_path.write_text(
        "".join(
            json.dumps(
                {"case_id": case.case_id, **item.model_dump(mode="json")},
                ensure_ascii=False,
            )
            + "\n"
            for case in report.cases
            for item in case.parameter_observations
        ),
        encoding="utf-8",
    )
    manifest = {
        "schema_version": "1.0",
        "evaluation_id": report.evaluation_id,
        "dataset_id": report.dataset_id,
        "dataset_version": report.dataset_version,
        "files": {
            summary_path.name: _file_manifest(summary_path, records=1),
            cases_path.name: _file_manifest(cases_path, records=len(report.cases)),
            tool_calls_path.name: _file_manifest(
                tool_calls_path,
                records=sum(len(case.tool_calls) for case in report.cases),
            ),
            parameter_path.name: _file_manifest(
                parameter_path,
                records=sum(
                    len(case.parameter_observations) for case in report.cases
                ),
            ),
        },
    }
    (target / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    return summary_path


def _file_manifest(path: Path, *, records: int) -> dict[str, int | str]:
    content = path.read_bytes()
    return {
        "sha256": sha256(content).hexdigest(),
        "bytes": len(content),
        "records": records,
    }
