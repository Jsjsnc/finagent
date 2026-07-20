from __future__ import annotations

import json
from hashlib import sha256
from pathlib import Path
from typing import Any


class ArtifactStore:
    """Content-addressed run storage that never overwrites uploaded source files."""

    def __init__(self, root: str | Path) -> None:
        self.root = Path(root).resolve()
        self.root.mkdir(parents=True, exist_ok=True)

    def save_upload(self, run_id: str, file_name: str, content: bytes) -> tuple[str, str]:
        digest = sha256(content).hexdigest()
        safe_name = Path(file_name).name or "upload.xlsx"
        target = self._run_dir(run_id) / "inputs" / f"{digest}-{safe_name}"
        target.parent.mkdir(parents=True, exist_ok=True)
        if not target.exists():
            with target.open("xb") as output:
                output.write(content)
        return self._reference(target), digest

    def write_json(self, run_id: str, name: str, payload: Any) -> str:
        target = self._run_dir(run_id) / "artifacts" / f"{name}.json"
        target.parent.mkdir(parents=True, exist_ok=True)
        temporary = target.with_suffix(".json.tmp")
        temporary.write_text(
            json.dumps(payload, ensure_ascii=False, indent=2),
            encoding="utf-8",
        )
        temporary.replace(target)
        return self._reference(target)

    def read_bytes(self, reference: str) -> bytes:
        return self._resolve(reference).read_bytes()

    def read_json(self, reference: str) -> Any:
        return json.loads(self._resolve(reference).read_text(encoding="utf-8"))

    def _run_dir(self, run_id: str) -> Path:
        if not run_id or any(character not in "0123456789abcdef-" for character in run_id):
            raise ValueError("Invalid run id")
        return self._resolve(f"runs/{run_id}")

    def _resolve(self, reference: str) -> Path:
        candidate = (self.root / reference).resolve()
        if candidate != self.root and self.root not in candidate.parents:
            raise ValueError("Artifact reference escapes storage root")
        return candidate

    def _reference(self, path: Path) -> str:
        return path.resolve().relative_to(self.root).as_posix()
