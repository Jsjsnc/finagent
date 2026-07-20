package com.finagent.platform.file.service;

import org.springframework.core.io.Resource;

public record FileDownload(
        String originalName,
        String contentType,
        long sizeBytes,
        Resource resource) {
}
