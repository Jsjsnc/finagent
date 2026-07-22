from __future__ import annotations

from dataclasses import dataclass
from decimal import Decimal

import httpx

from app.tools.expense_schema import ExpenseAuditPolicy


@dataclass(frozen=True)
class PolicySnapshot:
    policy_id: str
    title: str
    version_number: int
    content_markdown: str


class JavaComplianceClient:
    """Reads organization-owned compliance settings and published policies from Java."""

    def __init__(self, *, base_url: str, service_token: str) -> None:
        self.base_url = base_url.rstrip("/")
        self.headers = {"X-Internal-Service-Token": service_token}

    def policy(
        self,
        organization_id: int,
        fallback: ExpenseAuditPolicy,
    ) -> ExpenseAuditPolicy:
        items = self._get(
            "/api/v1/internal/compliance-settings",
            organization_id,
        )
        values = {item["key"]: item["value"] for item in items}
        limits = dict(fallback.expense_limits)
        for key, value in values.items():
            if key.startswith("expense_limit."):
                limits[key.removeprefix("expense_limit.")] = Decimal(value)
        return ExpenseAuditPolicy(
            high_amount_threshold=Decimal(
                values.get("high_amount_threshold", fallback.high_amount_threshold)
            ),
            default_currency=fallback.default_currency,
            submission_deadline_days=int(
                values.get("submission_deadline_days", fallback.submission_deadline_days)
            ),
            split_window_days=int(
                values.get("split_window_days", fallback.split_window_days)
            ),
            split_min_transactions=int(
                values.get("split_min_transactions", fallback.split_min_transactions)
            ),
            expense_limits=limits,
        )

    def policies(self, organization_id: int) -> list[PolicySnapshot]:
        return [
            PolicySnapshot(
                policy_id=str(item["policyCode"]),
                title=str(item["title"]),
                version_number=int(item["versionNumber"]),
                content_markdown=str(item["contentMarkdown"]),
            )
            for item in self._get("/api/v1/internal/policies", organization_id)
        ]

    def _get(self, path: str, organization_id: int) -> list[dict]:
        try:
            response = httpx.get(
                f"{self.base_url}{path}",
                params={"organizationId": organization_id},
                headers=self.headers,
                timeout=10,
            )
        except httpx.TimeoutException as exception:
            raise TimeoutError(f"Java compliance query timed out: {path}") from exception
        except httpx.RequestError as exception:
            raise ConnectionError(f"Java compliance query failed: {path}") from exception
        if response.status_code >= 500:
            raise ConnectionError(
                f"Java compliance query returned HTTP {response.status_code}: {path}"
            )
        response.raise_for_status()
        return list(response.json())
