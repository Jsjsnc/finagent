package com.finagent.platform.file.storage;

public record StoredFile(
        String storageKey,
        String sha256,
        long sizeBytes) {
}
