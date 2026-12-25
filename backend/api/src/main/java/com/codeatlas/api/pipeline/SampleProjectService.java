package com.codeatlas.api.pipeline;

import com.codeatlas.api.ingestion.TempWorkspaceManager;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Packages the bundled {@code sample-projects/commerce-platform-mini/} TypeScript fixture
 * into a temporary ZIP so "Explore sample project" flows through the exact same real
 * extraction, parsing, resolution, graph, and persistence pipeline as user uploads.
 */
@Service
public class SampleProjectService {

    public static final String SAMPLE_PROJECT_NAME = "commerce-platform-mini";
    public static final String SAMPLE_PROJECT_DESCRIPTION =
            "Bundled TypeScript sample project demonstrating circular dependencies, tsconfig aliases, barrel re-exports, and dynamic import warnings.";

    private final TempWorkspaceManager workspaceManager;

    public SampleProjectService(TempWorkspaceManager workspaceManager) {
        this.workspaceManager = workspaceManager;
    }

    public Path stageSampleArchive(UUID analysisId) throws IOException {
        Path sampleDir = locateSampleProjectDir();
        Path archivePath = workspaceManager.createStagedArchivePath(analysisId);

        try (OutputStream fos = Files.newOutputStream(archivePath);
             ZipOutputStream zos = new ZipOutputStream(fos)) {
            Files.walkFileTree(sampleDir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    String entryName = sampleDir.relativize(file).toString().replace('\\', '/');
                    zos.putNextEntry(new ZipEntry(entryName));
                    Files.copy(file, zos);
                    zos.closeEntry();
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        return archivePath;
    }

    private Path locateSampleProjectDir() {
        Path cursor = Path.of("").toAbsolutePath().normalize();
        while (cursor != null) {
            Path candidate = cursor.resolve("sample-projects/" + SAMPLE_PROJECT_NAME);
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
            cursor = cursor.getParent();
        }
        throw new IllegalStateException("Bundled sample project not found: sample-projects/" + SAMPLE_PROJECT_NAME);
    }
}
