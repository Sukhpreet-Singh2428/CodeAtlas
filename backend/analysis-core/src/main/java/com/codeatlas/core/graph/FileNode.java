package com.codeatlas.core.graph;

import java.util.Objects;

/**
 * Represents a source file vertex in the dependency graph.
 */
public record FileNode(
        String id,
        String relativePath,
        String folder,
        String language,
        String extension,
        long sizeBytes,
        int lineCount
) {
    public FileNode {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("FileNode id must not be blank");
        }
        if (relativePath == null || relativePath.isBlank()) {
            throw new IllegalArgumentException("FileNode relativePath must not be blank");
        }
        relativePath = normalizePath(relativePath);
        folder = folder == null ? extractFolder(relativePath) : normalizePath(folder);
        language = language == null ? "" : language;
        extension = extension == null ? "" : extension;
        if (sizeBytes < 0) {
            throw new IllegalArgumentException("sizeBytes must not be negative");
        }
        if (lineCount < 0) {
            throw new IllegalArgumentException("lineCount must not be negative");
        }
    }

    public static FileNode of(String id, String relativePath) {
        String normalized = normalizePath(relativePath);
        String ext = extractExtension(normalized);
        String lang = inferLanguage(ext);
        return new FileNode(id, normalized, extractFolder(normalized), lang, ext, 0L, 0);
    }

    public String fileName() {
        int slash = relativePath.lastIndexOf('/');
        return slash >= 0 ? relativePath.substring(slash + 1) : relativePath;
    }

    private static String normalizePath(String raw) {
        String normalized = raw.replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        return normalized;
    }

    private static String extractFolder(String normalizedPath) {
        int slash = normalizedPath.lastIndexOf('/');
        return slash >= 0 ? normalizedPath.substring(0, slash) : "";
    }

    private static String extractExtension(String path) {
        int dot = path.lastIndexOf('.');
        int slash = path.lastIndexOf('/');
        return (dot > slash && dot >= 0) ? path.substring(dot) : "";
    }

    private static String inferLanguage(String extension) {
        return switch (Objects.requireNonNullElse(extension, "").toLowerCase()) {
            case ".ts", ".tsx", ".mts", ".cts" -> "TypeScript";
            case ".js", ".jsx", ".mjs", ".cjs" -> "JavaScript";
            default -> "Unknown";
        };
    }
}
