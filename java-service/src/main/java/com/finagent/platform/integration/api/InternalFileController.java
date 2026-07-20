package com.finagent.platform.integration.api;

import com.finagent.platform.file.service.FileDownload;
import com.finagent.platform.integration.service.InternalFileService;
import com.finagent.platform.integration.service.InternalServiceTokenVerifier;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/file-versions")
public class InternalFileController {

    private final InternalServiceTokenVerifier tokenVerifier;
    private final InternalFileService fileService;

    public InternalFileController(
            InternalServiceTokenVerifier tokenVerifier,
            InternalFileService fileService) {
        this.tokenVerifier = tokenVerifier;
        this.fileService = fileService;
    }

    @GetMapping("/{fileVersionId}/content")
    public ResponseEntity<Resource> download(
            @PathVariable Long fileVersionId,
            @RequestHeader(
                    value = "X-Internal-Service-Token",
                    required = false)
            String serviceToken) {
        tokenVerifier.requireValid(serviceToken);
        FileDownload download = fileService.download(fileVersionId);
        MediaType mediaType = MediaType.parseMediaType(download.contentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(download.sizeBytes())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(download.originalName())
                                .build()
                                .toString())
                .header("X-File-SHA256", fileService.sha256(fileVersionId))
                .body(download.resource());
    }
}
