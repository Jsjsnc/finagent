package com.finagent.platform.file.api;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.service.FileDownload;
import com.finagent.platform.file.service.FileQueryService;
import com.finagent.platform.file.service.FileUploadAttemptService;
import com.finagent.platform.file.service.FileUploadService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/files")
@SecurityRequirement(name = "bearerAuth")
public class FinancialFileController {

    private final FileUploadService uploadService;
    private final FileQueryService queryService;
    private final FileUploadAttemptService attemptService;

    public FinancialFileController(
            FileUploadService uploadService,
            FileQueryService queryService,
            FileUploadAttemptService attemptService) {
        this.uploadService = uploadService;
        this.queryService = queryService;
        this.attemptService = attemptService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('file:upload')")
    public FileUploadResponse createFile(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file) {
        return uploadService.createFile(
                AuthenticatedActor.from(jwt),
                file);
    }

    @PostMapping(
            path = "/{fileId}/versions",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('file:upload')")
    public FileUploadResponse addVersion(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long fileId,
            @RequestPart("file") MultipartFile file) {
        return uploadService.addVersion(
                AuthenticatedActor.from(jwt),
                fileId,
                file);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('file:read')")
    public List<FileSummaryResponse> listFiles(
            @AuthenticationPrincipal Jwt jwt) {
        return queryService.listFiles(AuthenticatedActor.from(jwt));
    }

    @GetMapping("/{fileId}")
    @PreAuthorize("hasAuthority('file:read')")
    public FileDetailResponse getFile(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long fileId) {
        return queryService.getFile(
                AuthenticatedActor.from(jwt),
                fileId);
    }

    @GetMapping("/upload-attempts")
    @PreAuthorize("hasAuthority('file:read')")
    public List<FileUploadAttemptResponse> listUploadAttempts(
            @AuthenticationPrincipal Jwt jwt) {
        return attemptService.list(AuthenticatedActor.from(jwt));
    }

    @GetMapping("/{fileId}/versions/{versionNumber}/content")
    @PreAuthorize("hasAuthority('file:read')")
    public ResponseEntity<Resource> download(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long fileId,
            @PathVariable int versionNumber) {
        FileDownload download = queryService.download(
                AuthenticatedActor.from(jwt),
                fileId,
                versionNumber);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.originalName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .contentLength(download.sizeBytes())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        disposition.toString())
                .body(download.resource());
    }
}
