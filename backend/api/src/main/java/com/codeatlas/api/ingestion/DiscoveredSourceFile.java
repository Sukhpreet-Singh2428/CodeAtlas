package com.codeatlas.api.ingestion;

import java.nio.file.Path;

/**
 * Metadata for a supported JS/TS source file discovered inside an extracted archive.
 */
public record DiscoveredSourceFile(
        String relativePath,
        Path absolutePath,
        String extension,
        long sizeBytes,
        String contentHash
) {
}
