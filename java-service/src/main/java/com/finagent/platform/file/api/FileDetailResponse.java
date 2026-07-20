package com.finagent.platform.file.api;

import java.util.List;

public record FileDetailResponse(
        FileSummaryResponse file,
        List<FileVersionResponse> versions) {

    public FileDetailResponse {
        versions = List.copyOf(versions);
    }
}
