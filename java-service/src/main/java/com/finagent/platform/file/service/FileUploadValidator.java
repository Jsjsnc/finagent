package com.finagent.platform.file.service;

import com.finagent.platform.config.FinAgentProperties;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class FileUploadValidator {

    private static final Set<String> ALLOWED_EXTENSIONS =
            Set.of(".xlsx", ".xls", ".csv");

    private final long maxFileSizeBytes;

    public FileUploadValidator(FinAgentProperties properties) {
        this.maxFileSizeBytes = properties.storage().maxFileSizeBytes();
    }

    public UploadFileMetadata validate(MultipartFile multipartFile) {
        if (multipartFile == null || multipartFile.isEmpty()) {
            throw new FileOperationException(
                    "EMPTY_FILE",
                    HttpStatus.BAD_REQUEST,
                    "上传文件不能为空");
        }

        String originalName = normalizeFileName(
                multipartFile.getOriginalFilename());
        String extension = extensionOf(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new FileOperationException(
                    "UNSUPPORTED_FILE_TYPE",
                    HttpStatus.BAD_REQUEST,
                    "仅支持 xlsx、xls 和 csv 财务文件");
        }

        long size = multipartFile.getSize();
        if (size > maxFileSizeBytes) {
            throw new FileOperationException(
                    "FILE_TOO_LARGE",
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "文件大小超过允许上限 " + maxFileSizeBytes + " 字节");
        }

        String contentType = multipartFile.getContentType();
        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }
        if (contentType.length() > 128) {
            contentType = contentType.substring(0, 128);
        }

        return new UploadFileMetadata(
                originalName,
                extension,
                contentType,
                size);
    }

    public String safeAttemptName(MultipartFile multipartFile) {
        if (multipartFile == null) {
            return "unknown";
        }
        String value = multipartFile.getOriginalFilename();
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        value = value.replace('\\', '/');
        value = value.substring(value.lastIndexOf('/') + 1)
                .replace('\r', '_')
                .replace('\n', '_');
        return value.length() <= 255 ? value : value.substring(0, 255);
    }

    public String safeAttemptContentType(MultipartFile multipartFile) {
        if (multipartFile == null
                || multipartFile.getContentType() == null
                || multipartFile.getContentType().isBlank()) {
            return "application/octet-stream";
        }
        String value = multipartFile.getContentType();
        return value.length() <= 128 ? value : value.substring(0, 128);
    }

    private String normalizeFileName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new FileOperationException(
                    "INVALID_FILE_NAME",
                    HttpStatus.BAD_REQUEST,
                    "文件名不能为空");
        }

        String normalized = rawName.replace('\\', '/');
        normalized = normalized.substring(normalized.lastIndexOf('/') + 1)
                .strip();
        if (normalized.isBlank()
                || normalized.equals(".")
                || normalized.equals("..")
                || normalized.contains("\r")
                || normalized.contains("\n")) {
            throw new FileOperationException(
                    "INVALID_FILE_NAME",
                    HttpStatus.BAD_REQUEST,
                    "文件名不合法");
        }
        if (normalized.length() > 255) {
            throw new FileOperationException(
                    "INVALID_FILE_NAME",
                    HttpStatus.BAD_REQUEST,
                    "文件名长度不能超过255个字符");
        }
        return normalized;
    }

    private String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0) {
            return "";
        }
        return fileName.substring(dot).toLowerCase(Locale.ROOT);
    }
}
