package com.codeatlas.api.ingestion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Manages isolated temporary directories for uploaded archives and extracted source files.
 * Guarantees recursive deletion without following symbolic links.
 */
@Component
public class TempWorkspaceManager {

    private static final Logger log = LoggerFactory.getLogger(TempWorkspaceManager.class);
    private final Path baseDirectory;

    public TempWorkspaceManager(ArchiveSecurityProperties properties) {
        String configured = properties.getTempDir();
        if (configured != null && !configured.isBlank()) {
            this.baseDirectory = Path.of(configured).toAbsolutePath().normalize();
        } else {
            this.baseDirectory = Path.of(System.getProperty("java.io.tmpdir"), "codeatlas").toAbsolutePath().normalize();
        }
    }

    public Path getBaseDirectory() {
        return baseDirectory;
    }

    public Path createWorkspace(UUID analysisId) throws IOException {
        Files.createDirectories(baseDirectory);
        Path dir = baseDirectory.resolve("run-" + analysisId).normalize();
        if (!dir.startsWith(baseDirectory)) {
            throw new IOException("Refusing to create workspace outside base directory");
        }
        return Files.createDirectories(dir);
    }

    public Path createStagedArchivePath(UUID analysisId) throws IOException {
        Files.createDirectories(baseDirectory);
        return baseDirectory.resolve("upload-" + analysisId + ".zip").normalize();
    }

    public void deleteQuietly(Path target) {
        if (target == null || !Files.exists(target)) {
            return;
        }
        try {
            if (Files.isDirectory(target)) {
                Files.walkFileTree(target, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        Files.deleteIfExists(file);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                        Files.deleteIfExists(dir);
                        return FileVisitResult.CONTINUE;
                    }
                });
            } else {
                Files.deleteIfExists(target);
            }
        } catch (IOException ex) {
            log.warn("Failed to clean up temporary path {}: {}", target, ex.getMessage());
        }
    }

    /**
     * Removes orphaned temp files/directories older than {@code maxAge} (e.g., after a JVM crash).
     */
    public int sweepOrphans(Duration maxAge) {
        if (!Files.isDirectory(baseDirectory)) {
            return 0;
        }
        Instant cutoff = Instant.now().minus(maxAge);
        int removed = 0;
        try (Stream<Path> entries = Files.list(baseDirectory)) {
            for (Path entry : entries.toList()) {
                try {
                    Instant modified = Files.getLastModifiedTime(entry).toInstant();
                    if (modified.isBefore(cutoff)) {
                        deleteQuietly(entry);
                        removed++;
                    }
                } catch (IOException ex) {
                    log.debug("Skipping orphan entry {}: {}", entry, ex.getMessage());
                }
            }
        } catch (IOException ex) {
            log.warn("Failed sweeping temp directory {}: {}", baseDirectory, ex.getMessage());
        }
        return removed;
    }
}
