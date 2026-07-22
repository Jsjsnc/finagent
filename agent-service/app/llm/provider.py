from __future__ import annotations

import json
from typing import Any, Protocol

import httpx

from app.schemas.tooling import ExplanationData, ExplanationFinding


class NarrativeProvider(Protocol):
    name: str
    model: str

    def explain(self, context: dict[str, Any]) -> ExplanationData: ...

    def compose_report(self, context: dict[str, Any]) -> tuple[str, str, str]: ...


class MockNarrativeProvider:
    """Offline deterministic provider. It is testable and never presented as an LLM result."""

    name = "mock"
    model = "deterministic-template-v1"

    def explain(self, context: dict[str, Any]) -> ExplanationData:
        issues = context["issues"]
        citation_ids = [item["citation_id"] for item in context["citations"]]
        findings = [
            ExplanationFinding(
                anomaly_code=issue["code"],
                severity=issue["severity"],
                row_number=issue.get("row_number"),
                conclusion=issue["message"],
                policy_citation_ids=citation_ids[:2],
            )
            for issue in issues
        ]
        summary = (
            "未发现规则异常，可进入自动报告流程。"
            if not findings
            else f"共发现 {len(findings)} 项规则异常，需结合制度证据和历史记录处理。"
        )
        return ExplanationData(
            summary=summary,
            findings=findings,
            provider=self.name,
            model=self.model,
        )

    def compose_report(self, context: dict[str, Any]) -> tuple[str, str, str]:
        title = f"{context['file_name']} 费用报销合规预审报告"
        risk_level = context["risk_level"]
        anomaly_count = context["anomaly_count"]
        summary = (
            f"本次审核共检查 {context['row_count']} 条记录，"
            f"风险等级为 {risk_level}，发现 {anomaly_count} 项异常。"
        )
        finding_lines = context["finding_lines"] or ["- 未发现规则异常。"]
        citation_lines = context["citation_lines"] or ["- 本次低风险流程未触发制度检索。"]
        history_lines = context.get("history_lines") or ["- 未发现影响本次判断的历史审核记录。"]
        human_review_lines = context.get("human_review_lines") or ["- 本任务未触发人工复核。"]
        markdown = "\n".join(
            [
                f"# {title}",
                "",
                "## 执行摘要",
                "",
                summary,
                "",
                "## 异常发现",
                "",
                *finding_lines,
                "",
                "## 历史数据影响",
                "",
                *history_lines,
                "",
                "## 制度依据",
                "",
                *citation_lines,
                "",
                "## 人工复核记录",
                "",
                *human_review_lines,
                "",
                "## 审核结论",
                "",
                context["conclusion"],
            ]
        )
        return title, summary, markdown


class OpenAICompatibleNarrativeProvider:
    """Small OpenAI-compatible adapter; citations remain constrained by tool evidence."""

    name = "openai-compatible"

    def __init__(self, *, base_url: str, api_key: str, model: str) -> None:
        if not base_url or not api_key or not model:
            raise ValueError("OpenAI-compatible provider requires base URL, API key and model")
        self.base_url = base_url.rstrip("/")
        self.api_key = api_key
        self.model = model

    def explain(self, context: dict[str, Any]) -> ExplanationData:
        allowed_citations = {
            item["citation_id"] for item in context.get("citations", [])
        }
        payload = self._chat(
            "你是财务审核助手。只根据输入证据解释异常，不得增加不存在的制度引用。"
            "返回 JSON：summary 和 findings；findings 每项包含 anomaly_code、severity、"
            "conclusion、row_number、policy_citation_ids。",
            context,
        )
        for finding in payload.get("findings", []):
            finding["policy_citation_ids"] = [
                item
                for item in finding.get("policy_citation_ids", [])
                if item in allowed_citations
            ]
        payload.update(provider=self.name, model=self.model)
        return ExplanationData.model_validate(payload)

    def compose_report(self, context: dict[str, Any]) -> tuple[str, str, str]:
        payload = self._chat(
            "你是财务审核报告生成器。只使用输入事实，返回 JSON：title、"
            "executive_summary、markdown。markdown 必须保留输入中的引用标识。",
            context,
        )
        return (
            str(payload["title"]),
            str(payload["executive_summary"]),
            str(payload["markdown"]),
        )

    def _chat(self, system_prompt: str, context: dict[str, Any]) -> dict[str, Any]:
        response = httpx.post(
            f"{self.base_url}/chat/completions",
            headers={"Authorization": f"Bearer {self.api_key}"},
            json={
                "model": self.model,
                "temperature": 0,
                "response_format": {"type": "json_object"},
                "messages": [
                    {"role": "system", "content": system_prompt},
                    {
                        "role": "user",
                        "content": json.dumps(context, ensure_ascii=False),
                    },
                ],
            },
            timeout=30,
        )
        response.raise_for_status()
        content = response.json()["choices"][0]["message"]["content"]
        return json.loads(content)


def build_narrative_provider(
    *,
    provider: str,
    base_url: str,
    api_key: str,
    model: str,
) -> NarrativeProvider:
    if provider.lower() == "mock":
        return MockNarrativeProvider()
    if provider.lower() in {"openai", "openai-compatible"}:
        return OpenAICompatibleNarrativeProvider(
            base_url=base_url,
            api_key=api_key,
            model=model,
        )
    raise ValueError(f"Unsupported LLM provider: {provider}")
