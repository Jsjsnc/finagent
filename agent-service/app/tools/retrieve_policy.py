from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path
from time import perf_counter

from app.schemas.tooling import (
    PolicyCitation,
    PolicyRetrievalData,
    ToolMetrics,
    ToolResult,
)
from app.tools.common import elapsed_ms

TOOL_NAME = "retrieve_policy"

QUERY_TERMS = {
    "HIGH_AMOUNT": ("大额", "审批", "报销"),
    "DUPLICATE_EXPENSE_ID": ("重复", "报销单"),
    "DUPLICATE_INVOICE_NUMBER": ("重复", "发票"),
    "NON_POSITIVE_AMOUNT": ("金额", "有效"),
    "EXPENSE_AFTER_SUBMISSION": ("费用日期", "提交日期"),
    "UNKNOWN_EXPENSE_TYPE": ("费用类型", "其他"),
}


@dataclass(frozen=True)
class PolicySection:
    policy_id: str
    policy_title: str
    section_id: str
    section_title: str
    content: str


class PolicyKnowledgeBase:
    def __init__(self, root: str | Path) -> None:
        self.root = Path(root).resolve()
        self.sections = self._load_sections()

    def retrieve(self, anomaly_codes: list[str], top_k: int = 3) -> list[PolicyCitation]:
        terms = {
            term.lower()
            for code in anomaly_codes
            for term in QUERY_TERMS.get(code, (code.replace("_", " "),))
        }
        ranked: list[tuple[float, PolicySection]] = []
        for section in self.sections:
            searchable = f"{section.section_title} {section.content}".lower()
            matches = sum(searchable.count(term) for term in terms)
            if matches:
                ranked.append((float(matches), section))
        ranked.sort(key=lambda item: (-item[0], item[1].section_id))
        return [
            PolicyCitation(
                citation_id=f"{section.policy_id}#{section.section_id}",
                policy_id=section.policy_id,
                policy_title=section.policy_title,
                section_id=section.section_id,
                section_title=section.section_title,
                excerpt=section.content[:300],
                score=score,
            )
            for score, section in ranked[:top_k]
        ]

    def _load_sections(self) -> list[PolicySection]:
        sections: list[PolicySection] = []
        for path in sorted(self.root.glob("*.md")):
            text = path.read_text(encoding="utf-8")
            title_match = re.search(r"^#\s+(.+)$", text, flags=re.MULTILINE)
            policy_title = title_match.group(1).strip() if title_match else path.stem
            matches = list(re.finditer(r"^##\s+(.+)$", text, flags=re.MULTILINE))
            for index, match in enumerate(matches, start=1):
                start = match.end()
                end = matches[index].start() if index < len(matches) else len(text)
                content = " ".join(text[start:end].strip().split())
                if content:
                    sections.append(
                        PolicySection(
                            policy_id=path.stem,
                            policy_title=policy_title,
                            section_id=f"S{index}",
                            section_title=match.group(1).strip(),
                            content=content,
                        )
                    )
        return sections


def retrieve_policy(
    anomaly_codes: list[str],
    *,
    knowledge_base: PolicyKnowledgeBase,
    top_k: int = 3,
) -> ToolResult[PolicyRetrievalData]:
    started_at = perf_counter()
    citations = knowledge_base.retrieve(anomaly_codes, top_k=top_k)
    return ToolResult(
        tool_name=TOOL_NAME,
        success=True,
        data=PolicyRetrievalData(
            query_codes=sorted(set(anomaly_codes)),
            citations=citations,
        ),
        metrics=ToolMetrics(
            duration_ms=elapsed_ms(started_at),
            input_rows=len(anomaly_codes),
            output_rows=len(citations),
        ),
    )
