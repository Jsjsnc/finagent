package com.finagent.platform.file.storage;

import com.finagent.platform.config.FinAgentProperties;
import com.finagent.platform.file.service.FileOperationException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class LocalFileStorage implements FileStorage {

    private static final Logger log =
            LoggerFactory.getLogger(LocalFileStorage.class);

    private final Path root;
    private final long maxFileSizeBytes;

    public LocalFileStorage(FinAgentProperties properties) {
        this.root = properties.storage().root().toAbsolutePath().normalize();
        this.maxFileSizeBytes = properties.storage().maxFileSizeBytes();
    }

    @Override
    public StoredFile store(
            Long organizationId,
            MultipartFile multipartFile,
            String extension) {
        String storageKey = "organization-" + organizationId
                + "/" + UUID.randomUUID() + extension;
        Path target = resolveSafely(storageKey);
        Path temporary = target.resolveSibling(
                target.getFileName() + ".uploading");

        try {
            Files.createDirectories(target.getParent());
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            long size;
            try (InputStream input = new DigestInputStream(
                    multipartFile.getInputStream(), digest);
                 OutputStream output = Files.newOutputStream(
                         temporary,
                         StandardOpenOption.CREATE_NEW,
                         StandardOpenOption.WRITE)) {
                input.transferTo(output);
            }

            size = Files.size(temporary);
            if (size == 0) {
                throw new FileOperationException(
                        "EMPTY_FILE",
                        HttpStatus.BAD_REQUEST,
                        "上传文件不能为空");
            }
            if (size > maxFileSizeBytes) {
                throw new FileOperationException(
                        "FILE_TOO_LARGE",
                        HttpStatus.PAYLOAD_TOO_LARGE,
                        "文件大小超过允许上限 " + maxFileSizeBytes + " 字节");
            }

            moveAtomicallyWhenPossible(temporary, target);
            return new StoredFile(
                    storageKey,
                    HexFormat.of().formatHex(digest.digest()),
                    size);
        } catch (FileOperationException exception) {
            deletePathQuietly(temporary);
            throw exception;
        } catch (IOException | NoSuchAlgorithmException exception) {
            deletePathQuietly(temporary);
            throw new FileOperationException(
                    "STORAGE_WRITE_FAILED",
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "原始文件保存失败",
                    exception);
        }
    }

    @Override
    public Resource load(String storageKey) {
        Path path = resolveSafely(storageKey);
        if (!Files.isRegularFile(path)) {
            throw new FileOperationException(
                    "STORED_FILE_NOT_FOUND",
                    HttpStatus.NOT_FOUND,
                    "原始文件不存在或已损坏");
        }

        try {
            return new UrlResource(path.toUri());
        } catch (IOException exception) {
            throw new FileOperationException(
                    "STORAGE_READ_FAILED",
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "原始文件读取失败",
                    exception);
        }
    }

    @Override
    public void deleteQuietly(String storageKey) {
        deletePathQuietly(resolveSafely(storageKey));
    }

    private Path resolveSafely(String storageKey) {
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new FileOperationException(
                    "INVALID_STORAGE_KEY",
                    HttpStatus.BAD_REQUEST,
                    "非法文件存储标识");
        }
        return resolved;
    }

    private void moveAtomicallyWhenPossible(Path source, Path target)
            throws IOException {
        try {
            Files.move(
                    source,
                    target,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target);
        }
    }

    private void deletePathQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            log.warn("清理文件失败：{}", path, exception);
        }
    }
}
