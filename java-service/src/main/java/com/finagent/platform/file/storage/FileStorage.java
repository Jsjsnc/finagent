package com.finagent.platform.file.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface FileStorage {

    StoredFile store(
            Long organizationId,
            MultipartFile multipartFile,
            String extension);

    Resource load(String storageKey);

    void deleteQuietly(String storageKey);
}
