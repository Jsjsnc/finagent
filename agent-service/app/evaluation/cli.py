from __future__ import annotations

import argparse
import json
from pathlib import Path

from app.evaluation.dataset import default_dataset_path, load_evaluation_dataset
from app.evaluation.runner import EvaluationRunner, write_evaluation_outputs


def main() -> None:
    parser = argparse.ArgumentParser(description="Run the FinAgent evaluation dataset")
    parser.add_argument(
        "--dataset",
        type=Path,
        default=default_dataset_path(),
        help="Path to the machine-readable evaluation dataset",
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        help="Directory for summary.json and raw JSONL records",
    )
    parser.add_argument(
        "--case-id",
        action="append",
        dest="case_ids",
        help="Run one or more case IDs instead of the full dataset",
    )
    args = parser.parse_args()

    dataset = load_evaluation_dataset(args.dataset)
    report = EvaluationRunner(dataset).run(set(args.case_ids) if args.case_ids else None)
    output_dir = args.output_dir or (
        default_dataset_path().parents[2] / "outputs" / "evaluation" / report.evaluation_id
    )
    summary_path = write_evaluation_outputs(report, output_dir)
    print(
        json.dumps(
            {
                "evaluation_id": report.evaluation_id,
                "summary": str(summary_path.resolve()),
                "metrics": report.metrics.model_dump(mode="json"),
            },
            ensure_ascii=False,
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
