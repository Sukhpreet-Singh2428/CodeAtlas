package com.codeatlas.api.pipeline;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record AnalysisJobRequest(
        UUID analysisId,
        Path archivePath,
        Set<String> ignoredDirectories,
        List<String> ignoredFilePatterns,
        Set<String> supportedExtensions
) {
}
