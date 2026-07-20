from __future__ import annotations

from dataclasses import dataclass
from hashlib import sha256

import httpx


@dataclass(frozen=True)
class DownloadedFile:
    content: bytes
    file_name: str
    sha256: str


class JavaFileDownloadError(RuntimeError):
    def __init__(self, code: str, message: str, *, retryable: bool) -> None:
        super().__init__(message)
        self.code = code
        self.retryable = retryable


class JavaFileClient:
    def __init__(self, *, base_url: str, service_token: str) -> None:
        self.base_url = base_url.rstrip("/")
        self.service_token = service_token

    async def download(
        self,
        file_version_id: int,
        *,
        expected_file_name: str,
        expected_sha256: str,
    ) -> DownloadedFile:
        url = f"{self.base_url}/api/v1/internal/file-versions/{file_version_id}/content"
        try:
            async with httpx.AsyncClient(timeout=30) as client:
                response = await client.get(
                    url,
                    headers={"X-Internal-Service-Token": self.service_token},
                )
                response.raise_for_status()
        except httpx.TimeoutException as exception:
            raise JavaFileDownloadError(
                "JAVA_FILE_DOWNLOAD_TIMEOUT",
                "Timed out while downloading the immutable file version",
                retryable=True,
            ) from exception
        except httpx.HTTPStatusError as exception:
            retryable = exception.response.status_code >= 500
            raise JavaFileDownloadError(
                "JAVA_FILE_DOWNLOAD_FAILED",
                f"Java file endpoint returned HTTP {exception.response.status_code}",
                retryable=retryable,
            ) from exception
        except httpx.TransportError as exception:
            raise JavaFileDownloadError(
                "JAVA_FILE_DOWNLOAD_UNAVAILABLE",
                "Java file endpoint is unavailable",
                retryable=True,
            ) from exception

        actual_sha256 = sha256(response.content).hexdigest()
        header_sha256 = response.headers.get("X-File-SHA256")
        if actual_sha256 != expected_sha256 or (
            header_sha256 is not None and header_sha256 != expected_sha256
        ):
            raise JavaFileDownloadError(
                "FILE_SHA256_MISMATCH",
                "Downloaded file does not match the immutable version digest",
                retryable=False,
            )
        return DownloadedFile(
            content=response.content,
            file_name=expected_file_name,
            sha256=actual_sha256,
        )
