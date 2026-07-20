from __future__ import annotations

from datetime import datetime

import httpx

from app.schemas.tooling import HistoricalAuditRecord


class JavaHistoryClient:
    def __init__(self, *, base_url: str, service_token: str) -> None:
        self.base_url = base_url.rstrip("/")
        self.service_token = service_token

    def query(
        self,
        organization_id: int,
        exclude_task_id: int | None,
        limit: int,
    ) -> list[HistoricalAuditRecord]:
        params: dict[str, int] = {
            "organizationId": organization_id,
            "limit": limit,
        }
        if exclude_task_id is not None:
            params["excludeTaskId"] = exclude_task_id
        try:
            response = httpx.get(
                f"{self.base_url}/api/v1/internal/audit-history",
                params=params,
                headers={"X-Internal-Service-Token": self.service_token},
                timeout=10,
            )
        except httpx.TimeoutException as exception:
            raise TimeoutError("Java history query timed out") from exception
        except httpx.RequestError as exception:
            raise ConnectionError("Java history query failed") from exception
        if response.status_code >= 500:
            raise ConnectionError(f"Java history query returned HTTP {response.status_code}")
        response.raise_for_status()
        records = []
        for item in response.json():
            records.append(
                HistoricalAuditRecord(
                    task_id=item["taskId"],
                    task_name=item["taskName"],
                    risk_level=item.get("riskLevel"),
                    final_state=item["finalState"],
                    report_version=item["reportVersion"],
                    total_amount=item["totalAmount"],
                    anomaly_count=item["anomalyCount"],
                    completed_at=datetime.fromisoformat(
                        item["completedAt"].replace("Z", "+00:00")
                    ),
                )
            )
        return records
